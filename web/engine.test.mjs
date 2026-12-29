// End to end: real model, real audio. Usage: node web/engine.test.mjs <engine.wasm> <model dir> <16k mono wav> <word>
import { readFileSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import assert from 'node:assert';
import { createEngine } from './public/engine.js';

const [wasm, dir, wav, word] = process.argv.slice(2);
const file = (n) => new Uint8Array(gunzipSync(readFileSync(`${dir}/${n}`)));
const engine = await createEngine(readFileSync(wasm));
engine.load(file('en-ru-uk.tzf.gz'), file('silero_vad.onnx.gz'), file('tinypar.tpar.gz'));
engine.start('en', true, ['VoxLy']);
const raw = readFileSync(wav).subarray(44);
const pcm = Float32Array.from({ length: raw.length / 2 }, (_, i) => raw.readInt16LE(i * 2) / 32768);
const started = performance.now();
let events = [];
for (let i = 0; i < pcm.length; i += 1600) events.push(...JSON.parse(engine.push(pcm.subarray(i, i + 1600))));
events.push(...JSON.parse(engine.finish()));
const said = events.flatMap((e) => e.replace ?? e.commit ?? []).map((w) => w.t).join(' ');
console.log(`${(pcm.length / 16000).toFixed(1)}s audio in ${((performance.now() - started) / 1000).toFixed(1)}s: ${said}`);
assert.match(said.toLowerCase(), new RegExp(word));
assert.throws(() => engine.start('xx', true, []), /does not have the language/);
