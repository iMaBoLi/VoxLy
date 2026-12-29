// The screens of the Android app (ui/*.kt, MainViewModel.kt, TypingService.kt), in the browser.
import * as dictation from './dictation.js';
import { icons } from './icons.js';
import { Transcript, autoAction, fieldWriter, hotwords, joined, parseCatalog, relativeTime, spoken } from './logic.js';
import * as models from './models.js';

const catalog = parseCatalog(await (await fetch('Catalog.kt')).text());
const $ = (s, root = document) => root.querySelector(s);
const svg = (name) => `<svg viewBox="0 0 24 24" aria-hidden="true">${icons[name]}</svg>`;
const esc = (s) => s.replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
const iconButton = (act, name, label, attrs = '') => `<button class="icon" data-act="${act}" aria-label="${label}" title="${label}" ${attrs}>${svg(name)}</button>`;
const megabytes = (bytes) => `${Math.floor(bytes / 1e6)} MB`;
const load = (key, fallback) => { try { return JSON.parse(localStorage[key]); } catch { return fallback; } };

const settings = { modelId: 'fa', lang: 'fa', highAccuracy: true, hotwords: '', fontSize: 22, keepScreenOn: true, theme: 'system', voiceCommands: true, autoListen: true, typing: false, ...load('settings') };
let history_ = load('history', []);
let installed = await models.installed(catalog);
let screen = 'home';
let text = '';
let live = new Transcript();
let recording = 'idle'; // idle | preparing | listening | finishing
let level = 0, loudness = 0, listeningSince = 0;
const downloads = new Map(); // model id -> { progress, abort }
let query = { models: '', history: '' };
const sent = [];
let draft = '';
let dictating = false; // the floating bubble owns the current recording

const say_ = (value) => (settings.voiceCommands ? spoken(value) : value);
const wordCount = (value) => value.split(/\s+/).filter(Boolean).length;
const dock = (act, name, label) => `<button class="dock-button" data-act="${act}"><i>${svg(name)}</i>${label}</button>`;
const model = () => catalog.models.find((m) => m.id === settings.modelId) ?? catalog.models[0];
const ready = () => installed.has(model().id);

function save(change) {
  Object.assign(settings, change);
  localStorage.settings = JSON.stringify(settings);
  applyTheme();
}
function saveHistory(entries) {
  history_ = entries;
  localStorage.history = JSON.stringify(entries);
}
const dark = matchMedia('(prefers-color-scheme: dark)');
const applyTheme = () => { document.documentElement.dataset.theme = settings.theme === 'system' ? (dark.matches ? 'dark' : 'light') : settings.theme; };
dark.onchange = applyTheme;
applyTheme();

let snackbarTimer;
function say(message, action, onAction) {
  const bar = $('#snackbar');
  bar.innerHTML = `<span>${esc(message)}</span>${action ? `<button>${action}</button>` : ''}`;
  bar.hidden = false;
  if (action) $('button', bar).onclick = () => { bar.hidden = true; onAction(); };
  clearTimeout(snackbarTimer);
  snackbarTimer = setTimeout(() => (bar.hidden = true), action ? 8000 : 4000);
}

// ---- recording ----

let wakeLock;
async function keepAwake(on) {
  if (on && settings.keepScreenOn) wakeLock = await navigator.wakeLock?.request('screen').catch(() => undefined);
  else { await wakeLock?.release(); wakeLock = undefined; }
}

const config = () => ({
  files: models.assets(catalog, model()).map((a) => a.localName),
  lang: settings.lang,
  highAccuracy: settings.highAccuracy,
  hotwords: hotwords(settings.hotwords),
});

function toggleRecording() {
  if (recording === 'idle') start();
  else if (recording !== 'finishing') stop();
}
function stop() {
  if (recording === 'idle') return;
  recording = 'finishing';
  dictation.stop();
  update();
}

async function start() {
  if (!ready() || recording !== 'idle') return;
  recording = 'preparing';
  live = new Transcript();
  let final;
  const running = dictation.run(config(), {
    onReady() { if (recording === 'preparing') { recording = 'listening'; listeningSince = Date.now(); update(); } },
    onLevel: (l) => (level = l),
    onText(t) { live = t; update(); },
  });
  update();
  keepAwake(true);
  try {
    final = await running;
  } catch (e) {
    final = e.transcript;
    if (e.name === 'NotAllowedError') say('Microphone permission is needed to transcribe', 'Settings', () => say("Open the lock icon in the address bar and allow the microphone."));
    else say(`Transcription stopped: ${e.message}`);
  }
  const said = say_(final.fullText.trim());
  if (said) {
    text = joined(text, said);
    saveHistory([{ time: Date.now(), text: said }, ...history_]);
  }
  live = new Transcript();
  level = 0;
  recording = 'idle';
  keepAwake(false);
  update();
}
document.addEventListener('visibilitychange', () => { if (document.hidden) { stop(); dictation.stop(); } });

// ---- models ----

async function download(m) {
  if (downloads.has(m.id)) return;
  const job = { progress: 0, abort: new AbortController() };
  downloads.set(m.id, job);
  render();
  try {
    await models.download(catalog, m, job.abort.signal, (p) => {
      job.progress = p;
      for (const bar of document.querySelectorAll(`progress[data-model="${m.id}"]`)) bar.value = p;
    });
    installed = await models.installed(catalog);
    if (!ready()) select(m, m.languages[0].code);
  } catch (e) {
    if (e.name !== 'AbortError') say(`Download didn't finish. Check your connection and tap again to resume. (${e.message})`);
  }
  downloads.delete(m.id);
  render();
}
function select(m, lang) {
  if (recording === 'idle' && !dictating) save({ modelId: m.id, lang });
}
async function remove(m) {
  if (recording !== 'idle' || dictating) return;
  dictation.unload();
  await models.remove(m);
  installed = await models.installed(catalog);
  render();
}

// ---- screens ----

const titles = { home: 'VoxLy', models: 'Models', history: 'History', settings: 'Settings', chat: 'Test chat' };

const views = {
  home() {
    const m = model();
    const language = m.languages.find((l) => l.code === settings.lang) ?? m.languages[0];
    const job = downloads.get(m.id);
    const paper = ready()
      ? `<textarea class="transcript" dir="auto" aria-label="Transcript" placeholder="Tap the button and speak. The text appears here."></textarea><div class="transcript live" dir="auto"></div>`
      : `<div class="first"><h2>Your voice becomes text on this phone</h2>
          <p>Download the ${m.languages[0].title} model once (${megabytes(m.asset.size)}). After that, no internet is needed.</p>
          ${job ? `<progress data-model="${m.id}" value="${job.progress}"></progress>` : '<button class="filled" data-act="download">Download model</button>'}
          ${iconButton('models', 'translate', 'Other languages')}</div>`;
    return `<div class="home"><div class="tools"><button class="chip" data-act="models">${svg('translate')}${language.title}</button>
      <button class="chip" data-act="speak">Read aloud</button></div>
      <div class="paper">${paper}</div>
      <canvas class="wave" aria-hidden="true"></canvas>
      <div class="status"></div>
      <div class="actions">
        ${dock('copy', 'content_copy', 'Copy')}${dock('share', 'share', 'Share')}
        <div class="orb"><canvas width="256" height="256" aria-hidden="true"></canvas><button data-act="record"></button></div>
        ${dock('save', 'save_alt', 'Save')}${dock('clear', 'delete_sweep', 'Clear')}
      </div></div>`;
  },

  models() {
    return `<div class="list"><label class="field"><span>Search languages</span><input data-query="models" value="${esc(query.models)}"></label><div class="list" style="padding:0"></div></div>`;
  },

  history() {
    if (!history_.length) return '<div class="empty">Each recording is kept here after you stop.</div>';
    return `<div class="list"><label class="field"><span>Search history</span><input data-query="history" value="${esc(query.history)}"></label><div class="list" style="padding:0"></div></div>`;
  },

  settings() {
    const toggle = (key, title, note) => `<label class="row"><span class="grow">${title}${note ? `<br><span class="small muted">${note}</span>` : ''}</span>
      <input type="checkbox" role="switch" class="switch" data-setting="${key}" ${settings[key] ? 'checked' : ''}></label>`;
    return `<div class="list settings">
      <div class="card pad"><span class="title">Type into other apps</span>
        <span class="small">Tap a message box in Telegram or any app and speak; the words are typed live. A floating microphone pauses it. It uses Android's accessibility permission only to write into the field you are typing in. Nothing leaves your phone.</span>
        <span class="small muted">A browser cannot draw over other apps, so here it is tried in a test chat.</span>
        <button class="filled" data-act="typing">${settings.typing ? 'On. Manage' : 'Turn on'}</button>
        ${settings.typing ? '<button class="filled" data-act="chat">Open test chat</button>' : ''}</div>
      ${toggle('highAccuracy', 'High accuracy', 'More accurate, uses more battery. Turn off on a slow phone.')}
      ${toggle('voiceCommands', 'Voice commands', 'Say "new line", "new paragraph" or "question mark" (Persian too).')}
      ${toggle('autoListen', 'Listen automatically', 'In other apps, tap a message box and just speak. Tap the floating microphone to pause.')}
      ${toggle('keepScreenOn', 'Keep screen on while recording')}
      <div><label class="field"><span>Keywords</span><textarea data-setting="hotwords" rows="3">${esc(settings.hotwords)}</textarea></label>
        <div class="small muted" style="padding:4px 16px 0">Names and terms to spell correctly, one per line.</div></div>
      <label>Text size<input type="range" min="16" max="36" step="any" data-setting="fontSize" value="${settings.fontSize}"></label>
      <div>Theme<div class="row">${['system', 'light', 'dark'].map((t) => `<button class="chip filter" data-act="theme" data-value="${t}" aria-pressed="${settings.theme === t}">${t[0].toUpperCase() + t.slice(1)}</button>`).join('')}</div></div>
      <div class="small muted">Audio never leaves your phone; internet is only used to download models. VoxLy is GPL-3.0, built on tinyasr.</div></div>`;
  },

  chat() {
    return `<div class="chat">${sent.map((s) => `<div class="message" dir="auto">${esc(s)}</div>`).join('')}</div>
      <div class="composer" style="padding-bottom:0"><label class="field"><span>Password (dictation is refused here)</span><input type="password"></label></div>
      <div class="composer"><label class="field"><span>Message</span><textarea id="draft" dir="auto" rows="2">${esc(draft)}</textarea></label><button class="filled" data-act="send">Send</button></div>
      <button class="bubble" aria-label="Start dictation" hidden><b></b></button>`;
  },
};

function renderList() {
  const list = $('#screen .list .list');
  if (!list) return;
  if (screen === 'models') {
    const q = query.models;
    list.innerHTML = catalog.models.filter((m) => m.languages.some((l) => l.title.includes(q) || l.code.startsWith(q.toLowerCase()))).map((m) => {
      const have = installed.has(m.id), job = downloads.get(m.id);
      const button = job ? iconButton('cancel', 'close', 'Cancel download')
        : have ? iconButton('delete', 'delete', 'Delete model', recording !== 'idle' ? 'disabled' : '')
        : iconButton('download', 'download', 'Download model');
      return `<div class="card" data-id="${m.id}"><div class="row"><div class="grow"><div class="title">${m.languages.map((l) => l.title).join(', ')}</div>
        <div class="small muted">${have ? 'Installed' : megabytes(m.asset.size)}</div></div>${button}</div>
        ${job ? `<progress data-model="${m.id}" value="${job.progress}"></progress>` : ''}
        ${have ? m.languages.map((l) => `<button class="chip filter" data-act="language" data-value="${l.code}" aria-pressed="${settings.modelId === m.id && settings.lang === l.code}">${l.title}</button>`).join('') : ''}</div>`;
    }).join('');
  } else {
    const q = query.history.trim().toLowerCase();
    list.innerHTML = history_.map((e, i) => [e, i]).sort(([a], [b]) => !!b.pinned - !!a.pinned).map(([e, i]) => (e.text.toLowerCase().includes(q) ? `<div class="card" data-index="${i}">
      <button class="clamp" dir="auto" data-act="open">${esc(e.text)}</button>
      <div class="row"><span class="grow small muted">${relativeTime(e.time)}</span><button class="icon pin" data-act="pin" aria-label="${e.pinned ? 'Unpin' : 'Pin'}" aria-pressed="${!!e.pinned}">★</button>${iconButton('shareEntry', 'share', 'Share')}${iconButton('deleteEntry', 'delete', 'Delete')}</div></div>` : '')).join('');
  }
}

function render() {
  $('#bar').innerHTML = `${screen === 'home' ? '' : iconButton('back', 'arrow_back', 'Back')}${screen === 'home' ? '<img class="logo" src="logo.svg" alt="">' : ''}<h1>${titles[screen]}</h1>
    ${screen === 'home' ? iconButton('history', 'history', 'History') + iconButton('settings', 'settings', 'Settings') : ''}`;
  const scroll = $('#screen > .list')?.scrollTop;
  const same = $('#screen').dataset.name === screen;
  $('#screen').innerHTML = views[screen]();
  $('#screen').dataset.name = screen;
  renderList();
  if (same && scroll) $('#screen > .list').scrollTop = scroll;
  if (screen === 'chat') setupBubble();
  update();
}

/** Refreshes the parts of the home screen that change while recording, without rebuilding it. */
function update() {
  if (screen !== 'home') return;
  const busy = recording !== 'idle';
  $('.chip').disabled = busy;
  const area = $('textarea.transcript');
  if (area) {
    const shown = $('.live');
    area.hidden = busy;
    shown.hidden = !busy;
    area.style.fontSize = shown.style.fontSize = `${settings.fontSize}px`;
    if (!busy) {
      if (area.value !== text) area.value = text;
    } else {
      const settled = say_(live.committedText);
      const full = say_(live.fullText);
      const whole = joined(text, full);
      const solid = settled ? joined(text, settled) : text;
      const from = settled ? solid.length : text.trimEnd().length;
      shown.innerHTML = esc(solid) + (full ? `<span class="faint">${esc(whole.slice(from))}</span>` : '');
      shown.scrollTo({ top: shown.scrollHeight, behavior: 'smooth' });
    }
  }
  status();
  for (const act of ['copy', 'share', 'save', 'clear', 'speak']) $(`[data-act=${act}]`).disabled = busy || !text.trim();
  const button = $('.orb button');
  button.disabled = !ready() || recording === 'finishing';
  const state = recording === 'finishing' ? 'finishing' : busy ? 'rec' : 'idle';
  if (button.dataset.state !== state) {
    button.dataset.state = state;
    button.className = state === 'rec' ? 'rec' : '';
    button.innerHTML = state === 'finishing' ? '<span class="spinner"></span>' : svg(state === 'rec' ? 'stop' : 'mic');
    button.ariaLabel = state === 'idle' ? 'Start recording' : 'Stop recording';
  }
}

function status() {
  const line = $('.status');
  if (!line) return;
  const s = Math.floor((Date.now() - listeningSince) / 1000);
    line.textContent = {
    idle: !ready() ? '' : !text.trim() ? 'Tap to speak' : `${wordCount(text)} words · ${text.length} characters`,
    preparing: 'Loading model…',
    listening: `Listening  ${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')} · ${wordCount(live.fullText)} words`,
    finishing: 'Finishing…',
  }[recording];
}
setInterval(() => recording === 'listening' && status(), 500);

/** VoiceWave and VoiceOrb from ui/Voice.kt. */
function draw(time) {
  requestAnimationFrame(draw);
  loudness += (level - loudness) * 0.25;
  $('#app').style.setProperty('--voice', loudness.toFixed(3));
  $('#app').classList.toggle('listening', recording === 'listening' || dictating);
  const wave = $('canvas.wave');
  if (!wave) return;
  const active = recording !== 'idle';
  const ratio = devicePixelRatio, width = wave.clientWidth, height = 56;
  if (wave.width !== Math.round(width * ratio)) Object.assign(wave, { width: Math.round(width * ratio), height: height * ratio });
  const g = wave.getContext('2d');
  g.setTransform(ratio, 0, 0, ratio, 0, 0);
  g.clearRect(0, 0, width, height);
  const gradient = g.createLinearGradient(0, 0, width, 0);
  [[0, '#35D0E5'], [0.5, '#7C6CFF'], [1, '#35D0E5']].forEach((stop) => gradient.addColorStop(...stop));
  const phase = active ? ((time % 1400) / 1400) * 2 * Math.PI : 0;
  for (let layer = 0; layer <= 2; layer++) {
    const size = ((0.06 + loudness * 0.9) * height / 2) * (1 - layer * 0.28);
    g.beginPath();
    for (let i = 0; i <= 80; i++) {
      const t = i / 80;
      g.lineTo(t * width, height / 2 + size * Math.sin(Math.PI * t) * Math.sin(t * (9 + layer * 3) + phase * (layer + 1)));
    }
    g.strokeStyle = gradient;
    g.globalAlpha = 1 - layer * 0.35;
    g.lineWidth = 3 - layer;
    g.stroke();
  }
  g.globalAlpha = 1;
  const rings = $('.orb canvas').getContext('2d');
  rings.clearRect(0, 0, 256, 256);
  if (recording === 'idle' || recording === 'finishing') return;
  const pulse = (time % 1600) / 1600;
  rings.fillStyle = rings.strokeStyle = '#FF5A5F';
  rings.globalAlpha = 0.22;
  rings.beginPath(); rings.arc(128, 128, 80 + loudness * 40, 0, 7); rings.fill();
  rings.globalAlpha = (1 - pulse) * 0.6;
  rings.lineWidth = 4;
  rings.beginPath(); rings.arc(128, 128, 80 + pulse * 48, 0, 7); rings.stroke();
  rings.globalAlpha = 1;
}

// ---- the floating microphone (TypingService.kt, MicBubble.kt) ----

let place = { x: Infinity, y: 200 };
let refreshBubble = () => {};
let paused = false; // the bubble was tapped off; lasts until the field loses focus
let dictationField; // the field the current dictation writes into
// Chrome has no onfocusin property, so these must be listeners.
for (const type of ['focusin', 'focusout']) document.addEventListener(type, () => setTimeout(() => $('.bubble') && refreshBubble()));

function setupBubble() {
  const bubble = $('.bubble');
  const app = $('#app');
  const position = () => {
    place = { x: Math.max(0, Math.min(place.x, app.clientWidth - 80)), y: Math.max(0, Math.min(place.y, app.clientHeight - 80)) };
    Object.assign(bubble.style, { left: `${place.x}px`, top: `${place.y}px` });
  };
  const show = () => {
    const on = document.activeElement;
    const editable = !!on?.matches('#screen input, #screen textarea');
    bubble.hidden = !settings.typing || !(dictating || editable);
    position();
    if (!editable) paused = false; // the browser's stand-in for "the keyboard closed"
    if (!settings.typing) return;
    const action = autoAction({
      auto: settings.autoListen, keyboard: editable, editable, password: on?.type === 'password',
      paused, running: dictating, sameField: on === dictationField,
    });
    if (action === 'start') listen();
    if (action === 'stop') dictation.stop();
  };
  const paint = () => {
    bubble.classList.toggle('rec', dictating);
    bubble.ariaLabel = dictating ? 'Stop dictation' : 'Start dictation';
    $('b', bubble).innerHTML = dictating ? '<svg viewBox="0 0 24 24"><rect x="4" y="4" width="16" height="16" rx="3"/></svg>' : svg('mic');
  };
  refreshBubble = show;
  let down, dragged;
  bubble.onpointerdown = (e) => {
    e.preventDefault(); // the text field keeps the focus
    bubble.setPointerCapture(e.pointerId);
    down = { x: e.clientX, y: e.clientY };
    dragged = false;
  };
  bubble.onpointermove = (e) => {
    if (!down) return;
    const dx = e.clientX - down.x, dy = e.clientY - down.y;
    if (!dragged && Math.abs(dx) < 8 && Math.abs(dy) < 8) return;
    dragged = true;
    place = { x: place.x + dx, y: place.y + dy };
    down = { x: e.clientX, y: e.clientY };
    position();
  };
  bubble.onpointerup = () => {
    down = undefined;
    if (dragged) return;
    paused = dictating;
    if (dictating) dictation.stop();
    else listen();
  };
  bubble.onkeydown = (e) => { if (e.key === 'Enter') bubble.onpointerup(); };
  const listen = () => dictate(() => { paint(); show(); });
  paint();
  show();
}

async function dictate(changed) {
  if (dictating) return;
  if (!ready()) { paused = true; return say('Open VoxLy and download a model first'); }
  const field = document.activeElement;
  if (!field?.matches('textarea, input') || field.type === 'password') return say('Tap a text field first');
  const write = fieldWriter(field);
  let stale = false;
  const type = (t) => {
    if (stale) return;
    stale = !field.isConnected || !write(say_(t.fullText.trim()));
    if (field.id === 'draft' && !stale) draft = field.value;
    if (stale) dictation.stop();
  };
  dictating = true;
  dictationField = field;
  changed();
  try {
    type(await dictation.run(config(), {
      onReady() {},
      onLevel: (l) => $('.bubble')?.style.setProperty('--level', l),
      onText: type,
    }));
    if (stale && !settings.autoListen) say('Dictation stopped: the text field changed');
  } catch (e) {
    paused = true;
    say(e.name === 'NotAllowedError' ? 'Open VoxLy and allow the microphone first' : `Transcription stopped: ${e.message}`);
  }
  dictating = false;
  if (screen === 'chat') setupBubble();
}

// ---- actions ----

function go(name) {
  if (name === screen) return;
  if (screen === 'chat') dictation.stop();
  if (name === 'home') return window.history.back();
  window.history.pushState(name, '');
  screen = name;
  render();
}
window.onpopstate = (e) => {
  if (screen === 'chat') dictation.stop();
  screen = e.state ?? 'home';
  render();
};
window.history.replaceState(null, '');

async function share(value) {
  if (navigator.share) return navigator.share({ text: value }).catch(() => {});
  await navigator.clipboard.writeText(value);
  say('Copied');
}

const actions = {
  back: () => window.history.back(),
  models: () => go('models'),
  history: () => go('history'),
  settings: () => go('settings'),
  chat: () => go('chat'),
  record: toggleRecording,
  download: (m) => download(m ?? model()),
  cancel: (m) => downloads.get(m.id)?.abort.abort(),
  delete: (m) => remove(m),
  language: (m, value) => { select(m, value); render(); },
  theme: (_, value) => { save({ theme: value }); render(); },
  copy: () => navigator.clipboard.writeText(text).then(() => say('Copied'), () => say("Couldn't copy")),
  share: () => share(text),
  save() {
    const link = Object.assign(document.createElement('a'), { href: URL.createObjectURL(new Blob([text], { type: 'text/plain' })), download: `voxly-${Date.now()}.txt` });
    link.click();
    URL.revokeObjectURL(link.href);
    say('File saved');
  },
  clear() {
    const removed = text;
    text = '';
    update();
    say('Text cleared', 'Undo', () => { text = joined(removed, text).trimEnd(); update(); });
  },
  async typing() {
    if (settings.typing) save({ typing: false });
    else {
      try {
        (await navigator.mediaDevices.getUserMedia({ audio: true })).getTracks().forEach((t) => t.stop());
      } catch {
        return say('Microphone permission is needed to transcribe');
      }
      save({ typing: true });
    }
    render();
  },
  speak() {
    if (speechSynthesis.speaking) return speechSynthesis.cancel();
    const voice = speechSynthesis.getVoices().find((v) => v.lang.toLowerCase().startsWith(settings.lang));
    if (!voice) return say('This phone has no voice for the chosen language');
    speechSynthesis.speak(Object.assign(new SpeechSynthesisUtterance(text), { voice, lang: voice.lang }));
  },
  pin(_, __, entry) { entry.pinned = !entry.pinned; saveHistory(history_); render(); },
  send() {
    const field = $('#draft');
    if (field.value.trim()) sent.push(field.value);
    draft = field.value = '';
    if (dictating) dictation.stop();
    field.focus();
    $('.chat').insertAdjacentHTML('beforeend', sent.length ? `<div class="message" dir="auto">${esc(sent.at(-1))}</div>` : '');
  },
  open(_, __, entry) { if (recording === 'idle') { text = entry.text; window.history.back(); } },
  shareEntry: (_, __, entry) => share(entry.text),
  deleteEntry(_, __, entry) { saveHistory(history_.filter((e) => e !== entry)); render(); },
};

document.addEventListener('click', (e) => {
  const target = e.target.closest('[data-act]');
  if (!target || target.disabled) return;
  const m = catalog.models.find((x) => x.id === target.closest('[data-id]')?.dataset.id);
  const entry = history_[target.closest('[data-index]')?.dataset.index];
  actions[target.dataset.act](m, target.dataset.value, entry);
});
document.addEventListener('input', (e) => {
  const { dataset, value, type, checked } = e.target;
  if (e.target.matches('textarea.transcript')) { text = value; update(); }
  else if (e.target.id === 'draft') draft = value;
  else if (dataset.query) { query[dataset.query] = value; renderList(); }
  else if (dataset.setting) save({ [dataset.setting]: type === 'checkbox' ? checked : type === 'range' ? +value : value });
});

render();
requestAnimationFrame(draw);
