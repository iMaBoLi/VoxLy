// Model downloads: resumable while the tab is open, checksum-verified, unpacked into IndexedDB (ModelStore.kt).
import * as store from './store.js';

const partial = new Map(); // asset name -> chunks received so far

async function fetchAsset(asset, signal, onBytes) {
  const chunks = partial.get(asset.name) ?? [];
  let done = chunks.reduce((n, c) => n + c.length, 0);
  if (done < asset.size) {
    const response = await fetch(asset.url, { signal, headers: done ? { Range: `bytes=${done}-` } : {} });
    if (response.status !== 206) {
      if (!response.ok) throw new Error(`server answered ${response.status}`);
      chunks.length = done = 0;
    }
    partial.set(asset.name, chunks);
    const reader = response.body.getReader();
    for (let r; !(r = await reader.read()).done; ) {
      chunks.push(r.value);
      onBytes((done += r.value.length));
    }
  }
  if (done < asset.size) throw new Error('download incomplete');
  const blob = new Blob(chunks);
  partial.delete(asset.name);
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', await blob.arrayBuffer()));
  if ([...digest].map((b) => b.toString(16).padStart(2, '0')).join('') !== asset.sha256) throw new Error('checksum mismatch');
  const unpacked = blob.stream().pipeThrough(new DecompressionStream('gzip'));
  await store.put(asset.localName, await new Response(unpacked).arrayBuffer());
}

export const assets = (catalog, model) => [model.asset, catalog.vad, catalog.paragraphs];

export async function download(catalog, model, signal, onProgress) {
  const have = new Set(await store.names());
  const missing = assets(catalog, model).filter((a) => !have.has(a.localName));
  const total = missing.reduce((n, a) => n + a.size, 0) || 1;
  let before = 0;
  for (const asset of missing) {
    await fetchAsset(asset, signal, (n) => onProgress((before + n) / total));
    before += asset.size;
  }
}

export async function installed(catalog) {
  const have = new Set(await store.names());
  return new Set(catalog.models.filter((m) => assets(catalog, m).every((a) => have.has(a.localName))).map((m) => m.id));
}

/** The shared VAD and paragraph files stay. */
export const remove = (model) => { partial.delete(model.asset.name); return store.remove(model.asset.localName); };
