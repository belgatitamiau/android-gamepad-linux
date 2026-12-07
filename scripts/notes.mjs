#!/usr/bin/env node
// Read the dashboard notes from the terminal.
//
//   pnpm notes              open notes
//   pnpm notes all          every note
//   pnpm notes done 3       mark #3 as done
//   pnpm notes reopen 3     reopen #3
//   pnpm notes say 3 "..."  reply as the agent
//   pnpm notes rm 3         delete #3
import { NOTES_FILE, readStore, updateNote, addMessage as storeAddMessage, deleteNote } from './notes-store.mjs';

const args = process.argv.slice(2);
const [cmd, rawId] = args;
const id = Number(rawId);

function when(iso) {
  return iso ? new Date(iso).toLocaleString('es-AR', { hour12: false }) : '?';
}

function print(notes, total) {
  if (!notes.length) {
    console.log('No hay notas.');
    return;
  }
  for (const n of notes) {
    console.log(`#${n.id}  [${n.status}]  ${when(n.created)}  ${n.device || ''}`);
    console.log(`    dónde:    ${n.path || n.selector}`);
    console.log(`    selector: ${n.selector}`);
    if (n.text) console.log(`    dice:     "${n.text}"`);
    console.log(`    nota:     ${n.body}`);
    for (const m of n.messages || []) {
      console.log(`    ${m.author === 'agente' ? 'agente' : 'vos'}:     ${m.body}`);
    }
    console.log('');
  }
  const open = notes.filter((n) => n.status === 'open').length;
  console.log(`${notes.length} de ${total} nota(s) · ${open} abierta(s) · ${NOTES_FILE}`);
}

const store = readStore();

if (!cmd) {
  print(store.notes.filter((n) => n.status === 'open'), store.notes.length);
} else if (cmd === 'all') {
  print(store.notes, store.notes.length);
} else if (cmd === 'done' || cmd === 'reopen') {
  if (!id) {
    console.error('Falta el número de nota.');
    process.exit(1);
  }
  const note = updateNote(id, { status: cmd === 'done' ? 'done' : 'open' });
  console.log(note ? `#${id} ${cmd === 'done' ? 'resuelta' : 'reabierta'}` : `No existe #${id}`);
} else if (cmd === 'say') {
  const text = args.slice(2).join(' ').trim();
  if (!id || !text) {
    console.error('Uso: pnpm notes say <id> "mensaje"');
    process.exit(1);
  }
  const note = storeAddMessage(id, 'agente', text);
  console.log(note ? `#${id} respondida` : `No existe #${id}`);
} else if (cmd === 'rm') {
  if (!id) {
    console.error('Falta el número de nota.');
    process.exit(1);
  }
  console.log(deleteNote(id) ? `#${id} borrada` : `No existe #${id}`);
} else {
  console.error('Uso: pnpm notes [all|done <id>|reopen <id>|say <id> <mensaje>|rm <id>]');
  process.exit(1);
}
