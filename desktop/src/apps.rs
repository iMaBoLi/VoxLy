//! The "Other apps" screen: the Android app's page, without the phone's permission steps.

use crate::app::{App, Screen};
use crate::edits::Field;
use crate::gfx::{style, Rect};
use crate::prefs::{self, Row};
use crate::ui::{logo, Frame};

/// A card with a title and the given rows; returns its bottom.
fn section(app: &App, f: &mut Frame, title: &str, rows: Vec<Row>, x: f32, y: f32, w: f32) -> f32 {
    let inner = w - 32.0;
    let body: f32 = rows.iter().map(|r| prefs::height(f, r, inner) + 14.0).sum();
    let card = Rect::new(x, y, w, 50.0 + body);
    f.card(card, false);
    f.text(title, Rect::new(x + 16.0, y + 12.0, inner, 26.0), style(16.0, f.t.text).bold());
    let mut at = y + 50.0;
    for r in rows {
        at = prefs::row(app, f, r, x + 16.0, at, inner) + 14.0;
    }
    card.bottom() + 12.0
}

pub fn draw(app: &App, f: &mut Frame, x: f32, y: f32, w: f32) -> f32 {
    let t = f.t;
    let s = &app.settings;
    let ready = app.ready();

    let card = Rect::new(x, y, w, 188.0);
    f.card(card, s.typing_on && ready);
    logo(f, x + w / 2.0, y + 54.0, 34.0);
    let state = match (s.typing_on, ready) {
        (false, _) => "Voice typing is off",
        (true, true) => "Voice typing is ready",
        (true, false) => "Download a language first",
    };
    f.text(state, Rect::new(x, y + 100.0, w, 28.0), style(19.0, t.text).bold().center());
    f.text(
        "Click a text box in any app and speak. The words are typed live.",
        Rect::new(x + 16.0, y + 132.0, w - 32.0, 40.0),
        style(12.0, t.muted).center().wrap(),
    );
    let mut y = card.bottom() + 12.0;

    if !ready {
        let button = Rect::new(x + w / 2.0 - 90.0, y, 180.0, 40.0);
        f.button("Choose a language", button, |app| app.go(Screen::Models));
        y = button.bottom() + 12.0;
    }

    y = section(app, f, "Other apps", vec![
        Row::Toggle("Voice typing in other apps", "Off hides the floating microphone and stops listening.", s.typing_on, |s| s.typing_on = !s.typing_on),
        Row::Toggle("Start with Windows", "Waits next to the clock after you sign in.", s.autostart, |s| s.autostart = !s.autostart),
    ], x, y, w);
    y = section(app, f, "How it behaves", vec![
        Row::Toggle("Write the PC's sound too", "Videos and music playing on this PC, written along with your voice.", s.system_sound, |s| s.system_sound = !s.system_sound),
        Row::Toggle("Listen automatically", "Starts when a text cursor appears. Click the floating microphone to pause.", s.auto_listen, |s| s.auto_listen = !s.auto_listen),
        Row::Toggle("Always show the microphone", "Some apps hide their cursor from Windows; the button stays for them.", s.always_bubble, |s| s.always_bubble = !s.always_bubble),
        Row::Note("Ctrl+Alt+Space starts and stops it in any window."),
    ], x, y, w);

    let card = Rect::new(x, y, w, 182.0);
    f.card(card, false);
    f.text("Try it here", Rect::new(x + 16.0, y + 12.0, w - 32.0, 26.0), style(16.0, t.text).bold());
    f.edit(Field::Practice, Rect::new(x + 16.0, y + 48.0, w - 32.0, 90.0), true, 14.0, &app.practice);
    let status = if app.typing_status.is_empty() { "nothing yet" } else { &app.typing_status };
    f.text(&format!("Last event: {status}"), Rect::new(x + 16.0, y + 146.0, w - 32.0, 24.0), style(12.0, t.muted));
    card.bottom()
}
