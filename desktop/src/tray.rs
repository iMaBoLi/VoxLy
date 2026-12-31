//! The icon next to the clock, so typing in other apps keeps working with the window closed.

use windows::core::{w, Result, PCWSTR};
use windows::Win32::Foundation::{HWND, POINT};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::Shell::*;
use windows::Win32::UI::WindowsAndMessaging::*;

/// Clicks on the icon arrive as this message.
pub const CLICK: u32 = WM_APP + 1;
/// A second start of VoxLy asks the first one for its window.
pub const SHOW: u32 = WM_APP + 2;

const OPEN: usize = 1;
const QUIT: usize = 2;

/// The icon inside the .exe (see build.rs): the Android launcher icon.
pub fn mark() -> Result<HICON> {
    // Safety: resource 1 of this program.
    unsafe { LoadIconW(GetModuleHandleW(None)?, PCWSTR(1 as *const u16)) }
}

fn data(hwnd: HWND) -> NOTIFYICONDATAW {
    NOTIFYICONDATAW { cbSize: std::mem::size_of::<NOTIFYICONDATAW>() as u32, hWnd: hwnd, uID: 1, ..Default::default() }
}

pub fn add(hwnd: HWND, icon: HICON) {
    let mut d = data(hwnd);
    d.uFlags = NIF_ICON | NIF_MESSAGE | NIF_TIP;
    d.uCallbackMessage = CLICK;
    d.hIcon = icon;
    for (to, c) in d.szTip.iter_mut().zip("VoxLy".encode_utf16()) {
        *to = c;
    }
    // Safety: a complete struct for a live window.
    unsafe {
        let _ = Shell_NotifyIconW(NIM_ADD, &d);
    }
}

pub fn remove(hwnd: HWND) {
    // Safety: the same window and id as `add`.
    unsafe {
        let _ = Shell_NotifyIconW(NIM_DELETE, &data(hwnd));
    }
}

pub fn show_window(hwnd: HWND) {
    // Safety: a window of this or of the first VoxLy.
    unsafe {
        let _ = ShowWindow(hwnd, if IsIconic(hwnd).as_bool() { SW_RESTORE } else { SW_SHOW });
        let _ = SetForegroundWindow(hwnd);
    }
}

/// A left click opens the window, a right click the menu. Runs its own message loop.
pub fn clicked(hwnd: HWND, event: u32) {
    if event == WM_LBUTTONUP {
        return show_window(hwnd);
    }
    if event != WM_RBUTTONUP {
        return;
    }
    // Safety: the menu lives only inside this block.
    unsafe {
        let Ok(menu) = CreatePopupMenu() else { return };
        let _ = AppendMenuW(menu, MF_STRING, OPEN, w!("Open VoxLy"));
        let _ = AppendMenuW(menu, MF_STRING, QUIT, w!("Quit"));
        let mut at = POINT::default();
        let _ = GetCursorPos(&mut at);
        // Without this the menu stays open after clicking elsewhere.
        let _ = SetForegroundWindow(hwnd);
        let chosen = TrackPopupMenu(menu, TPM_RETURNCMD | TPM_RIGHTBUTTON, at.x, at.y, 0, hwnd, None).0 as usize;
        let _ = DestroyMenu(menu);
        match chosen {
            OPEN => show_window(hwnd),
            QUIT => {
                let _ = DestroyWindow(hwnd);
            }
            _ => {}
        }
    }
}
