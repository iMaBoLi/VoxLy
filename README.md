# VoxLy

Offline speech-to-text for Android, powered by [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). Text appears live while you speak.

**Status: the code is written but has not been compiled or tested yet.**

## Features
Live text, waveform, dozens of languages (Persian by default), keywords, paragraphs, history, editing, copy, share, save to file, high-accuracy mode, light and dark themes.

## Build
Requires JDK 17, Android SDK 35, NDK 27.2.12479018, Rust 1.85 or newer.

```sh
rustup target add aarch64-linux-android
cargo install cargo-ndk
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk` (Android 8+, 64-bit).

## License
GPL-3.0 (see `LICENSE`). [tinyasr](https://github.com/dkaraush/tinyasr) is included in `native/tinyasr/` under the same license. Vazirmatn font: [SIL OFL](docs/OFL-Vazirmatn.txt).
