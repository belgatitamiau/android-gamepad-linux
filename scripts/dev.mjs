#!/usr/bin/env node
// Dashboard dev server: proxies the running dashboard and injects the
// click-to-annotate overlay. Run with `pnpm dev`.
import http from 'node:http';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { ROOT, NOTES_FILE, readStore, addNote, updateNote, addMessage as storeAddMessage, deleteNote } from './notes-store.mjs';

const DEV_DIR = path.join(ROOT, 'scripts', 'dev');
const DASHBOARD = path.join(ROOT, 'server', 'dashboard.html');
const ORIGIN = process.env.KAIROPAD_ORIGIN || 'http://127.0.0.1:8080';
const WANTED_PORT = Number(process.env.PORT || process.env.DEV_PORT || 8090);
const OPEN = !process.argv.includes('--no-open');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function originUp() {
  try {
    const res = await fetch(`${ORIGIN}/`, { signal: AbortSignal.timeout(700) });
    return res.ok;
  } catch {
    return false;
  }
}

let spawned = null;

async function ensureOrigin() {
  if (await originUp()) return;
  const py = path.join(ROOT, 'server', '.venv', 'bin', 'python3');
  if (!fs.existsSync(py)) {
    console.error('[dev] No encuentro server/.venv. Corré server/start.sh una vez.');
    process.exit(1);
  }
  console.log('[dev] El dashboard no está corriendo, lo levanto...');
  spawned = spawn(py, ['-u', 'server.py'], {
    cwd: path.join(ROOT, 'server'),
    stdio: ['ignore', 'inherit', 'inherit'],
  });
  for (let i = 0; i < 40; i++) {
    await sleep(500);
    if (await originUp()) return;
  }
  spawned.kill();
  console.error(`[dev] El dashboard no respondió en ${ORIGIN}.`);
  process.exit(1);
}

function readBody(req, limit = 200 * 1024) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > limit) {
        reject(new Error('body too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

function sendJson(res, code, payload) {
  const body = Buffer.from(JSON.stringify(payload));
  res.writeHead(code, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': body.length,
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function sendFile(res, file, type) {
  fs.readFile(file, (err, data) => {
    if (err) {
      res.writeHead(404, { 'Content-Length': 0 });
      res.end();
      return;
    }
    res.writeHead(200, {
      'Content-Type': type,
      'Content-Length': data.length,
      'Cache-Control': 'no-store',
    });
    res.end(data);
  });
}

// -- live reload -----------------------------------------------------

const clients = new Set();
let reloadTimer = null;

function broadcast(event) {
  for (const res of clients) res.write(`data: ${event}\n\n`);
}

function watchDashboard() {
  try {
    fs.watch(DASHBOARD, () => {
      clearTimeout(reloadTimer);
      reloadTimer = setTimeout(() => broadcast('reload'), 180);
    });
  } catch (err) {
    console.warn(`[dev] No pude vigilar ${DASHBOARD}: ${err.message}`);
  }
}

// -- proxy -----------------------------------------------------------

function inject(html) {
  const tags = [
    '<link rel="stylesheet" href="/__dev/overlay.css">',
    '<script src="/__dev/overlay.js" defer></script>',
  ].join('\n');
  return html.includes('</body>')
    ? html.replace('</body>', `${tags}\n</body>`)
    : html + tags;
}

function proxy(req, res) {
  const upstream = http.request(`${ORIGIN}${req.url}`, {
    method: req.method,
    headers: { ...req.headers, host: new URL(ORIGIN).host },
  }, (up) => {
    const type = up.headers['content-type'] || '';
    if (type.includes('text/html')) {
      const chunks = [];
      up.on('data', (c) => chunks.push(c));
      up.on('end', () => {
        const body = Buffer.from(inject(Buffer.concat(chunks).toString('utf8')));
        const headers = { ...up.headers };
        delete headers['content-length'];
        delete headers['transfer-encoding'];
        headers['content-length'] = body.length;
        res.writeHead(up.statusCode || 502, headers);
        res.end(body);
      });
      return;
    }
    res.writeHead(up.statusCode || 502, up.headers);
    up.pipe(res);
  });
  upstream.on('error', (err) => {
    if (res.headersSent) { res.destroy(); return; }
    res.writeHead(502, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end(`No pude llegar al dashboard en ${ORIGIN}\n${err.message}\n`);
  });
  req.pipe(upstream);
}

// -- http ------------------------------------------------------------

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const route = url.pathname;

  try {
    if (route === '/__dev/overlay.js') {
      return sendFile(res, path.join(DEV_DIR, 'overlay.js'), 'text/javascript; charset=utf-8');
    }
    if (route === '/__dev/overlay.css') {
      return sendFile(res, path.join(DEV_DIR, 'overlay.css'), 'text/css; charset=utf-8');
    }
    if (route === '/__dev/events') {
      res.writeHead(200, {
        'Content-Type': 'text/event-stream',
        'Cache-Control': 'no-store',
        Connection: 'keep-alive',
      });
      res.write('retry: 1000\n\n');
      clients.add(res);
      req.on('close', () => clients.delete(res));
      return;
    }
    if (route === '/__dev/notes' && req.method === 'GET') {
      return sendJson(res, 200, readStore());
    }
    if (route === '/__dev/notes' && req.method === 'POST') {
      const payload = JSON.parse(await readBody(req));
      const text = String(payload.body || '').trim();
      if (!text) return sendJson(res, 400, { error: 'La nota está vacía' });
      const note = addNote({
        url: String(payload.url || ''),
        selector: String(payload.selector || ''),
        path: String(payload.path || ''),
        tag: String(payload.tag || ''),
        text: String(payload.text || ''),
        pos: String(payload.pos || ''),
        viewport: String(payload.viewport || ''),
        device: String(payload.device || 'compu'),
        body: text,
      });
      return sendJson(res, 201, note);
    }
    const match = route.match(/^\/__dev\/notes\/(\d+)$/);
    if (match && req.method === 'PATCH') {
      const payload = JSON.parse(await readBody(req));
      const note = updateNote(Number(match[1]), payload);
      return note ? sendJson(res, 200, note) : sendJson(res, 404, { error: 'No existe' });
    }
    const msgMatch = route.match(/^\/__dev\/notes\/(\d+)\/messages$/);
    if (msgMatch && req.method === 'POST') {
      const payload = JSON.parse(await readBody(req));
      const text = String(payload.body || '').trim();
      if (!text) return sendJson(res, 400, { error: 'El mensaje está vacío' });
      const note = storeAddMessage(Number(msgMatch[1]), String(payload.author || 'vos'), text);
      return note ? sendJson(res, 201, note) : sendJson(res, 404, { error: 'No existe' });
    }
    if (match && req.method === 'DELETE') {
      const ok = deleteNote(Number(match[1]));
      return sendJson(res, ok ? 200 : 404, { ok });
    }
  } catch (err) {
    return sendJson(res, 400, { error: err.message });
  }

  proxy(req, res);
});

function lanAddress() {
  for (const list of Object.values(os.networkInterfaces())) {
    for (const net of list || []) {
      if (net.family === 'IPv4' && !net.internal) return net.address;
    }
  }
  return null;
}

function listen(port) {
  return new Promise((resolve, reject) => {
    const onError = (err) => {
      server.removeListener('listening', onListening);
      if (err.code === 'EADDRINUSE' && port < port + 20) resolve(listen(port + 1));
      else reject(err);
    };
    const onListening = () => {
      server.removeListener('error', onError);
      resolve(port);
    };
    server.once('error', onError);
    server.once('listening', onListening);
    server.listen(port, '0.0.0.0');
  });
}

function shutdown() {
  if (spawned) spawned.kill();
  process.exit(0);
}
process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);

await ensureOrigin();
watchDashboard();
const port = await listen(WANTED_PORT);
const local = `http://127.0.0.1:${port}/`;
const lan = lanAddress();

console.log('');
console.log(`  KairoPad dashboard · dev`);
console.log(`  ${local}`);
if (lan) console.log(`  http://${lan}:${port}/   (desde el celular)`);
console.log(`  Notas: ${path.relative(ROOT, NOTES_FILE)}`);
console.log(`  Click en "Anotar" (o Alt+N) y después en el elemento.`);
console.log('');

if (OPEN) {
  const opener = spawn('xdg-open', [local], { stdio: 'ignore', detached: true });
  opener.unref();
}
