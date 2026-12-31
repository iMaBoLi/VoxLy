//! Text boxes are real Windows EDIT controls, so typing, selection and Persian input work as everywhere.

use crate::gfx::{rtl, Color, Rect};
use std::cell::Cell;
use std::collections::HashMap;
use windows::core::{w, HSTRING, PCWSTR};
use windows::Win32::Foundation::{COLORREF, HWND, LPARAM, LRESULT, WPARAM};
use windows::Win32::Graphics::Gdi::*;
use windows::Win32::UI::Input::KeyboardAndMouse::{GetFocus, SetFocus};
use windows::Win32::UI::WindowsAndMessaging::*;

#[derive(Clone, Copy, PartialEq, Eq, Hash, Debug)]
pub enum Field {
    Message,
    SendPhrase,
    Hotwords,
    Replacements,
    Search,
    Practice,
}

/// Where a box goes this frame, in DIPs.
pub struct Placed {
    pub field: Field,
    pub rect: Rect,
    pub multiline: bool,
    pub size: f32,
    pub back: Color,
    pub ink: Color,
}

thread_local! {
    // Read by WM_CTLCOLOREDIT, which can arrive while the app is busy.
    static COLORS: Cell<(u32, u32, isize)> = const { Cell::new((0, 0xFF_FFFF, 0)) };
}

fn colorref(c: Color) -> u32 {
    (c.0 & 0xFF) << 16 | (c.0 & 0xFF00) | c.0 >> 16
}

/// Answers WM_CTLCOLOREDIT.
pub fn color(dc: HDC) -> LRESULT {
    let (ink, back, brush) = COLORS.get();
    // Safety: the DC comes with the message.
    unsafe {
        SetTextColor(dc, COLORREF(ink));
        SetBkColor(dc, COLORREF(back));
    }
    LRESULT(brush)
}

#[derive(Default)]
pub struct Edits {
    boxes: HashMap<Field, HWND>,
    fonts: HashMap<u32, HFONT>,
}

impl Edits {
    pub fn field_of(&self, hwnd: HWND) -> Option<Field> {
        self.boxes.iter().find(|b| *b.1 == hwnd).map(|b| *b.0)
    }

    pub fn focused(&self, field: Field) -> bool {
        // Safety: reads the focus of this thread.
        self.boxes.get(&field).is_some_and(|&h| unsafe { GetFocus() } == h)
    }

    pub fn read(&self, field: Field) -> String {
        let Some(&hwnd) = self.boxes.get(&field) else { return String::new() };
        // Safety: a live child window; the buffer has room for the text and its zero.
        unsafe {
            let mut buffer = vec![0u16; GetWindowTextLengthW(hwnd) as usize + 1];
            let read = GetWindowTextW(hwnd, &mut buffer) as usize;
            String::from_utf16_lossy(&buffer[..read]).replace("\r\n", "\n")
        }
    }

    /// Follows the direction of what is typed.
    pub fn direct(&self, field: Field) {
        let Some(&hwnd) = self.boxes.get(&field) else { return };
        let wanted = rtl(&self.read(field));
        let bits = (WS_EX_RTLREADING.0 | WS_EX_RIGHT.0) as isize;
        // Safety: a live child window.
        unsafe {
            let now = GetWindowLongPtrW(hwnd, GWL_EXSTYLE);
            let next = if wanted { now | bits } else { now & !bits };
            if next != now {
                SetWindowLongPtrW(hwnd, GWL_EXSTYLE, next);
                let _ = InvalidateRect(hwnd, None, true);
            }
        }
    }

    fn write(&self, field: Field, text: &str) {
        if let Some(&hwnd) = self.boxes.get(&field) {
            // Safety: a live child window.
            unsafe {
                let _ = SetWindowTextW(hwnd, &HSTRING::from(text.replace('\n', "\r\n")));
            }
            self.direct(field);
        }
    }

    /// Creates, moves and hides the boxes to match the frame just drawn. `value` gives the text of a
    /// new box and of those in `stale`.
    pub fn sync(&mut self, parent: HWND, placed: &[Placed], scale: f32, stale: &mut Vec<Field>, value: impl Fn(Field) -> String) {
        // Safety: only child windows of `parent`, on its own thread.
        unsafe {
            for (&field, &hwnd) in &self.boxes {
                if !placed.iter().any(|p| p.field == field) && IsWindowVisible(hwnd).as_bool() {
                    if GetFocus() == hwnd {
                        let _ = SetFocus(parent);
                    }
                    let _ = ShowWindow(hwnd, SW_HIDE);
                }
            }
            for p in placed {
                let (ink, back) = (colorref(p.ink), colorref(p.back));
                let old = COLORS.get();
                if old.0 != ink || old.1 != back || old.2 == 0 {
                    if old.2 != 0 {
                        let _ = DeleteObject(HBRUSH(old.2 as *mut _));
                    }
                    COLORS.set((ink, back, CreateSolidBrush(COLORREF(back)).0 as isize));
                    for &hwnd in self.boxes.values() {
                        let _ = InvalidateRect(hwnd, None, true);
                    }
                }
                let new = !self.boxes.contains_key(&p.field);
                if new {
                    let multi = if p.multiline { ES_MULTILINE | ES_AUTOVSCROLL | ES_WANTRETURN } else { ES_AUTOHSCROLL };
                    let style = WS_CHILD | WINDOW_STYLE(multi as u32);
                    let Ok(hwnd) = CreateWindowExW(
                        WINDOW_EX_STYLE(0), w!("EDIT"), PCWSTR::null(), style, 0, 0, 0, 0, parent, None, None, None,
                    ) else {
                        continue;
                    };
                    self.boxes.insert(p.field, hwnd);
                }
                let hwnd = self.boxes[&p.field];
                let height = (p.size * scale).round() as u32;
                let font = *self.fonts.entry(height).or_insert_with(|| {
                    CreateFontW(
                        -(height as i32), 0, 0, 0, 400, 0, 0, 0,
                        DEFAULT_CHARSET.0 as u32, 0, 0, CLEARTYPE_QUALITY.0 as u32, 0, w!("Vazirmatn"),
                    )
                });
                if SendMessageW(hwnd, WM_GETFONT, WPARAM(0), LPARAM(0)).0 != font.0 as isize {
                    SendMessageW(hwnd, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
                }
                if new || stale.contains(&p.field) {
                    self.write(p.field, &value(p.field));
                }
                let px = |v: f32| (v * scale).round() as i32;
                let _ = MoveWindow(hwnd, px(p.rect.x), px(p.rect.y), px(p.rect.w), px(p.rect.h), true);
                let _ = ShowWindow(hwnd, SW_SHOWNA);
            }
            stale.retain(|f| !placed.iter().any(|p| p.field == *f));
        }
    }
}
