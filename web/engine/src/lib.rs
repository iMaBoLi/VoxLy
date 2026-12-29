//! The browser counterpart of native/src/lib.rs: the same tinyasr calls and the same JSON events, over a plain C ABI.
//! The host passes bytes through `alloc`, and reads a result as `result_ptr()` / returned length.

use serde_json::{json, Value};
use tinyasr::{Event, Files, Models, Options, Session, Word, DEFAULT_CONTEXT_SCORE};

#[link(wasm_import_module = "env")]
extern "C" {
    fn now() -> f64; // seconds, monotonic
}

static mut MODELS: Option<Box<Models>> = None;
static mut SESSION: Option<Session<'static>> = None;
static mut RESULT: String = String::new();

#[no_mangle]
pub extern "C" fn alloc(len: usize) -> *mut u8 {
    // 4-byte aligned, so the host can view it as f32 audio.
    Box::into_raw(vec![0u32; len.div_ceil(4)].into_boxed_slice()) as *mut u8
}

#[no_mangle]
pub unsafe extern "C" fn dealloc(ptr: *mut u8, len: usize) {
    drop(Box::from_raw(std::ptr::slice_from_raw_parts_mut(ptr as *mut u32, len.div_ceil(4))));
}

#[no_mangle]
pub unsafe extern "C" fn result_ptr() -> *const u8 {
    (*&raw const RESULT).as_ptr()
}

unsafe fn reply(s: String) -> usize {
    let len = s.len();
    RESULT = s;
    len
}

unsafe fn bytes<'a>(ptr: *const u8, len: usize) -> &'a [u8] {
    if len == 0 { &[] } else { std::slice::from_raw_parts(ptr, len) }
}

/// Returns 0, or the length of an error message.
#[no_mangle]
pub unsafe extern "C" fn load(a: *const u8, al: usize, v: *const u8, vl: usize, p: *const u8, pl: usize) -> usize {
    SESSION = None;
    MODELS = None;
    let loaded = Models::load(Files { asr: bytes(a, al), vad: bytes(v, vl) }).and_then(|mut m| {
        m.set_para(Some(bytes(p, pl)))?;
        Ok(m)
    });
    match loaded {
        Ok(m) => {
            MODELS = Some(Box::new(m));
            0
        }
        Err(e) => reply(e.to_string()),
    }
}

/// `hotwords`: one phrase per line. Returns 0, or the length of an error message.
#[no_mangle]
pub unsafe extern "C" fn new_session(l: *const u8, ll: usize, beam: usize, low_cpu: u32, h: *const u8, hl: usize) -> usize {
    SESSION = None;
    let Some(models) = (*&raw const MODELS).as_deref() else { return reply("no model loaded".into()) };
    let options = Options {
        clock: Some(Box::new(|| unsafe { now() })),
        beam: beam.max(1),
        low_cpu: low_cpu != 0,
        ..Options::default()
    };
    let lang = String::from_utf8_lossy(bytes(l, ll));
    match Session::new(models, &lang, options) {
        Ok(mut session) => {
            let hotwords = String::from_utf8_lossy(bytes(h, hl));
            let phrases: Vec<&str> = hotwords.lines().collect();
            session.set_context_phrases(&phrases, DEFAULT_CONTEXT_SCORE);
            SESSION = Some(session);
            0
        }
        Err(e) => reply(e),
    }
}

fn words<'a>(ws: impl Iterator<Item = &'a Word>) -> Value {
    ws.map(|w| json!({ "t": w.text, "j": w.join })).collect()
}

unsafe fn encode(events: Vec<Event>) -> usize {
    let events: Value = events
        .iter()
        .filter_map(|event| match event {
            Event::Commit(w) => Some(json!({ "commit": words(w.iter()) })),
            Event::Replace(w) => Some(json!({ "replace": words(w.iter()) })),
            Event::Partial { open, tail } => Some(json!({ "partial": words(open.iter().chain(tail)) })),
            Event::Eou { .. } => None,
        })
        .collect();
    reply(events.to_string())
}

/// `n` samples of 16 kHz mono f32. Returns the length of the JSON events.
#[no_mangle]
pub unsafe extern "C" fn push(pcm: *const f32, n: usize) -> usize {
    match (*&raw mut SESSION).as_mut() {
        Some(s) => encode(s.push(std::slice::from_raw_parts(pcm, n))),
        None => reply("[]".into()),
    }
}

#[no_mangle]
pub unsafe extern "C" fn finish() -> usize {
    let result = match (*&raw mut SESSION).as_mut() {
        Some(s) => encode(s.finish()),
        None => reply("[]".into()),
    };
    SESSION = None;
    result
}
