//! The microphone on its own thread and recognition on another. The loaded model is reused between
//! recordings and freed after a while without one.

use crate::loopback::Mixer;
use crate::settings::Settings;
use crate::text::Transcript;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::{channel, RecvTimeoutError, Sender};
use std::sync::Arc;
use std::time::{Duration, Instant};
use tinyasr::{Models, Options, Session, SAMPLE_RATE};
use windows::Win32::Foundation::{CloseHandle, HANDLE};
use windows::Win32::Media::Audio::*;
use windows::Win32::System::Threading::{CreateEventW, WaitForSingleObject};

/// What one recording needs: the files of the chosen model and the user's settings.
#[derive(Clone)]
pub struct Config {
    pub asr: PathBuf,
    pub vad: PathBuf,
    pub para: PathBuf,
    pub settings: Settings,
}

pub enum Command {
    /// Record until `stop` is set; every event carries `run`.
    Record { config: Config, stop: Arc<AtomicBool>, run: u32 },
    /// Frees the model, e.g. before its files are deleted.
    Unload(Sender<()>),
}

pub enum Event {
    Level(u32, f32),
    Text(u32, Transcript),
    Done(u32, Result<Transcript, String>),
}

/// Names of the microphones Windows offers, in device order.
pub fn microphones() -> Vec<String> {
    // Safety: the struct is plain data that the call fills.
    unsafe {
        (0..waveInGetNumDevs())
            .filter_map(|id| {
                let mut caps = WAVEINCAPSW::default();
                if waveInGetDevCapsW(id as usize, &mut caps, std::mem::size_of::<WAVEINCAPSW>() as u32) != 0 {
                    return None;
                }
                let name = caps.szPname; // a copy: the struct is packed
                let end = name.iter().position(|&c| c == 0).unwrap_or(name.len());
                Some(String::from_utf16_lossy(&name[..end]))
            })
            .collect()
    }
}

/// Removes rumble and lifts a quiet voice, chunk by chunk, in place.
struct Cleaner {
    high_pass: bool,
    auto_gain: bool,
    gain: f32,
    last_in: f32,
    last_out: f32,
    peak: f32,
    applied: f32,
}

impl Cleaner {
    fn clean(&mut self, chunk: &mut [f32]) {
        let mut top = 0f32;
        for x in chunk.iter_mut() {
            if self.high_pass {
                // one pole, about 75 Hz: hum, wind and handling noise
                self.last_out = *x - self.last_in + 0.97 * self.last_out;
                self.last_in = *x;
                *x = self.last_out;
            }
            top = top.max(x.abs());
        }
        // The loudest recent sound, forgotten over a few seconds; only ever boosts, at most 5 times.
        self.peak = top.max(self.peak * 0.98);
        let auto = if self.auto_gain { (0.5 / self.peak.max(0.1)).clamp(1.0, 5.0) } else { 1.0 };
        let wanted = auto * self.gain;
        if wanted == 1.0 && self.applied == 1.0 {
            return;
        }
        let step = (wanted - self.applied) / chunk.len() as f32;
        for x in chunk.iter_mut() {
            self.applied += step;
            *x = (*x * self.applied).clamp(-1.0, 1.0);
        }
        self.applied = wanted;
    }
}

const CHUNK: usize = SAMPLE_RATE as usize / 20; // 50 ms

/// Reads the microphone until `stop`, handing over cleaned 50 ms chunks.
fn record(s: &Settings, stop: &AtomicBool, mut on_chunk: impl FnMut(Vec<f32>)) -> Result<(), String> {
    let device = microphones().iter().position(|n| *n == s.mic).map_or(WAVE_MAPPER, |i| i as u32);
    let format = WAVEFORMATEX {
        wFormatTag: 1, // PCM
        nChannels: 1,
        nSamplesPerSec: SAMPLE_RATE,
        nAvgBytesPerSec: SAMPLE_RATE * 2,
        nBlockAlign: 2,
        wBitsPerSample: 16,
        cbSize: 0,
    };
    let failed = || "cannot open the microphone; check Windows privacy settings".to_string();
    // Safety: the buffers and headers outlive the device, which is reset and closed before they are dropped.
    unsafe {
        let ready: HANDLE = CreateEventW(None, false, false, None).map_err(|e| e.to_string())?;
        let mut input = HWAVEIN::default();
        if waveInOpen(Some(&mut input), device, &format, ready.0 as usize, 0, CALLBACK_EVENT) != 0 {
            let _ = CloseHandle(ready);
            return Err(failed());
        }
        let size = std::mem::size_of::<WAVEHDR>() as u32;
        // 40 buffers: two seconds, so a stall loses nothing.
        let mut buffers = vec![[0i16; CHUNK]; 40];
        let mut headers: Vec<WAVEHDR> = buffers
            .iter_mut()
            .map(|b| WAVEHDR {
                lpData: windows::core::PSTR(b.as_mut_ptr().cast()),
                dwBufferLength: (CHUNK * 2) as u32,
                ..Default::default()
            })
            .collect();
        for header in &mut headers {
            waveInPrepareHeader(input, header, size);
            waveInAddBuffer(input, header, size);
        }
        let mut result = if waveInStart(input) == 0 { Ok(()) } else { Err(failed()) };
        let mut cleaner = Cleaner {
            high_pass: s.high_pass,
            auto_gain: s.auto_gain,
            gain: s.mic_gain,
            last_in: 0.0,
            last_out: 0.0,
            peak: 0.3,
            applied: 1.0,
        };
        let mut system = Mixer::default();
        let mut next = 0;
        // 0.3 s more after stop, so a word still being said is not cut.
        let mut tail = if s.catch_last_words { 6 } else { 0 };
        let mut heard = Instant::now();
        while result.is_ok() {
            if stop.load(Ordering::Relaxed) && tail == 0 {
                break;
            }
            let header = &mut headers[next];
            if std::ptr::addr_of!(header.dwFlags).read_unaligned() & WHDR_DONE == 0 {
                WaitForSingleObject(ready, 100);
                if heard.elapsed() > Duration::from_secs(3) {
                    result = Err("the microphone stopped sending sound".into());
                }
                continue;
            }
            heard = Instant::now();
            let samples = header.dwBytesRecorded as usize / 2;
            let mut chunk: Vec<f32> = buffers_at(header, samples);
            if !chunk.is_empty() {
                cleaner.clean(&mut chunk);
                system.mix(&mut chunk); // after cleaning: the gain is for the voice only
                on_chunk(chunk);
            }
            if stop.load(Ordering::Relaxed) {
                tail -= 1;
            }
            waveInAddBuffer(input, header, size);
            next = (next + 1) % headers.len();
        }
        waveInReset(input);
        for header in &mut headers {
            waveInUnprepareHeader(input, header, size);
        }
        waveInClose(input);
        let _ = CloseHandle(ready);
        drop(buffers);
        result
    }
}

/// Safety: `header` points at a buffer of at least `samples` samples that the device has finished with.
unsafe fn buffers_at(header: &WAVEHDR, samples: usize) -> Vec<f32> {
    let data = header.lpData.0 as *const i16;
    std::slice::from_raw_parts(data, samples.min(CHUNK)).iter().map(|&x| x as f32 / 32768.0).collect()
}

/// The loaded model and what it was loaded from.
struct Loaded {
    models: Models,
    key: (PathBuf, usize),
}

fn load<'m>(loaded: &'m mut Option<Loaded>, c: &Config) -> Result<&'m Models, String> {
    let threads = match c.settings.threads {
        0 => (std::thread::available_parallelism().map_or(2, |n| n.get()) / 2).clamp(1, 4),
        n => n as usize,
    };
    let key = (c.asr.clone(), threads);
    if loaded.as_ref().is_none_or(|l| l.key != key) {
        *loaded = None; // free the old one first
        let mut models = Models::load_file(&c.asr, &c.vad)?;
        models.set_para_file(Some(&c.para))?;
        models.set_threads(threads);
        *loaded = Some(Loaded { models, key });
    }
    Ok(&loaded.as_ref().expect("just loaded").models)
}

fn run(loaded: &mut Option<Loaded>, c: Config, stop: Arc<AtomicBool>, id: u32, emit: &impl Fn(Event)) -> Result<Transcript, String> {
    let s = &c.settings;
    let (send, audio) = channel::<Vec<f32>>();
    // The microphone opens first: words spoken while the model loads wait in the queue.
    let mic = {
        let (s, stop) = (s.clone(), stop.clone());
        std::thread::spawn(move || {
            record(&s, &stop, |chunk| {
                let _ = send.send(chunk);
            })
        })
    };
    let mut transcript = Transcript::default();
    let recognized = (|| {
        let models = load(loaded, &c)?;
        let start = Instant::now();
        let options = Options {
            clock: Some(Box::new(move || start.elapsed().as_secs_f64())),
            beam: match s.accuracy.as_str() {
                "fast" => 1,
                "balanced" => 4,
                _ => 8,
            },
            low_cpu: s.accuracy == "fast",
            ..Options::default()
        };
        let mut session = Session::new(models, &s.lang, options)?;
        let phrases: Vec<&str> = s.hotwords.split(['\n', ',', '،']).map(str::trim).filter(|p| !p.is_empty()).collect();
        session.set_context_phrases(&phrases, s.hotword_score);
        let mut quiet = 0; // samples since the words last changed
        for chunk in audio.iter() {
            let sum: f32 = chunk.iter().map(|x| x * x).sum();
            emit(Event::Level(id, ((sum / chunk.len() as f32).sqrt() * 8.0).min(1.0)));
            let before = transcript.clone();
            transcript.apply(session.push(&chunk));
            if before == transcript {
                quiet += chunk.len();
                if s.stop_after > 0 && !transcript.full().is_empty() && quiet > (s.stop_after * SAMPLE_RATE) as usize {
                    stop.store(true, Ordering::Relaxed);
                }
            } else {
                quiet = 0;
                emit(Event::Text(id, transcript.clone()));
            }
        }
        transcript.apply(session.finish());
        Ok::<_, String>(())
    })();
    stop.store(true, Ordering::Relaxed); // a failure here must also close the microphone
    let recorded = mic.join().unwrap_or_else(|_| Err("the microphone failed".into()));
    recognized.and(recorded).map(|()| transcript)
}

/// Starts the recognition thread; `emit` is called from it.
pub fn start(emit: impl Fn(Event) + Send + 'static) -> Sender<Command> {
    let (send, commands) = channel::<Command>();
    std::thread::spawn(move || {
        let mut loaded = None;
        loop {
            // A model not used for five minutes gives its memory back.
            let command = match commands.recv_timeout(Duration::from_secs(300)) {
                Ok(c) => c,
                Err(RecvTimeoutError::Timeout) => {
                    loaded = None;
                    continue;
                }
                Err(RecvTimeoutError::Disconnected) => break,
            };
            match command {
                Command::Record { config, stop, run: id } => {
                    let result = run(&mut loaded, config, stop, id, &emit);
                    emit(Event::Done(id, result));
                }
                Command::Unload(done) => {
                    loaded = None;
                    let _ = done.send(());
                }
            }
        }
    });
    send
}
