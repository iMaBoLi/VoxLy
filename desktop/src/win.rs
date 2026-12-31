//! The few Windows services the app needs.

use windows::core::{w, HSTRING, PCWSTR, PWSTR};
use windows::Win32::Foundation::{BOOL, HANDLE, HWND};
use windows::Win32::Graphics::Dwm::{DwmSetWindowAttribute, DWMWA_USE_IMMERSIVE_DARK_MODE};
use windows::Win32::System::DataExchange::{CloseClipboard, EmptyClipboard, OpenClipboard, SetClipboardData};
use windows::Win32::System::Memory::{GlobalAlloc, GlobalLock, GlobalUnlock, GMEM_MOVEABLE};
use windows::Win32::System::Power::{SetThreadExecutionState, ES_CONTINUOUS, ES_DISPLAY_REQUIRED, ES_SYSTEM_REQUIRED};
use windows::Win32::System::Registry::{RegDeleteKeyValueW, RegGetValueW, RegSetKeyValueW, HKEY_CURRENT_USER, REG_SZ, RRF_RT_REG_DWORD};
use windows::Win32::UI::Controls::Dialogs::{GetSaveFileNameW, OFN_OVERWRITEPROMPT, OPENFILENAMEW};
use windows::Win32::UI::Shell::ShellExecuteW;
use windows::Win32::UI::WindowsAndMessaging::SW_SHOWNORMAL;

pub fn system_dark() -> bool {
    let mut light: u32 = 1;
    let mut size = 4u32;
    // Safety: the buffer is a u32 and `size` says so.
    unsafe {
        let _ = RegGetValueW(
            HKEY_CURRENT_USER,
            w!("Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"),
            w!("AppsUseLightTheme"),
            RRF_RT_REG_DWORD,
            None,
            Some((&mut light as *mut u32).cast()),
            Some(&mut size),
        );
    }
    light == 0
}

/// The start argument of a launch by Windows: stay next to the clock.
pub const HIDDEN: &str = "--hidden";

/// Adds VoxLy to, or takes it from, the programs Windows starts at sign-in. Written again at
/// every start, so a moved .exe is still found.
pub fn autostart(on: bool) {
    let key = w!("Software\\Microsoft\\Windows\\CurrentVersion\\Run");
    // Safety: zero-terminated strings; the size covers the value and its terminator.
    unsafe {
        if !on {
            let _ = RegDeleteKeyValueW(HKEY_CURRENT_USER, key, w!("VoxLy"));
        } else if let Ok(exe) = std::env::current_exe() {
            let command = HSTRING::from(format!("\"{}\" {HIDDEN}", exe.display()));
            let size = (command.len() as u32 + 1) * 2;
            let _ = RegSetKeyValueW(HKEY_CURRENT_USER, key, w!("VoxLy"), REG_SZ.0, Some(command.as_ptr().cast()), size);
        }
    }
}

pub fn dark_title(hwnd: HWND, dark: bool) {
    let value = BOOL::from(dark);
    // Safety: a BOOL attribute; older Windows just refuses it.
    unsafe {
        let _ = DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, (&value as *const BOOL).cast(), 4);
    }
}

/// Keeps the screen on while recording.
pub fn keep_awake(on: bool) {
    let flags = if on { ES_CONTINUOUS | ES_DISPLAY_REQUIRED | ES_SYSTEM_REQUIRED } else { ES_CONTINUOUS };
    // Safety: flags only.
    unsafe {
        SetThreadExecutionState(flags);
    }
}

pub fn copy(owner: HWND, text: &str) {
    let wide: Vec<u16> = text.replace('\n', "\r\n").encode_utf16().chain([0]).collect();
    // Safety: the block is as large as what is copied in; the clipboard owns it after SetClipboardData.
    unsafe {
        if OpenClipboard(owner).is_err() {
            return;
        }
        let _ = EmptyClipboard();
        if let Ok(block) = GlobalAlloc(GMEM_MOVEABLE, wide.len() * 2) {
            let to = GlobalLock(block).cast::<u16>();
            if !to.is_null() {
                std::ptr::copy_nonoverlapping(wide.as_ptr(), to, wide.len());
                let _ = GlobalUnlock(block);
                let _ = SetClipboardData(13 /* CF_UNICODETEXT */, HANDLE(block.0));
            }
        }
        let _ = CloseClipboard();
    }
}

/// Windows has no share sheet for desktop apps: the text goes into a new e-mail.
pub fn share(text: &str) {
    let mut url = String::from("mailto:?body=");
    for b in text.bytes() {
        if b.is_ascii_alphanumeric() {
            url.push(b as char);
        } else {
            url.push_str(&format!("%{b:02X}"));
        }
    }
    // Safety: zero-terminated strings.
    unsafe {
        ShellExecuteW(None, w!("open"), &HSTRING::from(url), None, None, SW_SHOWNORMAL);
    }
}

/// Asks for a file and writes the text to it. Runs its own message loop.
pub fn save_text(owner: HWND, text: &str) {
    let mut file = [0u16; 520];
    for (to, c) in file.iter_mut().zip("VoxLy.txt".encode_utf16()) {
        *to = c;
    }
    let mut dialog = OPENFILENAMEW {
        lStructSize: std::mem::size_of::<OPENFILENAMEW>() as u32,
        hwndOwner: owner,
        lpstrFilter: w!("Text\0*.txt\0"),
        lpstrFile: PWSTR(file.as_mut_ptr()),
        nMaxFile: file.len() as u32,
        lpstrDefExt: PCWSTR(w!("txt").as_ptr()),
        Flags: OFN_OVERWRITEPROMPT,
        ..Default::default()
    };
    // Safety: the struct and its buffer live through the call.
    if unsafe { GetSaveFileNameW(&mut dialog) }.as_bool() {
        let end = file.iter().position(|&c| c == 0).unwrap_or(0);
        let path = String::from_utf16_lossy(&file[..end]);
        let _ = std::fs::write(path, text);
    }
}
