<p align="center">
  <img src="docs/banner.svg" alt="VoxLy: speak, and it types. Offline speech-to-text for Android." width="100%">
</p>

<p align="center">
  <img alt="Version 0.1" src="https://img.shields.io/badge/version-0.1-7C6CFF">
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-35D0E5">
  <img alt="Offline" src="https://img.shields.io/badge/works-offline-111A33">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-FF5A5F">
</p>

Offline speech-to-text for Android, powered by [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). Download a model once; after that your voice never leaves the phone.

<p align="center">
  <img src="docs/demo.svg" alt="Tap a message box, speak, and the words are typed live" width="100%">
</p>

> **Status:** version 0.1. The Android code has not been compiled or tested yet; try the features in the web test version below.

## Features

| | |
|---|---|
| 🎙️ **Live text** | words appear while you speak |
| 💬 **Type into other apps** | tap a message box in Telegram or any app and just speak |
| 🗣️ **Voice commands** | say "new line", "new paragraph" or "question mark" (Persian too) |
| 🔊 **Read aloud** | hear your text with the phone's voice |
| 📌 **Pinned history** | keep important notes on top |
| ⚡ **Quick start** | the model is preloaded and the microphone records while it loads |
| 🌍 **Dozens of languages** | Persian by default |
| 🌊 **Voice UI** | aurora background, glowing transcript and a wave that follows your voice |
| 📝 **Notes** | paragraphs, keywords, editing, searchable history, copy, share, save |
| ⚙️ **Your way** | high-accuracy mode, text size, light and dark themes |

## Type into other apps

1. In VoxLy, download a model.
2. Open **Settings → Type into other apps → Turn on**, allow the microphone, then enable *VoxLy voice typing* in Accessibility.
3. On Android 13+, if it is greyed out: **App info → ⋮ → Allow restricted settings**.
4. Open a chat, tap the text field and speak. No button needed.

Listening runs while the keyboard is open. Tap the floating microphone to pause it, drag it anywhere, or turn off **Listen automatically** in Settings. It never types into password fields.

## Web test version

The same engine and screens in a browser (`web/`). Audio is recognized in the browser; models come from Hugging Face.

On Railway: New Project, Deploy from GitHub repo, pick this repository (the root `Dockerfile` is detected), then Settings, Networking, Generate Domain. The microphone needs https, which that domain has.

Locally: `docker build -t voxly-web . && docker run -p 8080:8080 voxly-web`. Tests: `node --test web/logic.test.mjs`.

It is a port of the Kotlin code, so Android-only bugs do not show here, and typing into other apps is tried in a built-in test chat.

## Build

On the phone, in Termux (installs everything, saves `VoxLy.apk` to Downloads):

```sh
curl -fsSL https://raw.githubusercontent.com/iMaBoLi/VoxLy/main/scripts/termux-build.sh | bash
```

On Windows, in PowerShell (installs everything, updates the source, saves `VoxLy.apk` to the Desktop):

```powershell
irm https://raw.githubusercontent.com/iMaBoLi/VoxLy/main/scripts/windows-build.ps1 | iex
```

On other computers:

Requires JDK 17, Android SDK 35, NDK 27.2.12479018, Rust 1.85 or newer.

```sh
rustup target add aarch64-linux-android
cargo install cargo-ndk
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk` (64-bit).

## License

GPL-3.0 (see `LICENSE`). [tinyasr](https://github.com/dkaraush/tinyasr) is included in `native/tinyasr/` under the same license. Vazirmatn font: [SIL OFL](docs/OFL-Vazirmatn.txt).
