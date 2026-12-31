//! What the app knows and does; drawing is in `ui`.

use crate::loopback;
use crate::catalog::{Model, MODELS, PARAGRAPHS, VAD};
use crate::edits::Field;
use crate::engine::{self, Command, Config};
use crate::gfx::{Rect, Theme};
use crate::settings::{self, Entry, Settings};
use crate::text::{self, Transcript};
use crate::typing::Typing;
use crate::{store, win};
use std::collections::HashMap;
use std::path::PathBuf;
use std::rc::Rc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::{Receiver, Sender};
use std::sync::Arc;
use std::time::Instant;
use windows::Win32::Foundation::{HWND, LPARAM, WPARAM};
use windows::Win32::UI::WindowsAndMessaging::{PostMessageW, WM_APP};

#[derive(Clone, Copy, PartialEq, Eq, Hash)]
pub enum Screen {
    Home,
    Models,
    History,
    Settings,
    Apps,
}

/// Messages from worker threads.
pub enum Msg {
    Engine(engine::Event),
    Progress(&'static str, f32),
    Downloaded(&'static str, Result<(), String>),
}

/// Sends messages to the window from any thread.
#[derive(Clone)]
pub struct Post {
    pub send: Sender<Msg>,
    pub hwnd: isize,
}

impl Post {
    pub fn post(&self, msg: Msg) {
        if self.send.send(msg).is_ok() {
            // Safety: posting to a window that is gone only fails.
            unsafe {
                let _ = PostMessageW(HWND(self.hwnd as *mut _), WM_APP, WPARAM(0), LPARAM(0));
            }
        }
    }
}

/// What a click does.
pub type Action = Rc<dyn Fn(&mut App)>;

#[derive(Clone)]
pub struct Slide {
    pub track: Rect,
    pub min: f32,
    pub max: f32,
    pub step: f32,
    pub set: fn(&mut Settings, f32),
}

pub struct Recording {
    pub id: u32,
    pub stop: Arc<AtomicBool>,
    pub started: Instant,
    pub live: Transcript,
}

pub struct App {
    pub hwnd: HWND,
    pub dir: PathBuf,
    pub settings: Settings,
    pub history: Vec<Entry>,
    pub theme: Theme,
    pub screen: Screen,
    /// The message box.
    pub text: String,
    pub undo: Option<String>,
    pub recording: Option<Recording>,
    pub level: f32,
    /// Recent levels, newest last, for the voice wave.
    pub wave: [f32; 13],
    pub toast: Option<(String, Instant)>,
    pub downloads: HashMap<&'static str, (f32, Arc<AtomicBool>)>,
    pub hits: Vec<(Rect, Action)>,
    pub slides: Vec<Slide>,
    pub dragging: Option<Slide>,
    pub scroll: HashMap<Screen, f32>,
    pub content_height: f32,
    pub view_height: f32,
    pub search: String,
    pub practice: String,
    /// What typing into other apps did last.
    pub typing_status: String,
    pub typing: Typing,
    pub open: Vec<&'static str>,
    /// The destructive button waiting for its second tap.
    pub armed: Option<&'static str>,
    /// Fields whose text changed from outside their box.
    pub stale: Vec<Field>,
    /// Run after the app is released, for dialogs that run their own message loop.
    pub deferred: Vec<Box<dyn FnOnce()>>,
    post: Post,
    pub inbox: Receiver<Msg>,
    engine: Sender<Command>,
    runs: u32,
}

pub fn model_of(id: &str) -> &'static Model {
    MODELS.iter().find(|m| m.id == id).unwrap_or(&MODELS[0])
}

impl App {
    pub fn new(hwnd: HWND, post: Post, inbox: Receiver<Msg>) -> App {
        let dir = settings::app_dir();
        let settings = Settings::load(&dir.join("settings.json"));
        let theme = Theme::new(&settings.theme, &settings.accent, win::system_dark());
        loopback::ON.store(settings.system_sound, Ordering::Relaxed);
        win::autostart(settings.autostart);
        let events = post.clone();
        App {
            hwnd,
            history: settings::load_history(&dir.join("history.json")),
            dir,
            theme,
            settings,
            screen: Screen::Home,
            text: String::new(),
            undo: None,
            recording: None,
            level: 0.0,
            wave: [0.0; 13],
            toast: None,
            downloads: HashMap::new(),
            hits: Vec::new(),
            slides: Vec::new(),
            dragging: None,
            scroll: HashMap::new(),
            content_height: 0.0,
            view_height: 0.0,
            search: String::new(),
            practice: String::new(),
            typing_status: String::new(),
            typing: Typing::default(),
            open: vec!["Send by voice"],
            armed: None,
            stale: vec![Field::Message, Field::SendPhrase, Field::Hotwords, Field::Replacements, Field::Practice],
            deferred: Vec::new(),
            post,
            inbox,
            engine: engine::start(move |e| events.post(Msg::Engine(e))),
            runs: 0,
        }
    }

    pub fn models_dir(&self) -> PathBuf {
        self.dir.join("models")
    }

    pub fn model(&self) -> &'static Model {
        model_of(&self.settings.model_id)
    }

    pub fn ready(&self) -> bool {
        store::installed(&self.models_dir(), self.model())
    }

    pub fn say(&mut self, message: impl Into<String>) {
        self.toast = Some((message.into(), Instant::now()));
    }

    pub fn update(&mut self, change: impl FnOnce(&mut Settings)) {
        let started = self.settings.autostart;
        change(&mut self.settings);
        if self.settings.autostart != started {
            win::autostart(self.settings.autostart);
        }
        self.settings.save(&self.dir.join("settings.json"));
        loopback::ON.store(self.settings.system_sound, Ordering::Relaxed);
        self.theme = Theme::new(&self.settings.theme, &self.settings.accent, win::system_dark());
        win::dark_title(self.hwnd, self.theme.dark);
    }

    pub fn go(&mut self, screen: Screen) {
        self.screen = screen;
        self.armed = None;
        self.search.clear();
        self.stale.push(Field::Search);
    }

    pub fn set_text(&mut self, text: String) {
        self.undo = Some(std::mem::replace(&mut self.text, text));
        self.stale.push(Field::Message);
    }

    pub fn undo(&mut self) {
        if let Some(before) = self.undo.take() {
            self.text = before;
            self.stale.push(Field::Message);
        }
    }

    fn config(&self) -> Config {
        let dir = self.models_dir();
        Config {
            asr: store::file(&dir, &self.model().asset),
            vad: store::file(&dir, &VAD),
            para: store::file(&dir, &PARAGRAPHS),
            settings: self.settings.clone(),
        }
    }

    /// Starts the microphone; false when a recording is already running or no model is installed.
    pub fn record(&mut self) -> bool {
        self.record_for(false)
    }

    /// `typing` marks a recording whose words go to another app.
    pub fn record_for(&mut self, typing: bool) -> bool {
        if self.recording.is_some() || !self.ready() {
            return false;
        }
        self.runs += 1;
        let stop = Arc::new(AtomicBool::new(false));
        let mut config = self.config();
        if typing && self.settings.auto_listen {
            config.settings.stop_after = 0; // listening by itself would only start again
        }
        let command = Command::Record { config, stop: stop.clone(), run: self.runs };
        if self.engine.send(command).is_err() {
            return false;
        }
        self.recording = Some(Recording { id: self.runs, stop, started: Instant::now(), live: Transcript::default() });
        if self.settings.keep_screen_on {
            win::keep_awake(true);
        }
        true
    }

    pub fn stop(&self) {
        if let Some(r) = &self.recording {
            r.stop.store(true, Ordering::Relaxed);
        }
    }

    pub fn toggle(&mut self) {
        if self.recording.is_some() {
            self.stop();
        } else if !self.record() {
            self.go(Screen::Models);
        }
    }

    fn finished(&mut self, result: Result<Transcript, String>) {
        let live = self.recording.take().map(|r| r.live).unwrap_or_default();
        win::keep_awake(false);
        self.level = 0.0;
        self.wave = [0.0; 13];
        if self.typing.active() {
            let (heard, error) = match result {
                Ok(t) => (t, None),
                Err(e) => (live, Some(e)),
            };
            return self.typing_done(&heard, error);
        }
        let last = match result {
            Ok(t) => t,
            Err(e) => {
                self.say(format!("Transcription stopped: {e}"));
                live
            }
        };
        let said = text::polish(&last.full(), &self.settings);
        if said.trim().is_empty() {
            return;
        }
        let whole = text::joined(&self.text, &said, self.settings.new_line);
        self.set_text(whole);
        if self.settings.auto_copy {
            win::copy(self.hwnd, &self.text);
        }
        if self.settings.save_history {
            self.history.insert(0, Entry { time: settings::now_ms(), text: said, pinned: false });
            self.save_history();
        }
    }

    pub fn save_history(&self) {
        settings::save_history(&self.dir.join("history.json"), &self.history);
    }

    pub fn download(&mut self, model: &'static Model) {
        if self.downloads.contains_key(model.id) {
            return;
        }
        let cancel = Arc::new(AtomicBool::new(false));
        self.downloads.insert(model.id, (0.0, cancel.clone()));
        let (dir, post) = (self.models_dir(), self.post.clone());
        std::thread::spawn(move || {
            let result = store::download(&dir, model, &cancel, |p| post.post(Msg::Progress(model.id, p)));
            post.post(Msg::Downloaded(model.id, result));
        });
    }

    pub fn delete_model(&mut self, model: &'static Model) {
        self.stop();
        let (done, freed) = std::sync::mpsc::channel();
        if self.engine.send(Command::Unload(done)).is_ok() {
            let _ = freed.recv_timeout(std::time::Duration::from_secs(10));
        }
        store::delete(&self.models_dir(), model);
    }

    pub fn receive(&mut self, msg: Msg) {
        use engine::Event;
        match msg {
            Msg::Engine(Event::Level(id, level)) => {
                if self.recording.as_ref().is_some_and(|r| r.id == id) {
                    self.level = level;
                    self.wave.rotate_left(1);
                    self.wave[12] = level;
                    self.typing.heard(level);
                }
            }
            Msg::Engine(Event::Text(id, transcript)) => {
                if let Some(r) = self.recording.as_mut().filter(|r| r.id == id) {
                    r.live = transcript.clone();
                    self.type_words(&transcript);
                }
            }
            Msg::Engine(Event::Done(id, result)) => {
                if self.recording.as_ref().is_some_and(|r| r.id == id) {
                    self.finished(result);
                }
            }
            Msg::Progress(id, p) => {
                if let Some(d) = self.downloads.get_mut(id) {
                    d.0 = p;
                }
            }
            Msg::Downloaded(id, result) => {
                let cancelled = self.downloads.remove(id).is_some_and(|d| d.1.load(Ordering::Relaxed));
                match result {
                    Ok(()) => self.say("Downloaded"),
                    Err(e) if !cancelled => self.say(format!("Download stopped: {e}")),
                    Err(_) => {}
                }
            }
        }
    }

    /// True while something moves and the window has to be redrawn by the clock.
    pub fn animating(&self) -> bool {
        self.recording.is_some() || self.toast.is_some()
    }
}
