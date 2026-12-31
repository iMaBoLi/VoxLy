//! The icon next to the clock, so typing in other apps keeps working with the window closed.

use crate::gfx::{rgb, Gfx, Rect, WHITE};
use crate::layer::Layer;
use windows::core::{w, Result};
use windows::Win32::Foundation::{HWND, POINT};
use windows::Win32::Graphics::Gdi::{CreateBitmap, DeleteObject};
use windows::Win32::UI::Shell::*;
use windows::Win32::UI::WindowsAndMessaging::*;

/// Clicks on the icon arrive as this message.
pub const CLICK: u32 = WM_APP + 1;
/// A second start of VoxLy asks the first one for its window.
pub const SHOW: u32 = WM_APP + 2;

const OPEN: usize = 1;
const QUIT: usize = 2;

/// The VoxLy mark: a violet disc with three bars.
pub fn mark(gfx: &Gfx) -> Result<HICON> {
    let layer = Layer::new(64, 64)?;
    layer.draw(gfx, 64.0, |p| {
        p.gradient(Rect::new(1.0, 1.0, 62.0, 62.0), 31.0, rgb(0x7C6CFF), rgb(0xC24BB4));
        for (x, half) in [(19.0, 8.0), (32.0, 17.0), (45.0, 8.0)] {
            p.fill(Rect::new(x - 3.5, 32.0 - half, 7.0, half * 2.0), 3.5, WHITE);
        }
    })?;
    // Safety: the icon copies both bitmaps, which may go afterwards.
    unsafe {
        let mask = CreateBitmap(64, 64, 1, 1, None);
        let info = ICONINFO { fIcon: true.into(), xHotspot: 0, yHotspot: 0, hbmMask: mask, hbmColor: layer.bitmap };
        let icon = CreateIconIndirect(&info);
        let _ = DeleteObject(mask);
        icon
    }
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
