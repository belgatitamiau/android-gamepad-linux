// Notes storage shared by the dev server and the notes CLI.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const NOTES_FILE = path.join(ROOT, 'notes', 'dashboard-notes.json');

export function readStore() {
  try {
    const data = JSON.parse(fs.readFileSync(NOTES_FILE, 'utf8'));
    if (!Array.isArray(data.notes)) return { notes: [] };
    return data;
  } catch {
    return { notes: [] };
  }
}

export function writeStore(store) {
  fs.mkdirSync(path.dirname(NOTES_FILE), { recursive: true });
  const tmp = `${NOTES_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(store, null, 2) + '\n');
  fs.renameSync(tmp, NOTES_FILE);
}

export function addNote(fields) {
  const store = readStore();
  const id = store.notes.reduce((max, n) => Math.max(max, n.id || 0), 0) + 1;
  const note = {
    id,
    status: 'open',
    created: new Date().toISOString(),
    ...fields,
  };
  store.notes.push(note);
  writeStore(store);
  return note;
}

export function updateNote(id, patch) {
  const store = readStore();
  const note = store.notes.find((n) => n.id === id);
  if (!note) return null;
  Object.assign(note, patch);
  writeStore(store);
  return note;
}

export function addMessage(id, author, body) {
  const store = readStore();
  const note = store.notes.find((n) => n.id === id);
  if (!note) return null;
  note.messages = note.messages || [];
  note.messages.push({
    author: author === 'agente' ? 'agente' : 'vos',
    body,
    at: new Date().toISOString(),
  });
  note.status = 'open';
  writeStore(store);
  return note;
}

export function deleteNote(id) {
  const store = readStore();
  const before = store.notes.length;
  store.notes = store.notes.filter((n) => n.id !== id);
  writeStore(store);
  return store.notes.length !== before;
}
