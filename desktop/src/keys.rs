//! Looking at the app in front and typing into it.

use windows::Win32::Foundation::{HWND, POINT};
use windows::Win32::System::Threading::GetCurrentProcessId;
use windows::Win32::UI::Input::KeyboardAndMouse::*;
use windows::Win32::UI::WindowsAndMessaging::*;

/// The window in front: whether it shows a text cursor, a password box, or is VoxLy itself.
pub struct Focus {
    pub window: isize,
    pub caret: bool,
    pub password: bool,
    pub own: bool,
}

fn process_of(window: HWND) -> (u32, u32) {
    let mut process = 0;
    // Safety: any handle is accepted; a dead one gives zeros.
    let thread = unsafe { GetWindowThreadProcessId(window, Some(&mut process)) };
    (thread, process)
}

fn own(process: u32) -> bool {
    // Safety: no arguments.
    process == unsafe { GetCurrentProcessId() }
}

pub fn focus() -> Option<Focus> {
    // Safety: the structs and buffers are sized as the calls are told.
    unsafe {
        let window = GetForegroundWindow();
        if window.is_invalid() {
            return None;
        }
        let (thread, process) = process_of(window);
        let mut info = GUITHREADINFO { cbSize: std::mem::size_of::<GUITHREADINFO>() as u32, ..Default::default() };
        let (mut caret, mut password) = (false, false);
        if GetGUIThreadInfo(thread, &mut info).is_ok() {
            caret = !info.hwndCaret.is_invalid();
            if !info.hwndFocus.is_invalid() {
                let mut name = [0u16; 64];
                let length = GetClassNameW(info.hwndFocus, &mut name) as usize;
                // Only classic Windows boxes say they hold a password; browsers do not.
                password = String::from_utf16_lossy(&name[..length]).eq_ignore_ascii_case("Edit")
                    && GetWindowLongW(info.hwndFocus, GWL_STYLE) & ES_PASSWORD != 0;
            }
        }
        Some(Focus { window: window.0 as isize, caret, password, own: own(process) })
    }
}

pub fn foreground() -> isize {
    // Safety: no arguments.
    unsafe { GetForegroundWindow().0 as isize }
}

pub fn down(key: VIRTUAL_KEY) -> bool {
    // Safety: a key code.
    unsafe { GetAsyncKeyState(key.0 as i32) < 0 }
}

/// The mouse button is down on another app: the cursor may be moving.
pub fn clicking() -> bool {
    if !down(VK_LBUTTON) {
        return false;
    }
    let mut at = POINT::default();
    // Safety: the call fills the point.
    unsafe { GetCursorPos(&mut at).is_ok() && !own(process_of(WindowFromPoint(at)).1) }
}

fn stroke(key: VIRTUAL_KEY, unit: u16, flags: KEYBD_EVENT_FLAGS) -> INPUT {
    INPUT {
        r#type: INPUT_KEYBOARD,
        Anonymous: INPUT_0 { ki: KEYBDINPUT { wVk: key, wScan: unit, dwFlags: flags, ..Default::default() } },
    }
}

fn tap(to: &mut Vec<INPUT>, key: VIRTUAL_KEY) {
    to.push(stroke(key, 0, KEYBD_EVENT_FLAGS(0)));
    to.push(stroke(key, 0, KEYEVENTF_KEYUP));
}

fn send(strokes: &[INPUT]) -> bool {
    // Safety: a slice of complete INPUT records.
    strokes.is_empty() || unsafe { SendInput(strokes, std::mem::size_of::<INPUT>() as i32) } as usize == strokes.len()
}

/// Deletes `back` characters, then types `text`. False when Windows refuses, as for administrator apps.
pub fn type_text(back: usize, text: &str) -> bool {
    let mut strokes = Vec::new();
    for _ in 0..back {
        tap(&mut strokes, VK_BACK);
    }
    for unit in text.encode_utf16() {
        if unit == u16::from(b'\n') {
            // Shift+Enter: a new line without sending the message.
            strokes.push(stroke(VK_SHIFT, 0, KEYBD_EVENT_FLAGS(0)));
            tap(&mut strokes, VK_RETURN);
            strokes.push(stroke(VK_SHIFT, 0, KEYEVENTF_KEYUP));
        } else {
            strokes.push(stroke(VIRTUAL_KEY(0), unit, KEYEVENTF_UNICODE));
            strokes.push(stroke(VIRTUAL_KEY(0), unit, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP));
        }
    }
    send(&strokes)
}

pub fn enter() -> bool {
    let mut strokes = Vec::new();
    tap(&mut strokes, VK_RETURN);
    send(&strokes)
}
