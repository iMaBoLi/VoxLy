// Loads the wasm engine and wraps its C ABI. Used by the worker and by the engine test.
export async function createEngine(wasm) {
  const { instance } = await WebAssembly.instantiate(wasm, { env: { now: () => performance.now() / 1000 } });
  const x = instance.exports;
  const give = (bytes) => {
    const ptr = x.alloc(bytes.length);
    new Uint8Array(x.memory.buffer, ptr, bytes.length).set(bytes);
    return [ptr, bytes.length];
  };
  const take = (len) => new TextDecoder().decode(new Uint8Array(x.memory.buffer, x.result_ptr(), len).slice());
  const check = (len) => { if (len) throw new Error(take(len)); };
  const utf8 = (s) => new TextEncoder().encode(s);
  return {
    load(asr, vad, para) {
      const args = [give(asr), give(vad), give(para)];
      try { check(x.load(...args.flat())); } finally { args.forEach((a) => x.dealloc(...a)); }
    },
    start(lang, highAccuracy, hotwords) {
      const l = give(utf8(lang)), h = give(utf8(hotwords.join('\n')));
      try { check(x.new_session(...l, highAccuracy ? 4 : 1, highAccuracy ? 0 : 1, ...h)); }
      finally { x.dealloc(...l); x.dealloc(...h); }
    },
    push(samples) {
      const ptr = x.alloc(samples.length * 4);
      new Float32Array(x.memory.buffer, ptr, samples.length).set(samples);
      try { return take(x.push(ptr, samples.length)); } finally { x.dealloc(ptr, samples.length * 4); }
    },
    finish: () => take(x.finish()),
  };
}
