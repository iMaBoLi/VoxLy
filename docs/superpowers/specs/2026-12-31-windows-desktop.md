# VoxLy for Windows
Goal: the Android app on Windows 10/11 x64, same look and features, offline, standalone (no link to the phone).
Approach: Compose Desktop in `desktop/`, its own Gradle build. Same tinyasr engine, same UI code where it has no Android calls.
Rejected: Rust/egui or C# (lighter, but the UI must be redrawn and would not match); Windows speech APIs (no Persian).
Differences: no phone-sound capture; Enter sends; Android-only settings (battery, accessibility, vibration) are dropped.
Order, one push each: engine, look, home, languages, history, settings, typing into other apps, build script.
