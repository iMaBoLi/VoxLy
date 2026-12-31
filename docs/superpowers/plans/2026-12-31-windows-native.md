# Windows app, native rewrite

The Compose (Java) app was too large and used too much memory and CPU.

Chosen: Rust with the `windows` crate (Direct2D, DirectWrite, waveIn, SendInput), linking `tinyasr`
directly. One portable exe. Rejected: egui (no Arabic shaping), Slint (weak right-to-left), WebView (heavy).

Files in `desktop/src`: `settings.rs`, `store.rs`, `catalog.rs`, `text.rs` (settings, history, models, text
rules), `engine.rs` (microphone and recognition threads), `gfx.rs`, `layer.rs` (drawing), `ui.rs`,
`screens.rs`, `prefs.rs`, `apps.rs` (screens), `edits.rs` (text boxes), `keys.rs`, `typing.rs` (typing into
other apps), `bubble.rs` (floating mic), `tray.rs`, `win.rs`, `main.rs`.

Low use: nothing is redrawn unless something changes; animation only while listening; the model is
loaded on first use and freed after 5 minutes without a recording.
