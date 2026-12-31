//! Voice typing into any Windows app. With "Listen automatically" on, a text cursor is enough;
//! Ctrl+Alt+Space starts and stops it anywhere. Saying the send phrase presses Enter.

use crate::app::App;
use crate::keys;
use crate::text::{self, Transcript};
use crate::win;
use std::time::{Duration, Instant};
use windows::Win32::UI::Input::KeyboardAndMouse::{VK_CONTROL, VK_MENU};

#[derive(PartialEq)]
enum Write {
    Done,
    /// The user clicked or switched window.
    Changed,
    /// Windows refused the keys.
    Unsupported,
}

/// Writes a growing dictation into one window. Windows does not tell what a box holds, so only
/// what was typed here is ever rewritten.
struct Writer {
    window: isize,
    /// A space before words that follow earlier ones.
    lead: &'static str,
    typed: String,
}

impl Writer {
    fn changed(&self) -> bool {
        keys::clicking() || keys::foreground() != self.window
    }

    fn write(&mut self, said: &str, space_after: bool) -> Write {
        if self.changed() {
            return Write::Changed;
        }
        if self.typed.is_empty() && !said.is_empty() && keys::blocked(self.window) {
            return Write::Unsupported;
        }
        // A held Ctrl or Alt would turn the keys into shortcuts; the next update catches up.
        if keys::down(VK_CONTROL) || keys::down(VK_MENU) {
            return Write::Done;
        }
        let mut next = String::new();
        if !said.is_empty() {
            next = format!("{}{said}", self.lead);
            if space_after && !said.ends_with('\n') {
                next.push(' ');
            }
        }
        let same: usize = self.typed.chars().zip(next.chars()).take_while(|(a, b)| a == b).map(|c| c.0.len_utf8()).sum();
        if !keys::type_text(self.typed[same..].chars().count(), &next[same..]) {
            return Write::Unsupported;
        }
        self.typed = next;
        Write::Done
    }
}

/// The dictation going into another app.
struct Session {
    writer: Writer,
    /// Started by a text cursor, so it ends with it.
    by_cursor: bool,
    /// Why typing stopped before the recording did.
    failed: Option<Write>,
    /// When the send phrase was said long enough ago.
    send_at: Option<Instant>,
    /// The words the wait to send counts from.
    said: String,
    sent: bool,
    peak: f32,
}

#[derive(Default)]
pub struct Typing {
    session: Option<Session>,
    /// Stopped by hand; lasts until the cursor or the window goes.
    paused: bool,
    seen: isize,
    /// Where words were last typed, so the next ones get a space.
    last_window: isize,
    /// Enter is due in this window.
    enter: Option<(Instant, isize)>,
    /// The practice box inside VoxLy has the focus.
    pub practicing: bool,
    /// The app in front shows a text cursor that can be typed at.
    pub caret: bool,
}

impl Typing {
    /// True while the recording belongs to another app.
    pub fn active(&self) -> bool {
        self.session.is_some()
    }

    /// True while the app in front has to be looked at again soon.
    pub fn waiting(&self) -> bool {
        self.session.is_some() || self.enter.is_some()
    }

    pub fn heard(&mut self, level: f32) {
        if let Some(s) = &mut self.session {
            s.peak = s.peak.max(level);
        }
    }
}

impl App {
    /// The shortcut and the floating microphone.
    pub fn toggle_typing(&mut self) {
        if self.typing.active() {
            self.typing.paused = true;
            self.stop();
        } else {
            self.typing.paused = false;
            self.start_typing(false);
        }
    }

    fn start_typing(&mut self, by_cursor: bool) {
        if self.typing.active() || !self.settings.typing_on || self.recording.is_some() {
            return;
        }
        let refuse = |app: &mut App, why: &str| {
            app.typing.paused = true;
            app.typing_status = why.into();
        };
        if !self.ready() {
            return refuse(self, "Download a language first");
        }
        let Some(focus) = keys::focus().filter(|f| !f.password && (!f.own || self.typing.practicing)) else {
            return refuse(self, "Click in a text box first");
        };
        if !self.record_for(true) {
            return refuse(self, "The recording could not start");
        }
        let lead = if focus.window == self.typing.last_window && !self.settings.space_after { " " } else { "" };
        self.typing.session = Some(Session {
            writer: Writer { window: focus.window, lead, typed: String::new() },
            by_cursor,
            failed: None,
            send_at: None,
            said: String::new(),
            sent: false,
            peak: 0.0,
        });
        self.typing_status = "Listening".into();
    }

    /// Puts the words heard so far into the other app.
    pub fn type_words(&mut self, heard: &Transcript) {
        let s = &self.settings;
        let Some(session) = &mut self.typing.session else { return };
        if session.failed.is_some() || session.sent {
            return;
        }
        let said = text::polish(heard.full().trim(), s);
        let message = if s.voice_send { text::strip_send_phrase(&said, &s.send_phrase) } else { None };
        let changed = said != session.said;
        if changed {
            session.send_at = None; // more words came: the phrase was part of the sentence
            session.said.clone_from(&said);
        }
        match session.writer.write(message.as_deref().unwrap_or(&said), s.space_after) {
            Write::Done => {
                if !said.is_empty() {
                    self.typing.last_window = session.writer.window;
                }
                if changed && message.is_some() {
                    session.send_at = Some(Instant::now() + Duration::from_secs_f32(s.send_delay));
                }
            }
            why => {
                session.failed = Some(why);
                self.stop();
            }
        }
    }

    fn enter_soon(&mut self, window: isize) {
        // Some apps only swap in their send button once there is text.
        self.typing.enter = Some((Instant::now() + Duration::from_millis(300), window));
        self.typing.last_window = 0;
    }

    /// The recording for another app has ended.
    pub fn typing_done(&mut self, heard: &Transcript, error: Option<String>) {
        self.type_words(heard);
        let Some(session) = self.typing.session.take() else { return };
        if let Some(e) = error {
            self.typing.paused = true;
            self.typing_status = format!("Transcription stopped: {e}");
            return;
        }
        if session.sent {
            return;
        }
        match session.failed {
            // Stopped while still waiting: the phrase was said, so it is sent now.
            None if session.send_at.is_some() => self.enter_soon(session.writer.window),
            None => {
                self.typing_status = if !heard.full().trim().is_empty() {
                    "Typed"
                } else if session.peak < 0.01 {
                    "The microphone gave only silence"
                } else {
                    "Heard sound but no words; check the language"
                }
                .into();
            }
            Some(Write::Unsupported) => {
                self.typing.paused = true;
                win::copy(self.hwnd, &text::polish(heard.full().trim(), &self.settings));
                self.typing_status = "That window doesn't allow typing. Copied, so you can paste it.".into();
            }
            Some(_) => self.typing_status = "You clicked or switched window".into(),
        }
    }

    /// Called a few times a second while typing in other apps is on.
    pub fn watch(&mut self) {
        let now = Instant::now();
        if let Some((at, window)) = self.typing.enter {
            if now >= at {
                self.typing.enter = None;
                let done = keys::foreground() == window && !keys::clicking() && keys::enter();
                self.typing_status = if done { "Sent" } else { "Couldn't send" }.into();
            }
        }
        let mut send_to = None;
        if let Some(s) = &mut self.typing.session {
            if !s.sent && s.send_at.is_some_and(|at| now >= at) {
                s.send_at = None;
                if !s.writer.changed() {
                    s.sent = true;
                    send_to = Some(s.writer.window);
                }
            }
        }
        if let Some(window) = send_to {
            self.enter_soon(window);
            self.stop();
        }

        let Some(focus) = keys::focus() else { return };
        if focus.window != self.typing.seen || !focus.caret {
            self.typing.paused = false;
        }
        self.typing.seen = focus.window;
        if !self.settings.typing_on {
            if self.typing.active() {
                self.stop();
            }
            return;
        }
        let editable = focus.caret && !focus.password && (!focus.own || self.typing.practicing);
        self.typing.caret = editable;
        if let Some(s) = &self.typing.session {
            if focus.window != s.writer.window || (s.by_cursor && !editable) {
                self.stop();
            }
        } else if self.settings.auto_listen && editable && !self.typing.paused && self.ready() {
            self.start_typing(true);
        }
    }
}
