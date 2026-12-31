//! JNI bridge between `ir.voxly.app.asr.NativeAsr` and tinyasr.
//! Handles are raw boxes; Kotlin calls everything on one thread and frees sessions before their models.

use std::time::Instant;

use jni::objects::{JClass, JFloatArray, JObjectArray, JString};
use jni::sys::{jboolean, jfloat, jint, jlong, jstring};
use jni::JNIEnv;
use serde_json::{json, Value};
use tinyasr::{Event, Models, Options, Session, Word};

fn text(env: &mut JNIEnv, s: &JString) -> String {
    if s.is_null() {
        return String::new();
    }
    env.get_string(s).map(Into::into).unwrap_or_default()
}

fn fail(env: &mut JNIEnv, message: &str) -> jlong {
    let _ = env.throw_new("java/lang/IllegalStateException", message);
    0
}

#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_load(
    mut env: JNIEnv,
    _: JClass,
    asr: JString,
    vad: JString,
    para: JString,
    threads: jint,
) -> jlong {
    let (asr, vad, para) = (text(&mut env, &asr), text(&mut env, &vad), text(&mut env, &para));
    let mut models = match Models::load_file(&asr, &vad) {
        Ok(m) => m,
        Err(e) => return fail(&mut env, e),
    };
    if !para.is_empty() {
        if let Err(e) = models.set_para_file(Some(para.as_ref())) {
            return fail(&mut env, e);
        }
    }
    models.set_threads(threads.max(1) as usize);
    Box::into_raw(Box::new(models)) as jlong
}

#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_newSession(
    mut env: JNIEnv,
    _: JClass,
    models: jlong,
    lang: JString,
    beam: jint,
    low_cpu: jboolean,
    hotwords: JObjectArray,
    hotword_score: jfloat,
) -> jlong {
    // Safety: `models` comes from `load` and outlives the session (Kotlin's contract).
    let models: &'static Models = unsafe { &*(models as *const Models) };
    let lang = text(&mut env, &lang);
    let start = Instant::now();
    let options = Options {
        clock: Some(Box::new(move || start.elapsed().as_secs_f64())),
        beam: beam.max(1) as usize,
        low_cpu: low_cpu != 0,
        ..Options::default()
    };
    let mut session = match Session::new(models, &lang, options) {
        Ok(s) => s,
        Err(e) => return fail(&mut env, &e),
    };

    let count = env.get_array_length(&hotwords).unwrap_or(0);
    let mut phrases = Vec::new();
    for i in 0..count {
        if let Ok(item) = env.get_object_array_element(&hotwords, i) {
            phrases.push(text(&mut env, &JString::from(item)));
        }
    }
    let phrases: Vec<&str> = phrases.iter().map(String::as_str).collect();
    session.set_context_phrases(&phrases, hotword_score);

    Box::into_raw(Box::new(session)) as jlong
}

fn words<'a>(ws: impl Iterator<Item = &'a Word>) -> Value {
    ws.map(|w| json!({ "t": w.text, "j": w.join })).collect()
}

fn encode(env: &mut JNIEnv, events: Vec<Event>) -> jstring {
    let events: Value = events
        .iter()
        .filter_map(|event| match event {
            Event::Commit(w) => Some(json!({ "commit": words(w.iter()) })),
            Event::Replace(w) => Some(json!({ "replace": words(w.iter()) })),
            Event::Partial { open, tail } => Some(json!({ "partial": words(open.iter().chain(tail)) })),
            Event::Eou { .. } => None,
        })
        .collect();
    env.new_string(events.to_string()).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_push(
    mut env: JNIEnv,
    _: JClass,
    session: jlong,
    pcm: JFloatArray,
) -> jstring {
    // Safety: a live handle from `newSession`, used by one thread.
    let session = unsafe { &mut *(session as *mut Session<'static>) };
    let len = env.get_array_length(&pcm).unwrap_or(0);
    let mut samples = vec![0f32; len as usize];
    if env.get_float_array_region(&pcm, 0, &mut samples).is_err() {
        samples.clear();
    }
    let events = session.push(&samples);
    encode(&mut env, events)
}

#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_finish(mut env: JNIEnv, _: JClass, session: jlong) -> jstring {
    // Safety: as in `push`.
    let session = unsafe { &mut *(session as *mut Session<'static>) };
    let events = session.finish();
    encode(&mut env, events)
}

#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_freeSession(_: JNIEnv, _: JClass, session: jlong) {
    if session != 0 {
        // Safety: freed once.
        drop(unsafe { Box::from_raw(session as *mut Session<'static>) });
    }
}

#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_freeModels(_: JNIEnv, _: JClass, models: jlong) {
    if models != 0 {
        // Safety: freed once, after its sessions.
        drop(unsafe { Box::from_raw(models as *mut Models) });
    }
}

/// Pins the calling thread (and the threads it spawns) to the fastest cores; returns how many, 0 if unknown.
#[no_mangle]
pub extern "system" fn Java_ir_voxly_app_asr_NativeAsr_pinBigCores(_: JNIEnv, _: JClass) -> jint {
    #[cfg(target_os = "android")]
    {
        let capacity: Vec<u32> = (0..)
            .map_while(|n| std::fs::read_to_string(format!("/sys/devices/system/cpu/cpu{n}/cpu_capacity")).ok())
            .map(|s| s.trim().parse().unwrap_or(0))
            .collect();
        let max = capacity.iter().copied().max().unwrap_or(0);
        // Safety: an all-zero cpu_set_t is an empty set.
        let mut set: libc::cpu_set_t = unsafe { std::mem::zeroed() };
        let mut big = 0;
        for (cpu, c) in capacity.iter().enumerate() {
            if max > 0 && c * 10 >= max * 9 {
                unsafe { libc::CPU_SET(cpu, &mut set) };
                big += 1;
            }
        }
        if big > 0 && unsafe { libc::sched_setaffinity(0, std::mem::size_of_val(&set), &set) } == 0 {
            return big;
        }
    }
    // Desktop: the physical cores are about half of the logical ones.
    #[cfg(not(target_os = "android"))]
    {
        return (std::thread::available_parallelism().map_or(2, |n| n.get()) / 2).clamp(1, 4) as jint;
    }
    #[allow(unreachable_code)]
    0
}
