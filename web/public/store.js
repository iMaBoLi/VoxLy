// Unpacked model files in IndexedDB; used by the page and by the worker.
const db = new Promise((resolve, reject) => {
  const open = indexedDB.open('voxly', 1);
  open.onupgradeneeded = () => open.result.createObjectStore('files');
  open.onsuccess = () => resolve(open.result);
  open.onerror = () => reject(open.error);
});
async function run(mode, action) {
  const tx = (await db).transaction('files', mode);
  const request = action(tx.objectStore('files'));
  return new Promise((resolve, reject) => {
    tx.oncomplete = () => resolve(request.result);
    tx.onabort = tx.onerror = () => reject(tx.error);
  });
}
export const get = (name) => run('readonly', (s) => s.get(name));
export const put = (name, data) => run('readwrite', (s) => s.put(data, name));
export const remove = (name) => run('readwrite', (s) => s.delete(name));
export const names = () => run('readonly', (s) => s.getAllKeys());
