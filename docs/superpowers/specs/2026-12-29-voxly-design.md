# VoxLy: design

## Goal
An Android speech-to-text app that works fully offline. A TinyASR model is downloaded once; text then appears live while you speak. Priorities: accuracy, speed, a good interface.

## Approaches
| Approach | For | Against |
|---|---|---|
| **1. Kotlin + Jetpack Compose + tinyasr's Rust library (chosen)** | fastest, most accurate | needs the NDK and Rust to build |
| 2. WebView with the web version | simple | slow, weak microphone access |
| 3. Flutter | iOS later | extra layer |

## Scope
- Android 8+ (API 26), arm64-v8a only.
- Live text: final words solid, provisional words faint.
- Models: per-language download and delete, progress, resume, SHA-256 check. Persian is the default.
- Features: live waveform, keywords, automatic paragraphs, history, editing, copy, share, save to file, high-accuracy switch, text size, keep screen on, light and dark themes, typing into other apps. English interface.
- Out of scope: audio file transcription, translation, language detection, iOS.

## Architecture
- `native/`: Rust library (`libvoxly_asr.so`) exposing JNI over `tinyasr` (copied into `native/tinyasr/` at commit `8bdecc4`).
- Audio: `AudioRecord`, 16 kHz mono float, `VOICE_RECOGNITION` source.
- A dedicated engine thread pinned to the big cores; recording runs on its own thread so no audio is lost.
- Models come from `huggingface.co/TelegramMessenger/TinyASR` at revision `fd84d0d9d53869464859e521b7e783ddae89f056`.
- The internet is used only to download models.
- Typing into other apps: an accessibility service draws a floating microphone and writes into the focused text field. A custom keyboard was the alternative; it would replace the user's keyboard.

## Look
- Ink `#111A33`, record coral `#FF5A5F`, voice gradient cyan `#35D0E5` to violet `#7C6CFF`.
- Font: Vazirmatn (OFL), which covers Latin and Persian.
- Signature: the voice itself, a pulsing orb and a flowing wave. Everything else stays quiet.

## License
tinyasr and its models are GPL-3.0, so the whole app is GPL-3.0 and open source.
