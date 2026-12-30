<p align="center">
  <img src="docs/banner.svg" alt="VoxLy: speak, and it types. Offline speech-to-text for Android." width="100%">
</p>

<p align="center">
  <img alt="Version 0.3.0" src="https://img.shields.io/badge/version-0.3.0-7C6CFF">
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-35D0E5">
  <img alt="Offline" src="https://img.shields.io/badge/works-offline-111A33">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-FF5A5F">
</p>

Offline speech-to-text for Android, powered by [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). Download a model once; after that your voice never leaves the phone.

<p align="center">
  <img src="docs/demo.svg" alt="Tap a message box, speak, and the words are typed live" width="100%">
</p>

<p align="center">
  <img src="docs/features.svg" alt="VoxLy: live voice spectrum, animated dock, voice typing in other apps" width="100%">
</p>

> **Status:** version 0.3.0. This release has not been built or tested yet.

## New in 0.3.0

- **Send by voice:** in other apps, end your message with "ارسال شود" and pause; VoxLy taps the send button. The phrase and the wait are yours to change.
- A new dock: a liquid microphone with four animated buttons around it, and a lit status banner
- Redesigned settings: folding animated cards, new switches, chips and sliders, and shortcuts for battery, accessibility and permissions
- The floating microphone remembers its place and can rest on the edge of the screen
- The faint square behind tapped buttons is gone

## New in 0.2.3

- A floating switch for the phone's own sound: on, speaker audio is written too; off, it is filtered out. No extra permission.
- Animated floating microphone and message stage, new header with a typing switch.
- The practice box in "Other apps" is now recognised as a message box.

## New in 0.2.2

- The name in the header is its own lettering
- Grey placeholders such as "Message" are no longer typed into other apps
- Voice typing in other apps has an on/off switch
- Much fuller settings: accuracy, microphone, text cleanup, colour themes, and undo for the last recording
- The application ID is now `com.imaboli.voxly`, so it installs beside an older VoxLy; the read-aloud button is gone

## New in 0.2.1

- A new icon, header and look across every screen
- A live voice spectrum, animated message box, microphone button and status
- A new language screen, and recent texts in their own tile
- **Other apps** screen: setup steps that tick themselves, a practice box and the last thing that happened

## Features

| | |
|---|---|
| 🎙️ **Live text** | words appear while you speak |
| 💬 **Type into other apps** | tap a message box in Telegram or any app and just speak |
| ✈️ **Send by voice** | say your send phrase and the message goes, hands free |
| 🗣️ **Voice commands** | say "new line", "new paragraph" or "question mark" (Persian too) |
| 📌 **Pinned history** | keep important notes on top |
| ⚡ **Quick start** | the model is preloaded and the microphone records while it loads |
| 🌍 **Dozens of languages** | Persian by default |
| 🌊 **Voice UI** | aurora background, animated words and a spectrum that follows your voice |
| 📝 **Notes** | paragraphs, keywords, editing, searchable history, copy, share, save |
| ⚙️ **Your way** | high-accuracy mode, microphone and text cleanup, text size, colour themes, light and dark |

## Type into other apps

1. In VoxLy, download a model.
2. Open **Other apps** on the home screen and follow the steps until they are all ticked.
3. On Android 13+, if it is greyed out: **App info → ⋮ → Allow restricted settings**.
4. Open a chat, tap the text field and speak. No button needed.

Listening runs while the keyboard is open. Tap the floating microphone to pause it, drag it anywhere, or turn off **Listen automatically** on the Other apps screen. If the floating microphone never appears, turn on **Always show the microphone** there. It never types into password fields.

### Send by voice

Say your message, finish with **ارسال شود**, then stay quiet for a moment. VoxLy removes the phrase and taps the app's send button. In **Settings → Send by voice** you can turn it off, change the phrase, or set the wait (0.5 to 3 seconds).

VoxLy finds the send button by its label, so some apps may not work. The **Last event** line on the Other apps screen says what happened. After updating from an older version, turn the VoxLy accessibility service off and on once.

## Build

On the phone, in Termux (installs everything, saves `VoxLy.apk` to Downloads):

```sh
curl -fsSL https://raw.githubusercontent.com/iMaBoLi/VoxLy/main/scripts/termux-build.sh | bash
```

On Windows: clone the project and double-click `build-windows.cmd`. A window opens; press **Build APK** and `VoxLy.apk` is saved to the Desktop.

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
