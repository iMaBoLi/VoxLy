// Recognition off the main thread. Messages are handled strictly in order.
import { createEngine } from './engine.js';
import { get } from './store.js';

let engine;
let loaded = '';
let queue = Promise.resolve();

const handlers = {
  async start({ files, lang, highAccuracy, hotwords }) {
    engine ??= await createEngine(await (await fetch('engine.wasm')).arrayBuffer());
    if (loaded !== files.join()) {
      loaded = '';
      engine.load(...(await Promise.all(files.map(async (name) => new Uint8Array(await get(name))))));
      loaded = files.join();
    }
    engine.start(lang, highAccuracy, hotwords);
    postMessage({ type: 'ready' });
  },
  audio: ({ samples }) => postMessage({ type: 'text', json: engine.push(samples) }),
  stop: () => postMessage({ type: 'done', json: engine.finish() }),
};

onmessage = ({ data }) => {
  queue = queue.then(() => handlers[data.type](data)).catch((e) => postMessage({ type: 'error', message: e.message }));
};
