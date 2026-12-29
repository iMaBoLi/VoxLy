// Run with: node --test web/logic.test.mjs
import { test } from 'node:test';
import assert from 'node:assert';
import { readFileSync } from 'node:fs';
import { Transcript, fieldWriter, hotwords, joined, parseCatalog, relativeTime, spoken, autoAction } from './public/logic.js';

const w = (t, j = false) => ({ t, j });

test('commit adds final words and clears the partial ones; replace swaps everything', () => {
  let t = new Transcript().apply('[{"partial":[{"t":"hel","j":false}]}]');
  assert.equal(t.fullText, 'hel');
  t = t.apply(JSON.stringify([{ commit: [w('hello')] }, { partial: [w('world')] }]));
  assert.deepEqual([t.committedText, t.fullText], ['hello', 'hello world']);
  t = t.apply(JSON.stringify([{ replace: [w('Hello.')] }]));
  assert.equal(t.fullText, 'Hello.');
});

test('joined words and line breaks get no space', () => {
  assert.equal(new Transcript().apply(JSON.stringify([{ commit: [w('中'), w('文', true), w('\n'), w('x')] }])).fullText, '中文 \nx');
});

test('new text goes on its own line', () => {
  assert.equal(joined('', 'b'), 'b');
  assert.equal(joined('a  ', 'b'), 'a\nb');
});

test('keywords split on new lines and Latin or Persian commas', () => {
  assert.deepEqual(hotwords(' a, b\n\nc\u060Cd '), ['a', 'b', 'c', 'd']);
});

test('field writer types at the cursor and keeps the text around it', () => {
  const field = { value: 'Hi there', selectionStart: 2, selectionEnd: 2 };
  field.setSelectionRange = (s) => { field.selectionStart = field.selectionEnd = s; };
  const write = fieldWriter(field);
  assert.equal(write('my'), true);
  assert.equal(write('my friend'), true);
  assert.equal(field.value, 'Hi my friend there');
  assert.equal(field.selectionStart, 'Hi my friend'.length);
});

test('field writer stops when the user sends or edits the message', () => {
  const field = { value: '', selectionStart: 0, selectionEnd: 0, setSelectionRange() {} };
  const write = fieldWriter(field);
  write('one');
  write('one two');
  field.value = '';
  assert.equal(write('one two three'), false);
  assert.equal(field.value, '');
});

test('the catalog is read from the Android source', () => {
  const c = parseCatalog(readFileSync(new URL('../app/src/main/java/ir/voxly/app/models/Catalog.kt', import.meta.url), 'utf8'));
  assert.equal(c.models.length, 38);
  assert.equal(c.models[0].id, 'fa');
  assert.equal(c.vad.localName, 'silero_vad.onnx');
  assert.equal(c.models.find((m) => m.id === 'th-lo').languages[1].title, 'Lao');
  assert.match(c.vad.url, /resolve\/fd84d0d9[0-9a-f]+\/models\/silero_vad\.onnx\.gz$/);
});

test('relative times read like Android', () => {
  const now = Date.UTC(2026, 11, 29, 12);
  assert.equal(relativeTime(now - 90_000, now), '1 minute ago');
  assert.equal(relativeTime(now - 2 * 3600_000, now), '2 hours ago');
  assert.equal(relativeTime(now - 30 * 3600_000, now), 'Yesterday');
});

test('spoken commands become punctuation and new lines, in English and Persian', () => {
  assert.equal(spoken('hello new line world'), 'hello\nworld');
  assert.equal(spoken('One. New paragraph. Two'), 'One.\n\nTwo');
  assert.equal(spoken('are you there question mark'), 'are you there?');
  assert.equal(spoken('سلام خط جدید خوبی علامت سوال'), 'سلام\nخوبی؟');
  assert.equal(spoken('a brand new linear model'), 'a brand new linear model');
});

test('hands-free: listens while a text field has the keyboard, never in passwords or when paused', () => {
  const at = { auto: true, keyboard: true, editable: true, password: false, paused: false, running: false, sameField: false };
  assert.equal(autoAction(at), 'start');
  assert.equal(autoAction({ ...at, running: true, sameField: true }), 'keep');
  assert.equal(autoAction({ ...at, running: true }), 'stop');
  assert.equal(autoAction({ ...at, keyboard: false, running: true, sameField: true }), 'stop');
  assert.equal(autoAction({ ...at, password: true }), 'keep');
  assert.equal(autoAction({ ...at, paused: true }), 'keep');
  assert.equal(autoAction({ ...at, auto: false, running: true, sameField: true }), 'keep');
});
