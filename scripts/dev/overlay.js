/* Dev overlay: click an element, leave a note for the agent.
   Injected only by scripts/dev.mjs, never by the production server. */
(() => {
  if (window.__kpDev) return;
  window.__kpDev = true;

  const ESC = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ESC[c]);
  const $ = (sel) => document.querySelector(sel);
  const compact = (value) => String(value || '').replace(/\s+/g, ' ').trim();

  const root = document.createElement('div');
  root.id = 'kp-dev';
  root.innerHTML = `
    <div id="kp-dock">
      <span id="kp-dev-tag">dev</span>
      <button id="kp-note-btn" type="button" title="Anotar un elemento (Alt+N)" aria-pressed="false">Anotar</button>
      <button id="kp-list-btn" type="button" title="Ver las notas">Notas<span id="kp-count" hidden></span></button>
    </div>

    <div id="kp-modebar" role="status" hidden>
      <span>Tocá el elemento que querés cambiar</span>
      <button id="kp-exit" type="button">Listo</button>
    </div>

    <form id="kp-composer" hidden>
      <header>
        <div id="kp-where">
          <b id="kp-where-label">Elemento</b>
          <code id="kp-sel"></code>
        </div>
        <button id="kp-close" type="button" aria-label="Cerrar">×</button>
      </header>
      <p id="kp-preview"></p>
      <textarea id="kp-body" rows="3" placeholder="¿Qué querés cambiar de esto?"></textarea>
      <footer>
        <span class="kp-hint">Se guarda en notes/dashboard-notes.json</span>
        <button id="kp-cancel" type="button">Cancelar</button>
        <button id="kp-save" type="submit" disabled>Guardar nota</button>
      </footer>
    </form>

    <aside id="kp-panel" hidden aria-label="Notas del dashboard">
      <header>
        <strong>Notas</strong>
        <span id="kp-panel-count"></span>
        <button id="kp-new" type="button" title="Agregar una nota general">+ nota</button>
        <button id="kp-panel-close" type="button" aria-label="Cerrar">×</button>
      </header>
      <ul id="kp-list"></ul>
      <p id="kp-empty" hidden>No hay notas todavía. Usá “+ nota”.</p>

      <div id="kp-detail" hidden>
        <div id="kp-detail-head">
          <button id="kp-back" type="button">‹ Notas</button>
          <span id="kp-detail-status"></span>
        </div>
        <div id="kp-detail-scroll">
          <div class="kp-detail-where" id="kp-detail-where"></div>
          <ul id="kp-thread"></ul>
        </div>
        <form id="kp-message-form">
          <textarea id="kp-message" rows="3" placeholder="Por qué no se resolvió, o qué no te gustó…"></textarea>
          <div class="kp-form-row">
            <button id="kp-locate" type="button">Ubicar en la página</button>
            <button id="kp-send" type="submit">Enviar y reabrir</button>
          </div>
        </form>
      </div>

      <footer id="kp-panel-foot">Se leen con <code>pnpm notes</code></footer>
    </aside>

    <div id="kp-toast" hidden role="status"></div>
  `;
  document.body.appendChild(root);

  const ui = {
    noteBtn: $('#kp-note-btn'),
    listBtn: $('#kp-list-btn'),
    count: $('#kp-count'),
    modebar: $('#kp-modebar'),
    exit: $('#kp-exit'),
    composer: $('#kp-composer'),
    where: $('#kp-where'),
    whereLabel: $('#kp-where-label'),
    sel: $('#kp-sel'),
    preview: $('#kp-preview'),
    body: $('#kp-body'),
    save: $('#kp-save'),
    close: $('#kp-close'),
    cancel: $('#kp-cancel'),
    panel: $('#kp-panel'),
    list: $('#kp-list'),
    empty: $('#kp-empty'),
    panelCount: $('#kp-panel-count'),
    panelClose: $('#kp-panel-close'),
    newBtn: $('#kp-new'),
    detail: $('#kp-detail'),
    detailHead: $('#kp-detail-head'),
    detailScroll: $('#kp-detail-scroll'),
    detailStatus: $('#kp-detail-status'),
    detailWhere: $('#kp-detail-where'),
    thread: $('#kp-thread'),
    back: $('#kp-back'),
    locate: $('#kp-locate'),
    messageForm: $('#kp-message-form'),
    message: $('#kp-message'),
    send: $('#kp-send'),
    toast: $('#kp-toast'),
  };

  const state = { on: false, pending: null, kind: 'element', hovered: null, toastTimer: null };
  let notesCache = new Map();
  let openNote = null;
  const device = () => (window.matchMedia('(max-width: 720px)').matches ? 'celular' : 'compu');

  function selectorFor(el) {
    const bits = [];
    let node = el;
    while (node && node.nodeType === 1 && node !== document.documentElement) {
      if (node.id && !node.id.startsWith('kp-')) {
        bits.unshift(`#${CSS.escape(node.id)}`);
        break;
      }
      let part = node.tagName.toLowerCase();
      const classes = [...node.classList]
        .filter((c) => !c.startsWith('kp-'))
        .slice(0, 2);
      if (classes.length) part += `.${classes.map((c) => CSS.escape(c)).join('.')}`;
      const parent = node.parentElement;
      if (parent) {
        const same = [...parent.children].filter((c) => c.tagName === node.tagName);
        if (same.length > 1) part += `:nth-of-type(${same.indexOf(node) + 1})`;
      }
      bits.unshift(part);
      node = node.parentElement;
    }
    return bits.join(' > ');
  }

  function pathFor(el) {
    const bits = [];
    let node = el;
    while (node && node.nodeType === 1 && node !== document.body && bits.length < 6) {
      let part = node.tagName.toLowerCase();
      if (node.id && !node.id.startsWith('kp-')) part += `#${node.id}`;
      else if (node.classList.length) {
        const first = [...node.classList].find((c) => !c.startsWith('kp-'));
        if (first) part += `.${first}`;
      }
      bits.unshift(part);
      node = node.parentElement;
    }
    return bits.join(' > ');
  }

  function visibleText(el) {
    const raw = el.getAttribute('aria-label')
      || el.getAttribute('placeholder')
      || (el instanceof HTMLInputElement ? el.value : '')
      || el.textContent;
    return compact(raw).slice(0, 120);
  }

  function describe(el) {
    const rect = el.getBoundingClientRect();
    return {
      selector: selectorFor(el),
      path: pathFor(el),
      tag: el.tagName.toLowerCase(),
      text: visibleText(el),
      pos: `${Math.round(rect.left + rect.width / 2)},${Math.round(rect.top + rect.height / 2)}`,
      viewport: `${window.innerWidth}x${window.innerHeight}`,
    };
  }

  function toast(message) {
    ui.toast.textContent = message;
    ui.toast.hidden = false;
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => { ui.toast.hidden = true; }, 3200);
  }

  function clearHover() {
    if (state.hovered) {
      state.hovered.classList.remove('kp-hover');
      state.hovered = null;
    }
  }

  function flash(el) {
    if (!el) return;
    el.scrollIntoView({ block: 'center', behavior: 'smooth' });
    el.classList.add('kp-flash');
    setTimeout(() => el.classList.remove('kp-flash'), 1600);
  }

  function setMode(on) {
    state.on = on;
    document.body.classList.toggle('kp-annotating', on);
    ui.modebar.hidden = !on;
    ui.noteBtn.classList.toggle('is-on', on);
    ui.noteBtn.setAttribute('aria-pressed', String(on));
    ui.noteBtn.textContent = on ? 'Anotando' : 'Anotar';
    if (!on) {
      clearHover();
      closeComposer();
    }
  }

  function openComposer(el) {
    state.kind = 'element';
    state.pending = describe(el);
    ui.whereLabel.textContent = 'Elemento';
    ui.sel.hidden = false;
    ui.sel.textContent = state.pending.path;
    ui.sel.title = state.pending.selector;
    ui.preview.textContent = state.pending.text ? `“${state.pending.text}”` : '';
    ui.body.value = '';
    ui.save.disabled = true;
    ui.composer.hidden = false;
    flash(el);
    ui.body.focus();
  }

  function openGeneralComposer() {
    state.kind = 'general';
    state.pending = null;
    ui.whereLabel.textContent = 'Nota general';
    ui.sel.hidden = true;
    ui.preview.textContent = '';
    ui.body.value = '';
    ui.save.disabled = true;
    ui.composer.hidden = false;
    clearHover();
    ui.body.focus();
  }

  function closeComposer() {
    if (ui.composer.hidden) return;
    ui.composer.hidden = true;
    state.pending = null;
    state.kind = 'element';
    ui.sel.hidden = false;
    ui.body.value = '';
    ui.save.disabled = true;
    clearHover();
  }

  async function saveNote() {
    const body = compact(ui.body.value);
    if (!body) return;
    const base = state.kind === 'general'
      ? { selector: '', path: '', tag: '', text: '', pos: '', viewport: `${window.innerWidth}x${window.innerHeight}` }
      : state.pending;
    if (!base) return;
    ui.save.disabled = true;
    try {
      const res = await fetch('/__dev/notes', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ...base, body, url: location.href, device: device() }),
      });
      if (!res.ok) throw new Error((await res.json().catch(() => ({}))).error || res.statusText);
      const note = await res.json();
      closeComposer();
      toast(`Nota #${note.id} guardada`);
      await refreshCount();
      if (!ui.panel.hidden) await renderPanel();
    } catch (err) {
      ui.save.disabled = false;
      toast(`No pude guardar: ${err.message}`);
    }
  }

  async function fetchNotes() {
    try {
      const res = await fetch('/__dev/notes');
      return res.ok ? (await res.json()).notes || [] : [];
    } catch {
      return [];
    }
  }

  async function refreshCount() {
    const notes = await fetchNotes();
    const open = notes.filter((n) => n.status === 'open').length;
    ui.count.hidden = open === 0;
    ui.count.textContent = open > 99 ? '99+' : String(open);
    ui.panelCount.textContent = `${notes.length} nota${notes.length === 1 ? '' : 's'}`;
    return notes;
  }

  async function renderPanel() {
    const notes = await refreshCount();
    notesCache = new Map(notes.map((n) => [n.id, n]));
    const ordered = notes.slice().sort((a, b) => {
      const done = (n) => (n.status === 'done' ? 1 : 0);
      return done(a) - done(b) || b.id - a.id;
    });
    ui.list.innerHTML = ordered.map((n) => {
      const hasTarget = Boolean(n.selector);
      const msgs = (n.messages || []).length;
      return `
      <li class="${n.status === 'done' ? 'done' : ''}">
        <div class="kp-note-main">
          <div class="kp-note-where" title="${esc(hasTarget ? n.selector : 'Nota general')}">${hasTarget ? esc(n.path || n.selector) : 'General'}</div>
          <p class="kp-note-body">${esc(n.body)}</p>
          <small class="kp-note-meta">${n.text ? `“${esc(n.text)}” · ` : ''}${n.device === 'celular' ? 'celular · ' : ''}${msgs ? `${msgs} mensaje${msgs === 1 ? '' : 's'} · ` : ''}#${n.id}</small>
        </div>
        <div class="kp-note-actions">
          <button type="button" data-open="${n.id}" title="Ver la nota y sus mensajes">ver</button>
          <button type="button" data-toggle="${n.id}" title="${n.status === 'done' ? 'Reabrir' : 'Marcar resuelta'}">${n.status === 'done' ? '↺' : '✓'}</button>
          <button type="button" data-del="${n.id}" title="Borrar">✕</button>
        </div>
      </li>`;
    }).join('');
    const detailOpen = !ui.detail.hidden;
    ui.list.hidden = detailOpen;
    ui.empty.hidden = detailOpen || ordered.length > 0;
  }

  function renderDetail(note) {
    openNote = note;
    ui.detailStatus.textContent = note.status === 'done' ? 'resuelta' : 'abierta';
    ui.detailWhere.textContent = note.selector ? (note.path || note.selector) : 'Nota general';
    ui.detailWhere.title = note.selector || '';
    const messages = [{ author: 'vos', body: note.body, at: note.created }, ...(note.messages || [])];
    ui.thread.innerHTML = messages.map((m) => `
      <li class="kp-msg ${m.author === 'agente' ? 'agent' : ''}">
        <b>${m.author === 'agente' ? 'Agente' : 'Vos'}</b>
        <p>${esc(m.body)}</p>
      </li>`).join('');
    ui.send.textContent = note.status === 'done' ? 'Enviar y reabrir' : 'Agregar mensaje';
    ui.send.disabled = false;
    ui.locate.hidden = !note.selector;
    ui.message.value = '';
    ui.detailScroll?.scrollTo?.({ top: ui.detailScroll.scrollHeight });
    ui.thread.lastElementChild?.scrollIntoView({ block: 'nearest' });
  }

  function openDetail(note) {
    ui.detail.hidden = false;
    ui.list.hidden = true;
    ui.empty.hidden = true;
    renderDetail(note);
  }

  function closeDetail() {
    openNote = null;
    ui.detail.hidden = true;
    renderPanel();
  }

  ui.noteBtn.addEventListener('click', () => setMode(!state.on));
  ui.exit.addEventListener('click', () => setMode(false));

  ui.listBtn.addEventListener('click', async () => {
    if (ui.panel.hidden) {
      ui.panel.hidden = false;
      await renderPanel();
    } else {
      ui.panel.hidden = true;
    }
  });
  ui.panelClose.addEventListener('click', () => { ui.panel.hidden = true; });
  ui.newBtn.addEventListener('click', openGeneralComposer);

  ui.back.addEventListener('click', closeDetail);

  ui.locate.addEventListener('click', () => {
    if (!openNote?.selector) return;
    const el = document.querySelector(openNote.selector);
    ui.panel.hidden = true;
    if (el) flash(el);
    else toast('Ese elemento ya no está en la página');
  });

  ui.messageForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const text = compact(ui.message.value);
    if (!text || !openNote) return;
    ui.send.disabled = true;
    try {
      const res = await fetch(`/__dev/notes/${openNote.id}/messages`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ body: text, author: 'vos' }),
      });
      if (!res.ok) throw new Error((await res.json().catch(() => ({}))).error || res.statusText);
      const note = await res.json();
      renderDetail(note);
      await renderPanel();
      toast('Mensaje agregado, nota reabierta');
    } catch (err) {
      ui.send.disabled = false;
      toast(`No pude enviar: ${err.message}`);
    }
  });

  ui.body.addEventListener('input', () => { ui.save.disabled = !compact(ui.body.value); });
  ui.composer.addEventListener('submit', (e) => { e.preventDefault(); saveNote(); });
  ui.close.addEventListener('click', closeComposer);
  ui.cancel.addEventListener('click', closeComposer);

  ui.list.addEventListener('click', async (e) => {
    const open = e.target.closest('[data-open]');
    if (open) {
      const note = notesCache.get(Number(open.dataset.open));
      if (note) openDetail(note);
      return;
    }
    const toggle = e.target.closest('[data-toggle]');
    if (toggle) {
      const res = await fetch(`/__dev/notes/${toggle.dataset.toggle}`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ status: toggle.title === 'Reabrir' ? 'open' : 'done' }),
      });
      if (res.ok) await renderPanel();
      return;
    }
    const del = e.target.closest('[data-del]');
    if (del) {
      if (!confirm('¿Borrar esta nota?')) return;
      await fetch(`/__dev/notes/${del.dataset.del}`, { method: 'DELETE' });
      await renderPanel();
    }
  });

  // hover + click in capture phase so the dashboard never reacts
  document.addEventListener('pointerover', (e) => {
    if (!state.on || !ui.composer.hidden) return;
    const el = e.target.closest?.('.wrap *');
    if (!el) { clearHover(); return; }
    if (el === state.hovered) return;
    clearHover();
    state.hovered = el;
    el.classList.add('kp-hover');
  }, true);

  document.addEventListener('click', (e) => {
    if (!state.on) return;
    if (e.target.closest('#kp-dev')) return;
    if (!ui.composer.hidden) return;
    const el = e.target.closest?.('.wrap *');
    if (!el) return;
    e.preventDefault();
    e.stopPropagation();
    clearHover();
    openComposer(el);
  }, true);

  document.addEventListener('keydown', (e) => {
    if (e.altKey && !e.ctrlKey && !e.metaKey && (e.key === 'n' || e.key === 'N')) {
      e.preventDefault();
      setMode(!state.on);
      return;
    }
    if (e.key !== 'Escape') return;
    if (!ui.composer.hidden) { closeComposer(); return; }
    if (!ui.detail.hidden) { closeDetail(); return; }
    if (!ui.panel.hidden) { ui.panel.hidden = true; return; }
    if (state.on) setMode(false);
  });

  // live reload: never eat a note that is being written
  const events = new EventSource('/__dev/events');
  events.onmessage = (e) => {
    if (e.data !== 'reload') return;
    if (!ui.composer.hidden && compact(ui.body.value)) {
      toast('Cambió el código: guardá la nota y recargá');
      return;
    }
    location.reload();
  };

  refreshCount();
})();
