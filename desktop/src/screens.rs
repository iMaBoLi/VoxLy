//! The scrolling screens. Each draws from `y` down and returns where it ended.

use crate::app::{model_of, App, Screen};
use crate::catalog::MODELS;
use crate::edits::Field;
use crate::gfx::{style, Rect, RED, WHITE};
use crate::ui::{icon, logo, progress, Frame};
use crate::{settings, store, win};
use std::sync::atomic::Ordering;

fn search(app: &App, f: &mut Frame, x: f32, y: f32, w: f32, hint: &str) -> f32 {
    f.text(hint, Rect::new(x + 4.0, y, w, 20.0), style(12.0, f.t.muted));
    f.edit(Field::Search, Rect::new(x, y + 22.0, w, 42.0), false, 14.0, &app.search);
    y + 76.0
}

pub fn models(app: &App, f: &mut Frame, x: f32, y: f32, w: f32) -> f32 {
    let t = f.t;
    let dir = app.models_dir();
    let mut y = search(app, f, x, y, w, "Search languages");
    let wanted = app.search.trim().to_lowercase();
    let mut shown: Vec<_> = MODELS
        .iter()
        .filter(|m| m.languages.iter().any(|l| l.1.to_lowercase().contains(&wanted)))
        .map(|m| (store::installed(&dir, m), m))
        .collect();
    shown.sort_by_key(|m| !m.0); // installed first
    for (installed, model) in shown {
        let chips_top = y + 46.0;
        // Lay the language chips out first: the card's height depends on them.
        let mut chips = Vec::new();
        let (mut cx, mut cy) = (x + 14.0, chips_top);
        for &(code, title) in model.languages {
            let width = f.p.gfx.measure(title, style(13.0, t.text).bold(), w).0 + 34.0;
            if cx + width > x + w - 14.0 && cx > x + 14.0 {
                (cx, cy) = (x + 14.0, cy + 42.0);
            }
            chips.push((Rect::new(cx, cy, width, 34.0), code, title));
            cx += width + 8.0;
        }
        let card = Rect::new(x, y, w, cy + 48.0 - y);
        let current = app.settings.model_id == model.id;
        f.card(card, current && installed);
        let size = format!("{} MB{}", model.asset.size / 1_000_000, if installed { " · on this PC" } else { "" });
        f.text(&size, Rect::new(x + 18.0, y + 10.0, w - 140.0, 26.0), style(12.0, t.muted));

        let (right, mid) = (card.right() - 30.0, y + 24.0);
        if let Some(d) = app.downloads.get(model.id) {
            progress(f, Rect::new(right - 160.0, mid - 11.0, 130.0, 22.0), d.0);
            f.round(icon::CANCEL, right, mid, 16.0, RED, true, move |app| {
                if let Some(d) = app.downloads.get(model.id) {
                    d.1.store(true, Ordering::Relaxed);
                }
            });
        } else if installed {
            let armed = app.armed == Some(model.id);
            if armed {
                f.text("Tap again to delete", Rect::new(right - 160.0, mid - 12.0, 136.0, 24.0), style(12.0, RED));
            }
            f.round(icon::DELETE, right, mid, 16.0, RED, true, move |app| {
                if app.armed == Some(model.id) {
                    app.armed = None;
                    app.delete_model(model);
                } else {
                    app.armed = Some(model.id);
                }
            });
        } else {
            f.round(icon::DOWNLOAD, right, mid, 16.0, t.primary, true, move |app| app.download(model));
        }

        for (r, code, title) in chips {
            let selected = current && app.settings.lang == code;
            if selected {
                f.p.gradient(r, 17.0, t.start, t.end);
            } else {
                f.p.fill(r, 17.0, t.high);
            }
            f.text(title, r, style(13.0, if selected { WHITE } else { t.text }).bold().center());
            f.on(r, move |app| {
                app.stop();
                app.update(|s| (s.model_id, s.lang) = (model.id.into(), code.into()));
                if store::installed(&app.models_dir(), model_of(model.id)) {
                    app.go(Screen::Home);
                } else {
                    app.download(model);
                }
            });
        }
        y = card.bottom() + 10.0;
    }
    y
}

fn ago(time: u64) -> String {
    let minutes = settings::now_ms().saturating_sub(time) / 60_000;
    match minutes {
        0 => "Just now".into(),
        1..=59 => format!("{minutes} min ago"),
        60..=1439 => format!("{} h ago", minutes / 60),
        _ => format!("{} days ago", minutes / 1440),
    }
}

pub fn history(app: &App, f: &mut Frame, x: f32, y: f32, w: f32) -> f32 {
    let t = f.t;
    if app.history.is_empty() {
        logo(f, x + w / 2.0, y + 130.0, 46.0);
        f.text("Each recording is kept here after you stop.", Rect::new(x, y + 196.0, w, 48.0), style(14.0, t.text).center().wrap());
        f.button("Start speaking", Rect::new(x + w / 2.0 - 80.0, y + 258.0, 160.0, 40.0), |app| app.go(Screen::Home));
        return y + 310.0;
    }
    let mut y = search(app, f, x, y, w, "Search recent texts");
    let wanted = app.search.trim().to_lowercase();
    let mut shown: Vec<_> = app.history.iter().filter(|e| e.text.to_lowercase().contains(&wanted)).collect();
    shown.sort_by_key(|e| !e.pinned);
    for entry in shown {
        let s = style(15.0, t.text).wrap();
        let tall = f.p.gfx.measure(&entry.text, s, w - 32.0).1.min(72.0);
        let card = Rect::new(x, y, w, tall + 66.0);
        f.card(card, entry.pinned);
        f.text(&entry.text, Rect::new(x + 16.0, y + 12.0, w - 32.0, tall), s);
        let load = entry.text.clone();
        f.on(card, move |app| {
            if app.recording.is_none() {
                app.set_text(load.clone());
                app.go(Screen::Home);
            }
        });
        let row = card.bottom() - 26.0;
        f.text(&ago(entry.time), Rect::new(x + 16.0, row - 12.0, 120.0, 24.0), style(12.0, t.muted));
        let time = entry.time;
        let at = move |app: &App| app.history.iter().position(|e| e.time == time);
        let star = if entry.pinned { (icon::STARRED, t.main) } else { (icon::STAR, t.outline) };
        f.round(star.0, card.right() - 112.0, row, 18.0, star.1, true, move |app| {
            if let Some(i) = at(app) {
                app.history[i].pinned = !app.history[i].pinned;
                app.save_history();
            }
        });
        let shared = entry.text.clone();
        f.round(icon::SHARE, card.right() - 70.0, row, 18.0, t.second, true, move |_| win::share(&shared));
        f.round(icon::DELETE, card.right() - 28.0, row, 18.0, RED, true, move |app| {
            if let Some(i) = at(app) {
                app.history.remove(i);
                app.save_history();
            }
        });
        y = card.bottom() + 10.0;
    }
    y
}
