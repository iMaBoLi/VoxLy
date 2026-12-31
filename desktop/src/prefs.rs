//! The settings screen: the Android app's folding cards, without the phone-only options.

use crate::app::{Action, App, Slide};
use crate::edits::Field;
use crate::engine;
use crate::gfx::{style, Color, Rect, ACCENTS, RED, WHITE};
use crate::settings::Settings;
use crate::ui::{icon, Frame};
use std::rc::Rc;

pub enum Row {
    Toggle(&'static str, &'static str, bool, fn(&mut Settings)),
    Choices(&'static str, &'static str, Vec<(String, bool, Action)>),
    Range(&'static str, String, f32, Slide),
    Edit(&'static str, &'static str, Field, String, bool),
    Note(&'static str),
    Preview,
    Button(&'static str, &'static str, fn(&mut App)),
}

/// One chip of a choice: selected when `value` is what is stored.
fn pick<T: PartialEq + Clone + 'static>(label: &str, stored: &T, value: T, set: fn(&mut Settings, T)) -> (String, bool, Action) {
    let selected = *stored == value;
    let act: Action = Rc::new(move |app: &mut App| {
        let value = value.clone();
        app.update(|s| set(s, value));
    });
    (label.into(), selected, act)
}

fn range(title: &'static str, shown: String, value: f32, min: f32, max: f32, step: f32, set: fn(&mut Settings, f32)) -> Row {
    Row::Range(title, shown, value, Slide { track: Rect::default(), min, max, step, set })
}

fn sections(app: &App) -> Vec<(&'static str, &'static [f32], Color, Vec<Row>)> {
    use Row::*;
    let s = &app.settings;
    let text = |v: &str| v.to_string();
    let violet = Color(0x7C6CFF, 1.0);
    let cyan = Color(0x35D0E5, 1.0);

    let cores = [(0, "Auto"), (1, "1"), (2, "2"), (3, "3"), (4, "4")];
    let mics = std::iter::once((String::new(), "Windows default".to_string()))
        .chain(engine::microphones().into_iter().map(|m| (m.clone(), m)))
        .map(|(value, name)| pick(&name, &s.mic, value, |s, v| s.mic = v))
        .collect();

    vec![
        ("Send by voice", icon::SEND, RED, vec![
            Toggle("Send when I say the phrase", "In other apps Enter is pressed for you.", s.voice_send, |s| s.voice_send = !s.voice_send),
            Edit("Send phrase", "Say it at the end, then pause. Pick words you rarely use.", Field::SendPhrase, s.send_phrase.clone(), false),
            range("Wait before sending", format!("{:.1} s", s.send_delay), s.send_delay, 0.5, 3.0, 0.1, |s, v| s.send_delay = v),
        ]),
        ("Recognition", icon::GRAPHIC_EQ, violet, vec![
            Choices("Accuracy", "Best listens most carefully. Fast is for slow computers.", [("fast", "Fast"), ("balanced", "Balanced"), ("best", "Best")]
                .map(|(v, n)| pick(n, &s.accuracy, text(v), |s, v| s.accuracy = v)).into()),
            Choices("Processor cores", "Auto suits most computers.", cores.map(|(v, n)| pick(n, &s.threads, v, |s, v| s.threads = v)).into()),
            Edit("Names and special words", "Spelled your way. One per line.", Field::Hotwords, s.hotwords.clone(), true),
            range("How strongly to prefer them", format!("{:.1}", s.hotword_score), s.hotword_score, 0.5, 3.0, 0.1, |s, v| s.hotword_score = v),
        ]),
        ("Microphone", icon::MIC, RED, vec![
            Choices("Microphone", "", mics),
            Toggle("Boost a quiet voice", "Raises the volume when you speak softly or from far away.", s.auto_gain, |s| s.auto_gain = !s.auto_gain),
            range("Extra volume", format!("{:.1}×", s.mic_gain), s.mic_gain, 0.5, 3.0, 0.1, |s, v| s.mic_gain = v),
            Toggle("Remove low rumble", "Cuts hum, wind and handling noise.", s.high_pass, |s| s.high_pass = !s.high_pass),
            Toggle("Catch the last word", "Keeps listening for a moment after you click stop.", s.catch_last_words, |s| s.catch_last_words = !s.catch_last_words),
            Choices("Stop by itself after silence", "Not used in other apps while they listen automatically.", [(0, "Never"), (3, "3 s"), (6, "6 s"), (15, "15 s")]
                .map(|(v, n)| pick(n, &s.stop_after, v, |s, v| s.stop_after = v)).into()),
        ]),
        ("Text", icon::TEXT_FIELDS, cyan, vec![
            Toggle("Voice commands", "Say \"new line\", \"new paragraph\" or \"question mark\" (Persian too).", s.voice_commands, |s| s.voice_commands = !s.voice_commands),
            Toggle("Punctuation", "Full stops, commas and question marks.", s.punctuation, |s| s.punctuation = !s.punctuation),
            Toggle("Persian letters", "Writes ی and ک, not the Arabic forms.", s.persian_letters, |s| s.persian_letters = !s.persian_letters),
            Choices("Digits", "", [("keep", "As heard"), ("persian", "۱۲۳"), ("latin", "123")]
                .map(|(v, n)| pick(n, &s.digits, text(v), |s, v| s.digits = v)).into()),
            Edit("Replacements", "One per line: heard = written", Field::Replacements, s.replacements.clone(), true),
            Toggle("Each recording on a new line", "", s.new_line, |s| s.new_line = !s.new_line),
        ]),
        ("Recording", icon::FIBER_MANUAL_RECORD, RED, vec![
            Toggle("Write the PC's sound too", "Videos and music playing on this PC, written along with your voice.", s.system_sound, |s| s.system_sound = !s.system_sound),
            Toggle("Keep screen on", "", s.keep_screen_on, |s| s.keep_screen_on = !s.keep_screen_on),
            Toggle("Copy automatically", "Copies the text when a recording ends.", s.auto_copy, |s| s.auto_copy = !s.auto_copy),
            Toggle("Save recent texts", "", s.save_history, |s| s.save_history = !s.save_history),
        ]),
        ("Other apps", icon::APPS, violet, vec![
            Toggle("Start with Windows", "Waits next to the clock after you sign in.", s.autostart, |s| s.autostart = !s.autostart),
            Toggle("Voice typing in other apps", "", s.typing_on, |s| s.typing_on = !s.typing_on),
            Toggle("Listen automatically", "Starts when you are in a text box.", s.auto_listen, |s| s.auto_listen = !s.auto_listen),
            Toggle("Always show the microphone", "", s.always_bubble, |s| s.always_bubble = !s.always_bubble),
            Toggle("Space after the words", "", s.space_after, |s| s.space_after = !s.space_after),
            Toggle("Rest the microphone on the edge", "After dragging, it glides to the nearer side.", s.snap_to_edge, |s| s.snap_to_edge = !s.snap_to_edge),
            range("Floating microphone size", format!("{}%", (s.bubble_scale * 100.0).round()), s.bubble_scale, 0.7, 1.4, 0.05, |s, v| s.bubble_scale = v),
            range("Floating microphone opacity", format!("{}%", (s.bubble_alpha * 100.0).round()), s.bubble_alpha, 0.4, 1.0, 0.05, |s, v| s.bubble_alpha = v),
        ]),
        ("Look", icon::PALETTE, cyan, vec![
            Choices("Theme", "", [("system", "System"), ("light", "Light"), ("dark", "Dark"), ("black", "Black")]
                .map(|(v, n)| pick(n, &s.theme, text(v), |s, v| s.theme = v)).into()),
            Choices("Colour", "", ACCENTS.iter().map(|a| pick(a.1, &s.accent, text(a.0), |s, v| s.accent = v)).collect()),
            Toggle("Moving background", "", s.motion, |s| s.motion = !s.motion),
            Preview,
            range("Text size", format!("{}", s.font_size.round()), s.font_size, 16.0, 36.0, 1.0, |s, v| s.font_size = v),
            range("Line spacing", format!("{:.1}", s.line_spacing), s.line_spacing, 1.3, 2.4, 0.1, |s, v| s.line_spacing = v),
        ]),
        ("Data", icon::STORAGE, violet, vec![
            Note("Two clicks, so nothing is lost by accident."),
            Button("history", "Delete recent texts", |app| {
                app.history.clear();
                app.save_history();
                app.say("Recent texts deleted");
            }),
            Button("reset", "Reset all settings", |app| {
                app.update(|s| {
                    *s = Settings { model_id: s.model_id.clone(), lang: s.lang.clone(), ..Settings::default() };
                });
                app.stale.extend([Field::SendPhrase, Field::Hotwords, Field::Replacements]);
                app.say("Settings reset");
            }),
        ]),
    ]
}

/// Chip rectangles from `(x, y)`, wrapping inside `w`, and the height they take.
fn chips(f: &Frame, labels: &[(String, bool, Action)], x: f32, y: f32, w: f32) -> (Vec<Rect>, f32) {
    let (mut cx, mut cy) = (x, y);
    let rects = labels
        .iter()
        .map(|c| {
            let width = (f.p.gfx.measure(&c.0, style(13.0, WHITE).bold(), 10_000.0).0 + 32.0).min(w);
            if cx + width > x + w && cx > x {
                (cx, cy) = (x, cy + 42.0);
            }
            let r = Rect::new(cx, cy, width, 34.0);
            cx += width + 8.0;
            r
        })
        .collect();
    (rects, cy + 34.0 - y)
}

fn note_height(f: &Frame, note: &str, w: f32) -> f32 {
    if note.is_empty() {
        0.0
    } else {
        f.p.gfx.measure(note, style(12.0, f.t.muted).wrap(), w).1 + 2.0
    }
}

pub fn row(app: &App, f: &mut Frame, row: Row, x: f32, y: f32, w: f32) -> f32 {
    let t = f.t;
    let title = style(14.0, t.text);
    let muted = style(12.0, t.muted).wrap();
    match row {
        Row::Toggle(name, note, on, flip) => {
            let words = w - 70.0;
            let name_tall = f.p.gfx.measure(name, title.wrap(), words).1;
            let note_tall = note_height(f, note, words);
            let tall = (name_tall + note_tall).max(30.0);
            f.text(name, Rect::new(x, y, words, name_tall), title.wrap());
            f.text(note, Rect::new(x, y + name_tall + 2.0, words, note_tall), muted);
            let knob = Rect::new(x + w - 54.0, y, 54.0, 30.0);
            if on {
                f.p.gradient(knob, 15.0, t.start, t.second);
                f.p.circle(knob.right() - 15.0, y + 15.0, 11.0, WHITE);
            } else {
                f.p.fill(knob, 15.0, t.high);
                f.p.stroke(knob, 15.0, 1.5, t.outline);
                f.p.circle(knob.x + 15.0, y + 15.0, 11.0, t.outline);
            }
            f.on(Rect::new(x, y, w, tall), move |app| app.update(flip));
            y + tall
        }
        Row::Choices(name, note, options) => {
            f.text(name, Rect::new(x, y, w, 22.0), title);
            let (rects, tall) = chips(f, &options, x, y + 28.0, w);
            for (r, (label, selected, act)) in rects.into_iter().zip(options) {
                if selected {
                    f.p.gradient(r, 17.0, t.start, t.end);
                } else {
                    f.p.fill(r, 17.0, t.high);
                }
                f.text(&label, r, style(13.0, if selected { WHITE } else { t.text }).bold().center());
                f.on(r, move |app| act(app));
            }
            let end = y + 28.0 + tall;
            let note_tall = note_height(f, note, w);
            f.text(note, Rect::new(x, end + 6.0, w, note_tall), muted);
            if note.is_empty() { end } else { end + 6.0 + note_tall }
        }
        Row::Range(name, shown, value, mut slide) => {
            f.text(name, Rect::new(x, y, w - 70.0, 22.0), title);
            let badge = Rect::new(x + w - 60.0, y, 60.0, 22.0);
            f.p.gradient(badge, 11.0, t.start, t.end);
            f.text(&shown, badge, style(12.0, WHITE).bold().center());
            let track = Rect::new(x + 10.0, y + 36.0, w - 20.0, 8.0);
            let part = ((value - slide.min) / (slide.max - slide.min)).clamp(0.0, 1.0);
            f.p.fill(track, 4.0, t.high);
            f.p.gradient(Rect::new(track.x, track.y, track.w * part, track.h), 4.0, t.start, t.second);
            let cx = track.x + track.w * part;
            f.p.circle(cx, track.y + 4.0, 11.0, t.start);
            f.p.circle(cx, track.y + 4.0, 6.0, WHITE);
            // Only a slider that is on screen can be dragged.
            if track.y >= f.view.y && track.bottom() <= f.view.bottom() {
                slide.track = track;
                f.slides.push(slide);
            }
            y + 54.0
        }
        Row::Edit(name, note, field, value, multiline) => {
            f.text(name, Rect::new(x, y, w, 22.0), title);
            let r = Rect::new(x, y + 26.0, w, if multiline { 84.0 } else { 42.0 });
            f.edit(field, r, multiline, 14.0, &value);
            let note_tall = note_height(f, note, w);
            f.text(note, Rect::new(x, r.bottom() + 4.0, w, note_tall), muted);
            r.bottom() + 4.0 + note_tall
        }
        Row::Note(note) => {
            let tall = note_height(f, note, w);
            f.text(note, Rect::new(x, y, w, tall), muted);
            y + tall
        }
        Row::Preview => {
            let mut s = style(app.settings.font_size * 0.85, t.text).wrap();
            s.line = app.settings.line_spacing;
            let sample = "This is how your text looks";
            let tall = f.p.gfx.measure(sample, s, w).1;
            f.text(sample, Rect::new(x, y, w, tall), s);
            y + tall
        }
        Row::Button(key, label, run) => {
            let armed = app.armed == Some(key);
            let r = Rect::new(x, y, w, 40.0);
            f.button(if armed { "Click again to confirm" } else { label }, r, move |app| {
                if app.armed == Some(key) {
                    app.armed = None;
                    run(app);
                } else {
                    app.armed = Some(key);
                }
            });
            r.bottom()
        }
    }
}

/// The height `row` takes, so the card can be drawn behind it first.
pub fn height(f: &Frame, row: &Row, w: f32) -> f32 {
    match row {
        Row::Toggle(name, note, ..) => {
            (f.p.gfx.measure(name, style(14.0, WHITE).wrap(), w - 70.0).1 + note_height(f, note, w - 70.0)).max(30.0)
        }
        Row::Choices(_, note, options) => {
            let tall = 28.0 + chips(f, options, 0.0, 0.0, w).1;
            if note.is_empty() { tall } else { tall + 6.0 + note_height(f, note, w) }
        }
        Row::Range(..) => 54.0,
        Row::Edit(_, note, _, _, multiline) => 30.0 + if *multiline { 84.0 } else { 42.0 } + note_height(f, note, w),
        Row::Note(note) => note_height(f, note, w),
        Row::Preview => 0.0, // measured by the caller, which knows the font settings
        Row::Button(..) => 40.0,
    }
}

pub fn draw(app: &App, f: &mut Frame, x: f32, y: f32, w: f32) -> f32 {
    let t = f.t;
    let mut y = y;
    for (title, glyph, tint, rows) in sections(app) {
        let open = app.open.contains(&title);
        let inner = w - 32.0;
        let body: f32 = if open {
            rows.iter()
                .map(|r| match r {
                    Row::Preview => {
                        let mut s = style(app.settings.font_size * 0.85, t.text).wrap();
                        s.line = app.settings.line_spacing;
                        f.p.gfx.measure("This is how your text looks", s, inner).1 + 14.0
                    }
                    r => height(f, r, inner) + 14.0,
                })
                .sum()
        } else {
            0.0
        };
        let card = Rect::new(x, y, w, 74.0 + body);
        f.card(card, open);
        let badge = Rect::new(x + 16.0, y + 16.0, 42.0, 42.0);
        f.p.gradient(badge, 14.0, tint, t.end);
        f.p.icon(glyph, badge, 18.0, WHITE);
        f.text(title, Rect::new(x + 70.0, y + 16.0, w - 110.0, 42.0), style(16.0, t.text).bold());
        f.p.icon(if open { icon::UP } else { icon::DOWN }, Rect::new(card.right() - 44.0, y + 23.0, 28.0, 28.0), 12.0, t.muted);
        f.on(Rect::new(x, y, w, 74.0), move |app| {
            if app.open.contains(&title) {
                app.open.retain(|o| *o != title);
            } else {
                app.open.push(title);
            }
        });
        if open {
            let mut at = y + 74.0;
            for r in rows {
                at = row(app, f, r, x + 16.0, at, inner) + 14.0;
            }
        }
        y = card.bottom() + 12.0;
    }
    let about = "Audio never leaves your PC; internet is only used to download models. VoxLy is GPL-3.0, built on tinyasr.";
    let tall = note_height(f, about, w - 8.0);
    f.text(about, Rect::new(x + 4.0, y, w - 8.0, tall), style(12.0, t.muted).wrap());
    y + tall
}
