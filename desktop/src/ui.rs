//! Drawing of the header and the screens. Every frame also records what can be clicked.

use crate::app::{Action, App, Screen, Slide};
use crate::edits::{Field, Placed};
use crate::gfx::{INK, NEON, Painter, RED, Rect, Style, Theme, WHITE, rgb, rtl, style};
use crate::{apps, prefs, screens, text, win};
use std::rc::Rc;
use windows::Win32::Graphics::DirectWrite::*;

pub mod icon {
    pub use crate::icons::*;
    pub use crate::icons::{
        ARROW_BACK as BACK, CLOSE as CANCEL, CONTENT_COPY as COPY, DELETE_SWEEP as CLEAR, EXPAND_LESS as UP,
        EXPAND_MORE as DOWN, SAVE_ALT as SAVE, TRANSLATE as LANGUAGE,
    };
}

/// One frame being drawn.
pub struct Frame<'a> {
    pub p: Painter<'a>,
    pub t: Theme,
    /// The window, in DIPs.
    pub w: f32,
    pub h: f32,
    /// Clicks and boxes count only inside this.
    pub view: Rect,
    pub hits: Vec<(Rect, Action)>,
    pub slides: Vec<Slide>,
    pub boxes: Vec<Placed>,
    /// Draw another frame.
    pub again: bool,
}

impl Frame<'_> {
    pub fn on(&mut self, r: Rect, act: impl Fn(&mut App) + 'static) {
        let v = self.view;
        let x = r.x.max(v.x);
        let y = r.y.max(v.y);
        let seen = Rect::new(x, y, r.right().min(v.right()) - x, r.bottom().min(v.bottom()) - y);
        if seen.w > 0.0 && seen.h > 0.0 {
            self.hits.push((seen, Rc::new(act)));
        }
    }

    pub fn text(&self, text: &str, r: Rect, s: Style) {
        self.p.text(text, r, s);
    }

    pub fn card(&self, r: Rect, highlight: bool) {
        self.p.fill(r, 24.0, self.t.card.alpha(0.96));
        let edge = if highlight { self.t.main.alpha(0.8) } else { self.t.line };
        self.p.stroke(r, 24.0, 1.0, edge);
    }

    /// A button with the accent gradient.
    pub fn button(&mut self, label: &str, r: Rect, act: impl Fn(&mut App) + 'static) {
        self.p.gradient(r, r.h / 2.0, self.t.start, self.t.end);
        self.text(label, r, style(14.0, WHITE).bold().center());
        self.on(r, act);
    }

    /// A round button with an icon.
    pub fn round(&mut self, glyph: &'static [f32], x: f32, y: f32, radius: f32, tint: crate::gfx::Color, enabled: bool, act: impl Fn(&mut App) + 'static) {
        let r = Rect::new(x - radius, y - radius, radius * 2.0, radius * 2.0);
        self.p.circle(x, y, radius, self.t.high.alpha(if enabled { 1.0 } else { 0.5 }));
        self.p.icon(glyph, r, radius * 0.85, tint.alpha(if enabled { 1.0 } else { 0.35 }));
        if enabled {
            self.on(r, act);
        }
    }

    /// A real text box inside a frame; while it is scrolled half out of view only its text is drawn.
    pub fn edit(&mut self, field: Field, r: Rect, multiline: bool, size: f32, value: &str) {
        let back = self.t.card;
        self.p.fill(r, 16.0, back);
        self.p.stroke(r, 16.0, 1.0, self.t.outline);
        let inner = r.inset(12.0, if multiline { 10.0 } else { (r.h - size * 1.7) / 2.0 });
        if inner.y >= self.view.y && inner.bottom() <= self.view.bottom() {
            self.boxes.push(Placed { field, rect: inner, multiline, size, back, ink: self.t.text });
        } else {
            let mut s = style(size, self.t.text);
            s.wrap = multiline;
            self.text(value, inner, s);
        }
    }
}

/// The dark island: the typing switch or back on the left, the name, settings on the right.
fn header(app: &App, f: &mut Frame) {
    let r = Rect::new(12.0, 10.0, f.w - 24.0, 54.0);
    f.p.fill(r, 27.0, INK);
    let cy = r.y + r.h / 2.0;
    if app.screen == Screen::Home {
        let on = app.settings.typing_on;
        let knob = Rect::new(r.x + 12.0, cy - 13.0, 48.0, 26.0);
        if on {
            f.p.gradient(knob, 13.0, f.t.start, f.t.second);
        } else {
            f.p.fill(knob, 13.0, WHITE.alpha(0.18));
        }
        let at = if on { knob.right() - 13.0 } else { knob.x + 13.0 };
        f.p.circle(at, cy, 11.0, if on { WHITE } else { rgb(0x787E9C) });
        f.p.icon(icon::KEYBOARD, Rect::new(at - 8.0, cy - 8.0, 16.0, 16.0), 13.0, INK);
        f.on(knob.inset(-6.0, -8.0), |app| {
            let on = !app.settings.typing_on;
            app.update(|s| s.typing_on = on);
            app.say(if on { "Typing in other apps is on" } else { "Typing in other apps is off" });
        });
    } else {
        let back = Rect::new(r.x + 8.0, cy - 20.0, 40.0, 40.0);
        f.p.icon(icon::BACK, back, 17.0, WHITE);
        f.on(back, |app| app.go(Screen::Home));
    }
    let title = match app.screen {
        Screen::Home => "VoxLy",
        Screen::Models => "Languages",
        Screen::History => "Recent",
        Screen::Settings => "Settings",
        Screen::Apps => "Other apps",
    };
    let mid = f.w / 2.0;
    if app.screen == Screen::Home {
        logo(f, mid - 42.0, cy, 13.0);
        f.text(title, Rect::new(mid - 22.0, r.y, 90.0, r.h), style(20.0, WHITE).bold());
    } else {
        f.text(title, Rect::new(mid - 100.0, r.y, 200.0, r.h), style(18.0, WHITE).bold().center());
    }
    if app.screen != Screen::Settings {
        let gear = Rect::new(r.right() - 48.0, cy - 20.0, 40.0, 40.0);
        faders(f, gear.x + gear.w / 2.0, cy);
        f.on(gear, |app| app.go(Screen::Settings));
    }
}

/// The Android settings button: three little faders.
fn faders(f: &Frame, x: f32, y: f32) {
    for (i, at) in [0.7, 0.3, 0.55].into_iter().enumerate() {
        let line = y - 6.5 + 6.5 * i as f32;
        f.p.line((x - 9.0, line), (x + 9.0, line), 2.0, WHITE);
        let knob = x - 9.0 + 18.0 * at;
        f.p.circle(knob, line, 3.8, INK);
        f.p.circle(knob, line, 2.6, NEON[0]);
    }
}

/// The Android mark: five voice bars whose ends draw a V, inside a light ring.
pub fn logo(f: &Frame, x: f32, y: f32, radius: f32) {
    let side = radius * 2.0;
    let (left, top) = (x - radius, y - radius);
    f.p.circle(x, y, radius, rgb(0x0B0E26));
    f.p.neon_ring(x, y, radius - side * 0.03, side * 0.05);
    for (i, low) in [-0.02, 0.08, 0.2, 0.08, -0.02].into_iter().enumerate() {
        let part = i as f32 / 4.0;
        let color = if part < 0.5 { NEON[0].mix(NEON[1], part * 2.0) } else { NEON[1].mix(NEON[2], part * 2.0 - 1.0) };
        let wide = side * 0.08;
        let from = top + side * 0.36 - wide / 2.0;
        let bar = Rect::new(left + side * (0.26 + 0.12 * i as f32) - wide / 2.0, from, wide, top + side * (0.55 + low) + wide / 2.0 - from);
        f.p.fill(bar, wide / 2.0, color);
    }
}

pub fn draw(app: &mut App, f: &mut Frame) {
    f.p.clear(f.t.bg);
    // A soft glow of the accent behind the header, in place of the moving background.
    for i in 0..6 {
        let level = if app.settings.motion { app.level } else { 0.0 };
        f.p.circle(f.w * 0.2, 0.0, 70.0 + 28.0 * i as f32 + 60.0 * level, f.t.main.alpha(0.025));
        f.p.circle(f.w * 0.9, 60.0, 50.0 + 24.0 * i as f32 + 40.0 * level, f.t.second.alpha(0.02));
    }
    f.view = Rect::new(0.0, 0.0, f.w, f.h);
    header(app, f);

    let body = Rect::new(16.0, 76.0, f.w - 32.0, f.h - 76.0);
    match app.screen {
        Screen::Home => home(app, f, body),
        screen => scrolled(app, f, body, screen),
    }

    f.view = Rect::new(0.0, 0.0, f.w, f.h);
    if let Some((message, since)) = &app.toast {
        if since.elapsed().as_secs_f32() < 3.0 {
            let tall = f.p.gfx.measure(message, style(13.0, WHITE).wrap(), f.w - 72.0).1 + 24.0;
            let r = Rect::new(20.0, f.h - tall - 16.0, f.w - 40.0, tall);
            f.p.fill(r, 18.0, INK.alpha(0.96));
            f.text(message, r.inset(16.0, 12.0), style(13.0, WHITE).wrap().center());
        } else {
            app.toast = None;
        }
    }
}

/// A screen that scrolls under the header.
fn scrolled(app: &mut App, f: &mut Frame, body: Rect, screen: Screen) {
    let most = (app.content_height - app.view_height).max(0.0);
    let at = app.scroll.get(&screen).copied().unwrap_or(0.0).min(most);
    f.view = body;
    f.p.clip(body);
    let (x, y, w) = (body.x, body.y + 4.0 - at, body.w);
    let end = match screen {
        Screen::Models => screens::models(app, f, x, y, w),
        Screen::History => screens::history(app, f, x, y, w),
        Screen::Settings => prefs::draw(app, f, x, y, w),
        Screen::Apps => apps::draw(app, f, x, y, w),
        Screen::Home => y,
    };
    f.p.unclip();
    let height = end + at - body.y + 16.0;
    // The first frame of a screen does not know its height yet: draw once more.
    if height != app.content_height || body.h != app.view_height {
        (app.content_height, app.view_height) = (height, body.h);
        f.again = true;
    }
}

fn home(app: &App, f: &mut Frame, body: Rect) {
    let t = f.t;
    let busy = app.recording.is_some();
    let ready = app.ready();

    // Three tiles.
    let language = app.model().languages.iter().find(|l| l.0 == app.settings.lang).unwrap_or(&app.model().languages[0]).1;
    let recent = format!("{} saved", app.history.len());
    let tiles = [
        (icon::LANGUAGE, language, if ready { "Ready offline" } else { "Download" }, t.second, Screen::Models),
        (icon::HISTORY, "Recent", recent.as_str(), t.main, Screen::History),
        (icon::APPS, "Other apps", if app.settings.typing_on { "Typing on" } else { "Typing off" }, RED, Screen::Apps),
    ];
    let width = (body.w - 20.0) / 3.0;
    for (i, (glyph, title, note, tint, screen)) in tiles.into_iter().enumerate() {
        let r = Rect::new(body.x + i as f32 * (width + 10.0), body.y, width, 76.0);
        f.card(r, false);
        let fade = if busy { 0.4 } else { 1.0 };
        f.p.icon(glyph, Rect::new(r.x, r.y + 8.0, r.w, 24.0), 18.0, tint.alpha(fade));
        f.text(title, Rect::new(r.x + 4.0, r.y + 34.0, r.w - 8.0, 20.0), style(13.0, t.text.alpha(fade)).bold().center());
        f.text(note, Rect::new(r.x + 4.0, r.y + 53.0, r.w - 8.0, 16.0), style(11.0, t.muted.alpha(fade)).center());
        if !busy {
            f.on(r, move |app| app.go(screen));
        }
    }

    // The message card takes the space left over.
    let dock = 124.0;
    let card = Rect::new(body.x, body.y + 88.0, body.w, (body.h - 88.0 - dock - 100.0).max(120.0));
    f.card(card, busy);
    if ready {
        message(app, f, card);
    } else {
        first_run(app, f, card);
    }

    // 26 mirrored bars that follow the voice.
    let wave = Rect::new(body.x, card.bottom() + 8.0, body.w, 56.0);
    let step = wave.w / 26.0;
    for i in 0..26 {
        let from_middle = if i < 13 { 12 - i } else { i - 13 };
        let level = if busy { app.wave[12 - from_middle] } else { 0.0 };
        let tall = 4.0 + level * (wave.h - 4.0) * (1.0 - from_middle as f32 / 20.0);
        let color = t.main.mix(t.second, from_middle as f32 / 12.0).alpha(if busy { 1.0 } else { 0.35 });
        let bar = Rect::new(wave.x + i as f32 * step + step * 0.25, wave.y + (wave.h - tall) / 2.0, step * 0.5, tall);
        f.p.fill(bar, step * 0.25, color);
    }

    if ready {
        let status = match &app.recording {
            None => "Tap to speak".to_string(),
            Some(r) if r.stop.load(std::sync::atomic::Ordering::Relaxed) => "Finishing…".to_string(),
            Some(r) => {
                let s = r.started.elapsed().as_secs();
                format!("Listening {}:{:02}", s / 60, s % 60)
            }
        };
        f.text(&status, Rect::new(body.x, wave.bottom() + 4.0, body.w, 22.0), style(13.0, t.muted).center());
    }

    // The microphone with the four actions on an arc around it.
    let cx = f.w / 2.0;
    let cy = f.h - dock / 2.0 - 4.0;
    let (from, to) = if busy { (RED, t.end) } else { (t.start, t.end) };
    let halo = if busy { 46.0 + 14.0 * app.level } else { 46.0 };
    f.p.circle(cx, cy, halo, from.alpha(0.18));
    let mic = Rect::new(cx - 38.0, cy - 38.0, 76.0, 76.0);
    f.p.gradient(mic, 38.0, from, to);
    f.p.icon(if busy { icon::STOP } else { icon::MIC }, mic, 28.0, WHITE);
    f.on(mic, |app| app.toggle());

    let has = !app.text.is_empty() && !busy;
    let value = app.text.clone();
    f.round(icon::COPY, cx - 92.0, cy - 12.0, 24.0, t.primary, has, |app| {
        win::copy(app.hwnd, &app.text);
        app.say("Copied");
    });
    f.round(icon::SHARE, cx - 150.0, cy + 18.0, 22.0, t.second, has, move |_| win::share(&value));
    f.round(icon::SAVE, cx + 92.0, cy - 12.0, 24.0, t.primary, has, |app| {
        let (owner, value) = (app.hwnd, app.text.clone());
        app.deferred.push(Box::new(move || win::save_text(owner, &value)));
    });
    f.round(icon::CLEAR, cx + 150.0, cy + 18.0, 22.0, RED, has, |app| {
        app.set_text(String::new());
        app.say("Cleared. Undo brings it back.");
    });
}

fn message(app: &App, f: &mut Frame, card: Rect) {
    let t = f.t;
    let size = app.settings.font_size * 0.85;
    f.text("Message", Rect::new(card.x + 18.0, card.y + 10.0, 90.0, 32.0), style(15.0, t.primary).bold());
    let body = Rect::new(card.x + 12.0, card.y + 48.0, card.w - 24.0, card.h - 60.0);

    // Words for another app are not shown here.
    let whole = app.recording.as_ref().filter(|_| !app.typing.active()).map(|r| {
        let settled = text::polish(&r.live.committed(), &app.settings);
        let full = text::polish(&r.live.full(), &app.settings);
        let solid = text::joined(&app.text, &settled, app.settings.new_line);
        (solid, text::joined(&app.text, &full, app.settings.new_line))
    });
    let shown = whole.as_ref().map_or(app.text.as_str(), |w| w.1.as_str());
    let words = shown.split_whitespace().count();
    let count = format!("{words} words, {} characters", shown.chars().count());
    f.text(&count, Rect::new(card.x + 110.0, card.y + 10.0, card.w - 166.0, 32.0), style(12.0, t.muted));
    f.round(icon::UNDO, card.right() - 30.0, card.y + 26.0, 18.0, t.primary, app.undo.is_some() && whole.is_none(), |app| app.undo());

    match whole {
        // Idle: a real text box, so the words can be edited.
        None => {
            if body.h > 20.0 {
                f.boxes.push(Placed { field: Field::Message, rect: body.inset(6.0, 0.0), multiline: true, size, back: t.card, ink: t.text });
            }
        }
        // Listening: words that may still change stay faint, and the view follows the newest.
        Some((solid, full)) => {
            let mut s = style(size, t.text).wrap();
            s.line = app.settings.line_spacing;
            let inner = body.inset(6.0, 0.0);
            let tall = f.p.gfx.measure(&full, s, inner.w).1;
            let Ok(layout) = f.p.gfx.layout(&full, s, inner.w, tall.max(inner.h)) else { return };
            if rtl(&full) {
                // Safety: a live layout.
                unsafe {
                    let _ = layout.SetReadingDirection(DWRITE_READING_DIRECTION_RIGHT_TO_LEFT);
                }
            }
            let (a, b) = (solid.encode_utf16().count(), full.encode_utf16().count());
            if a < b {
                f.p.tint(&layout, a, b, t.text.alpha(0.5));
            }
            f.p.clip(body);
            f.p.draw(&layout, inner.x, inner.y - (tall - inner.h).max(0.0), t.text);
            f.p.unclip();
        }
    }
}

fn first_run(app: &App, f: &mut Frame, card: Rect) {
    let t = f.t;
    let model = app.model();
    let inner = card.inset(20.0, 0.0);
    let top = card.y + (card.h - 190.0).max(0.0) / 2.0;
    f.text("Your voice becomes text on this PC", Rect::new(inner.x, top, inner.w, 56.0), style(19.0, t.text).bold().center().wrap());
    let note = format!(
        "Download the {} model once ({} MB). After that, no internet is needed.",
        model.languages[0].1,
        model.asset.size / 1_000_000
    );
    f.text(&note, Rect::new(inner.x, top + 62.0, inner.w, 50.0), style(13.0, t.muted).center().wrap());
    let button = Rect::new(f.w / 2.0 - 90.0, top + 120.0, 180.0, 40.0);
    match app.downloads.get(model.id) {
        None => f.button("Download model", button, move |app| app.download(model)),
        Some(d) => progress(f, button, d.0),
    }
    let other = Rect::new(f.w / 2.0 - 80.0, top + 166.0, 160.0, 28.0);
    f.text("Other languages", other, style(13.0, t.primary).center());
    f.on(other, |app| app.go(Screen::Models));
}

pub fn progress(f: &Frame, r: Rect, done: f32) {
    f.p.fill(r, r.h / 2.0, f.t.high);
    let part = Rect::new(r.x, r.y, (r.w * done.clamp(0.0, 1.0)).max(r.h), r.h);
    f.p.gradient(part, r.h / 2.0, f.t.start, f.t.second);
    f.text(&format!("{}%", (done * 100.0) as u32), r, style(13.0, f.t.text).bold().center());
}
