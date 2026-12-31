<p align="center">
  <img src="docs/banner.svg" alt="VoxLy: speak, and it types. Offline speech-to-text." width="100%">
</p>

<p align="center">
  <a href="https://github.com/iMaBoLi/VoxLy/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/iMaBoLi/VoxLy?color=7C6CFF"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-35D0E5">
  <img alt="Windows 10 and 11" src="https://img.shields.io/badge/Windows-10%2F11-7C6CFF">
  <img alt="Offline" src="https://img.shields.io/badge/works-offline-111A33">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-FF5A5F">
</p>

<p align="center">
  <b>Offline speech-to-text for Android and Windows. Speak, and it types.</b><br>
  <a href="https://github.com/iMaBoLi/VoxLy/releases/latest">Download for Android or Windows</a> · <a href="CHANGELOG.md">Changelog</a>
</p>

## What is VoxLy?

A speech-to-text app for Android and Windows, powered by [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). Download a language model once; after that everything runs on your device and your voice never leaves it. The two apps look the same and work on their own; they never need to connect to each other.

<p align="center">
  <img src="docs/demo.svg" alt="Tap a message box, speak, and the words are typed live" width="100%">
</p>

## Download

Get both from the [releases page](https://github.com/iMaBoLi/VoxLy/releases/latest):

| System | File | Needs |
|---|---|---|
| Android | `VoxLy-0.4.0.apk` | Android 8+, 64-bit phone |
| Windows | `VoxLy-0.4.0-windows-x64.exe` | Windows 10 or 11, 64-bit; nothing to install |

## Features

| Feature | What it does |
|---|---|
| 🎙️ Live text | words appear while you speak |
| 💬 Type into other apps | Telegram, Instagram or any text box |
| ✈️ Send by voice | say your send phrase and the message goes |
| 🔊 Phone sound | write speaker audio too, or filter it out |
| 🗣️ Voice commands | "new line", "new paragraph", "question mark" (Persian too) |
| 📝 Notes | edit, search, pin, copy, share and save |
| 🌍 Languages | dozens, Persian by default |
| 🎨 Look | light, dark and black themes, colours and text size |

<p align="center">
  <img src="docs/features.svg" alt="VoxLy: live voice spectrum, animated dock, voice typing in other apps" width="100%">
</p>

## Install on Android

1. Download the APK from the [releases page](https://github.com/iMaBoLi/VoxLy/releases/latest) and install it.
2. Open the app and download a language model (about 30 to 40 MB). This is the only time internet is needed.
3. Allow the microphone and speak.

## Windows

New in 0.4.0: a native app written in Rust, drawn directly with Windows' own Direct2D. No Java, no emulation, no installer: one `.exe` of about 2 MB (the language model is downloaded separately).

1. Download the `.exe` from the [releases page](https://github.com/iMaBoLi/VoxLy/releases/latest) and run it. It is not code-signed, so SmartScreen may warn you: choose **More info → Run anyway**.
2. Download a language inside the app. This is the only time internet is needed.
3. Pick your microphone in **Settings → Microphone** and speak.

- Click a text box in any program and speak, or use the floating microphone or **Ctrl+Alt+Space**.
- Send by voice presses **Enter**.
- VoxLy starts with Windows and waits next to the clock. Turn **Start with Windows** off on the **Other apps** screen or in Settings.
- With typing in other apps on, closing the window keeps VoxLy next to the clock; quit it from that icon.
- To stay light, it draws only when something changes and frees the language model after 5 minutes without a recording.
- While **Listen automatically** is on, the microphone starts whenever a text cursor appears. Turn it off to start only by hand.

Differences from Android:

- **The PC's sound:** the switch above the floating microphone (also in **Settings → Recording**) writes what the PC is playing along with your voice. It is off at first.
- There is no noise suppression or vibration.
- **Share** opens a new e-mail.
- Text boxes are found in classic programs, browsers, Store apps and the terminal. Where an app tells Windows nothing about its box, click the floating microphone to dictate into it.
- Windows does not let a normal program type into one running as administrator; the words are copied so you can paste them.

## Typing into other apps on Android

1. Open **Other apps** and follow the steps until they are all ticked.
2. On Android 13+, if the switch is greyed out: **App info → ⋮ → Allow restricted settings**.
3. In any app, tap a text box and speak.

- It listens while the keyboard is open. Tap the floating microphone to pause it; drag it to move it.
- If the floating microphone does not appear, turn on **Always show the microphone**.
- It never types into password fields.
- After an update, turn the VoxLy accessibility service off and on once.

### Send by voice

Say your message, finish with "**ارسال شود**" (the default phrase, Persian for "send"), then stay quiet for a moment. In **Settings → Send by voice** you can turn it off, change the phrase, or set the wait (0.5 to 3 seconds). The send button is found by its label, so some apps may not work. The **Last event** line on the Other apps screen shows what happened.

## Android settings

| Section | What you can set |
|---|---|
| Send by voice | send phrase and wait time |
| Keep it working | shortcuts to battery, accessibility and permissions |
| Recognition | accuracy, processor cores, special words |
| Microphone | source, boost, noise removal, auto-stop |
| Text | commands, punctuation, Persian letters and digits, replacements |
| Recording | phone sound, vibration, auto-copy, history |
| Other apps | on/off, floating microphone size and opacity |
| Look | theme, colour, text size and line spacing |
| Data | delete recent texts, reset settings |

## Privacy

Speech recognition is fully offline. The app uses the microphone, and the internet only to download models. The accessibility service is only for typing and sending in other apps.

## Build from source

On Windows 10/11 (x64), double-click **`build.cmd`**. It downloads what is missing (Java 17, Gradle, the Android SDK and NDK, Rust) and saves both apps to the Desktop:

- `VoxLy-0.4.0.apk` for Android
- `VoxLy-0.4.0-windows-x64.exe` for Windows

The first run takes a while. A Gradle you already have is used instead of downloading it again: put `gradle-8.10.2-bin.zip` (or the unzipped `gradle-8.10.2` folder) next to `build.cmd`. If a download fails, run it again; it continues where it stopped.

The Android app alone, on other systems (JDK 17, Android SDK 35, NDK 27.2.12479018, Rust 1.85+):

```sh
rustup target add aarch64-linux-android
cargo install cargo-ndk
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

## License

GPL-3.0 (see [LICENSE](LICENSE)). [tinyasr](https://github.com/dkaraush/tinyasr) is included in `native/tinyasr/` under the same license. Vazirmatn font: [SIL OFL](docs/OFL-Vazirmatn.txt). Icons: [Material Icons](https://github.com/google/material-design-icons), Apache-2.0.
