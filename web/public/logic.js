// Pure logic ported from the Kotlin app (Transcript.kt, FieldWriter.kt, EngineConfigs.kt, Catalog.kt).
const join = (words) => words.reduce((s, w) => s + (!w.j && s && !s.endsWith('\n') ? ' ' : '') + w.t, '');

export class Transcript {
  constructor(committed = [], partial = []) { Object.assign(this, { committed, partial }); }
  get committedText() { return join(this.committed); }
  get fullText() { return join([...this.committed, ...this.partial]); }
  apply(json) {
    return JSON.parse(json).reduce((t, e) => {
      if (e.commit) return new Transcript([...t.committed, ...e.commit]);
      if (e.replace) return new Transcript(e.replace);
      return new Transcript(t.committed, e.partial);
    }, this);
  }
}

export const joined = (before, added) => (before.trim() ? `${before.trimEnd()}\n${added}` : added);

export const hotwords = (s) => s.split(/[\n,\u060C]/).map((x) => x.trim()).filter(Boolean);

/** Writes a growing dictation at the cursor. Returns false once the user has changed the field. */
export function fieldWriter(field) {
  const text = field.value;
  const start = field.selectionStart ?? text.length;
  const head = text.slice(0, start);
  const before = !head || /\s$/.test(head) ? head : `${head} `;
  const after = text.slice(field.selectionEnd ?? start);
  let last = text;
  return (said) => {
    if (!said) return true;
    if (field.value !== last) return false;
    last = before + said + after;
    field.value = last;
    field.setSelectionRange(before.length + said.length, before.length + said.length);
    return true;
  };
}

export function parseCatalog(kotlin) {
  const revision = kotlin.match(/REVISION = "(\w+)"/)[1];
  const asset = (name, size, sha256) => ({
    name, size: +size, sha256, localName: name.replace(/\.gz$/, ''),
    url: `https://huggingface.co/TelegramMessenger/TinyASR/resolve/${revision}/models/${name}`,
  });
  const file = 'Asset\\("([^"]+)", (\\d+), "(\\w+)"\\)';
  const shared = (key) => asset(...kotlin.match(new RegExp(`val ${key} = ${file}`)).slice(1));
  const models = [...kotlin.matchAll(new RegExp(`Model\\("([\\w-]+)", ${file},\\s*listOf\\((.*)\\)\\),`, 'g'))].map((m) => ({
    id: m[1],
    asset: asset(m[2], m[3], m[4]),
    languages: [...m[5].matchAll(/Language\("([^"]+)", "([^"]+)"\)/g)].map((l) => ({ code: l[1], title: l[2] })),
  }));
  return { vad: shared('vad'), paragraphs: shared('paragraphs'), models };
}

export function relativeTime(time, now = Date.now()) {
  const minutes = Math.floor((now - time) / 60000);
  const plural = (n, unit) => `${n} ${unit}${n === 1 ? '' : 's'} ago`;
  if (minutes < 60) return plural(minutes, 'minute');
  if (minutes < 1440) return plural(Math.floor(minutes / 60), 'hour');
  const days = Math.floor(minutes / 1440);
  if (days === 1) return 'Yesterday';
  if (days < 7) return plural(days, 'day');
  return new Date(time).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}

/** Spoken commands (asr/Commands.kt). */
const commands = [
  ['new paragraph|پاراگراف جدید', '\n\n'], ['new line|خط جدید', '\n'],
  ['question mark', '?'], ['exclamation mark', '!'], ['علامت سوال', '؟'], ['علامت تعجب', '!'],
];
export const spoken = (text) => commands.reduce((out, [words, mark]) => {
  const after = mark.startsWith('\n') ? '[ \\t]*' : '';
  return out.replace(new RegExp(`[ \\t]*(?<![\\p{L}\\p{N}])(?:${words})(?![\\p{L}\\p{N}])[.,!?،؟]?${after}`, 'giu'), mark);
}, text);

/** What hands-free typing does next (overlay/AutoListen.kt). */
export function autoAction({ auto, keyboard, editable, password, paused, running, sameField }) {
  if (!auto) return 'keep';
  const wanted = keyboard && editable && !password;
  if (running) return wanted && sameField ? 'keep' : 'stop';
  return wanted && !paused ? 'start' : 'keep';
}
