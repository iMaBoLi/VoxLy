# VoxLy changelog

## 0.4.0

### New
- **VoxLy for Windows** (first version): a small native app in Rust that looks like the Android one, offline, with typing into other programs, send by voice, a floating microphone, a tray icon and Ctrl+Alt+Space.
- On Windows you can also write what the PC is playing, with a switch above the floating microphone.
- It starts with Windows (you can turn that off).
- The `.exe`, the tray and the window carry the same icon and mark as the Android app.
- The buttons on Windows use the Android app's own icons.
- It is a single `.exe` of about 2 MB, with no Java and no installer.
- One `build.cmd` builds both the Android APK and the Windows app.

### Removed
- The old APK build scripts, including the Termux one.

## 0.3.0

### New
- **Send by voice:** in other apps, end your message with "ارسال شود" and pause; VoxLy taps the send button. The phrase and the wait are yours to change.
- A new dock with a liquid microphone, four animated buttons and a lit status banner.
- Redesigned settings: folding animated cards, new switches, chips and sliders, and shortcuts for battery, accessibility and permissions.
- The floating microphone remembers its place and can rest on the edge of the screen.

### Fixed
- The faint square behind tapped buttons is gone.

## 0.2.3

- A floating switch for the phone's own sound: on, speaker audio is written too; off, it is filtered out. No extra permission.
- Animated floating microphone and message stage, new header with a typing switch.
- Fixed: the practice box in "Other apps" is now recognised as a message box.

## 0.2.2

- The name in the header is its own lettering.
- An on/off switch for voice typing in other apps.
- Fuller settings: accuracy, microphone, text cleanup, colour themes, and undo for the last recording.
- Fixed: grey placeholders such as "Message" are no longer typed into other apps.
- The application ID is now `com.imaboli.voxly`; the read-aloud button is gone.

## 0.2.1

- A new icon, header and look.
- A live voice spectrum, animated message box, microphone button and status.
- A new language screen and recent texts.
- The "Other apps" screen with setup steps, a practice box and the last event.
