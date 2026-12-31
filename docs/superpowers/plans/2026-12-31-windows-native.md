# Windows app, native rewrite

The Compose (Java) app was too large and used too much memory and CPU.

Chosen: Rust with the `windows` crate (Direct2D, DirectWrite, waveIn, SendInput), linking `tinyasr`
directly. One portable exe. Rejected: egui (no Arabic shaping), Slint (weak right-to-left), WebView (heavy).

Files in `desktop/src`: `data.rs` (settings, history, text rules, models), `engine.rs` (microphone and
recognition threads), `gfx.rs` (drawing), `ui.rs` (screens), `main.rs` (window, typing, floating mic, tray).

Low use: nothing is redrawn unless something changes; animation only while listening; the model is
loaded on first use and freed after 5 minutes without a recording.
