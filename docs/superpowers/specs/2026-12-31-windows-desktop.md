# VoxLy for Windows
Goal: the Android app on Windows 10/11 x64, same look and features, offline, standalone (no link to the phone).
Approach: native Rust with Direct2D in `desktop/`, using the same tinyasr engine. See `../plans/2026-12-31-windows-native.md`.
The first version (Compose Desktop) was replaced because it was too large and used too much memory and CPU.
Differences: no phone-sound capture; Enter sends; Android-only settings (battery, accessibility, vibration) are dropped.
