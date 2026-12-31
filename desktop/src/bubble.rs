//! The floating microphone: always on top and never takes the focus from the box being typed in.
//! It is drawn again only when it changes, so an idle one uses no processor.

use crate::app::App;
use crate::gfx::{rgb, Color, Gfx, Painter, Rect, WHITE};
use crate::layer::Layer;
use crate::ui::icon;
use std::path::PathBuf;
use windows::core::{w, Result};
use windows::Win32::Foundation::{COLORREF, HWND, POINT, RECT, SIZE};
use windows::Win32::Graphics::Gdi::*;
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::HiDpi::GetDpiForWindow;
use windows::Win32::UI::Input::KeyboardAndMouse::{ReleaseCapture, SetCapture};
use windows::Win32::UI::WindowsAndMessaging::*;

/// The width of the window and of the microphone's square, in DIPs at size 100%.
const SIDE: f32 = 80.0;
/// The strip above the microphone with the PC sound switch.
const TOP: f32 = 46.0;

/// What a click landed on.
pub enum Click {
    Mic,
    Sound,
}

/// Everything the picture depends on.
#[derive(PartialEq)]
struct Look {
    side: i32,
    alpha: u8,
    accent: String,
    recording: bool,
    sound: bool,
    level: u8,
    /// Animation step while recording.
    frame: u32,
}

pub struct Bubble {
    pub hwnd: HWND,
    spot: PathBuf,
    layer: Option<Layer>,
    shown: Option<Look>,
    /// Where the button went down: the cursor and the window.
    grab: Option<(POINT, POINT)>,
    dragged: bool,
}

fn cursor() -> POINT {
    let mut at = POINT::default();
    // Safety: the call fills the point.
    unsafe {
        let _ = GetCursorPos(&mut at);
    }
    at
}

fn frame_of(hwnd: HWND) -> RECT {
    let mut r = RECT::default();
    // Safety: a live window.
    unsafe {
        let _ = GetWindowRect(hwnd, &mut r);
    }
    r
}

/// The free area of the screen nearest the window.
fn work_area(hwnd: HWND) -> RECT {
    let mut info = MONITORINFO { cbSize: std::mem::size_of::<MONITORINFO>() as u32, ..Default::default() };
    // Safety: the struct is sized as the call is told.
    unsafe {
        let _ = GetMonitorInfoW(MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST), &mut info);
    }
    info.rcWork
}

fn place(hwnd: HWND, x: i32, y: i32) {
    // Safety: a live window.
    unsafe {
        let _ = SetWindowPos(hwnd, HWND_TOPMOST, x, y, 0, 0, SWP_NOSIZE | SWP_NOACTIVATE);
    }
}

impl Bubble {
    pub fn new(procedure: WNDPROC, spot: PathBuf) -> Result<Bubble> {
        // Safety: registers a class and makes a top-level window on this thread.
        let hwnd = unsafe {
            let instance = GetModuleHandleW(None)?;
            let class = WNDCLASSW {
                lpfnWndProc: procedure,
                hInstance: instance.into(),
                lpszClassName: w!("VoxLyMic"),
                hCursor: LoadCursorW(None, IDC_HAND)?,
                ..Default::default()
            };
            RegisterClassW(&class);
            CreateWindowExW(
                WS_EX_LAYERED | WS_EX_TOPMOST | WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW,
                class.lpszClassName,
                w!("VoxLy microphone"),
                WS_POPUP,
                0, 0, 0, 0,
                None, None, instance, None,
            )?
        };
        let saved = std::fs::read_to_string(&spot).ok().and_then(|t| {
            let (x, y) = t.trim().split_once(',')?;
            Some((x.parse().ok()?, y.parse().ok()?))
        });
        // The first time: the right edge, a third of the way down.
        let (x, y) = saved.unwrap_or_else(|| {
            let area = work_area(hwnd);
            (area.right - 110, area.top + (area.bottom - area.top) / 3)
        });
        place(hwnd, x, y);
        // A screen may have gone since the spot was saved.
        let area = work_area(hwnd);
        place(hwnd, x.clamp(area.left, (area.right - 80).max(area.left)), y.clamp(area.top, (area.bottom - 126).max(area.top)));
        Ok(Bubble { hwnd, spot, layer: None, shown: None, grab: None, dragged: false })
    }

    /// Shows, hides or redraws the window to match the app.
    pub fn sync(&mut self, app: &App, gfx: &Gfx) {
        let s = &app.settings;
        let recording = app.typing.active();
        if !(s.typing_on && (recording || s.always_bubble || app.typing.caret)) {
            if self.shown.take().is_some() {
                // Safety: a live window.
                unsafe {
                    let _ = ShowWindow(self.hwnd, SW_HIDE);
                }
            }
            return;
        }
        // Safety: a live window.
        let dpi = unsafe { GetDpiForWindow(self.hwnd) } as f32 / 96.0;
        let frame = app.recording.as_ref().filter(|_| recording && s.motion).map_or(0, |r| (r.started.elapsed().as_millis() / 50) as u32);
        let look = Look {
            side: (SIDE * s.bubble_scale * dpi).round() as i32,
            alpha: (s.bubble_alpha.clamp(0.1, 1.0) * 255.0) as u8,
            accent: s.accent.clone(),
            recording,
            sound: s.system_sound,
            level: if recording { (app.level * 20.0) as u8 } else { 0 },
            frame,
        };
        if self.shown.as_ref() == Some(&look) {
            return;
        }
        let tall = (look.side as f32 * (SIDE + TOP) / SIDE).round() as i32;
        if self.layer.as_ref().is_none_or(|l| l.width != look.side) {
            self.layer = Layer::new(look.side, tall).ok();
        }
        let Some(layer) = &self.layer else { return };
        let (main, second, end) = if recording {
            (rgb(0xFF4D6D), rgb(0xFFB454), rgb(0xB5179E))
        } else {
            (app.theme.main, app.theme.second, app.theme.end)
        };
        let voice = look.level as f32 / 20.0;
        let time = look.frame as f32 / 20.0;
        let (theme, sound) = (app.theme, look.sound);
        let paint = |p: &Painter| {
            sound_switch(p, theme.main, theme.second, theme.end, sound);
            orb(p, main, second, end, recording, voice, time);
        };
        if layer.draw(gfx, SIDE, paint).is_err() {
            return;
        }
        let size = SIZE { cx: look.side, cy: tall };
        let from = POINT::default();
        let blend = BLENDFUNCTION {
            BlendOp: AC_SRC_OVER as u8,
            BlendFlags: 0,
            SourceConstantAlpha: look.alpha,
            AlphaFormat: AC_SRC_ALPHA as u8,
        };
        // Safety: a live layered window and a bitmap of `size`.
        unsafe {
            let _ = UpdateLayeredWindow(self.hwnd, None, None, Some(&size), layer.dc, Some(&from), COLORREF(0), Some(&blend), ULW_ALPHA);
            let _ = ShowWindow(self.hwnd, SW_SHOWNA);
        }
        self.shown = Some(look);
    }

    pub fn press(&mut self) {
        let r = frame_of(self.hwnd);
        self.grab = Some((cursor(), POINT { x: r.left, y: r.top }));
        self.dragged = false;
        // Safety: a live window.
        unsafe {
            SetCapture(self.hwnd);
        }
    }

    pub fn drag(&mut self) {
        let Some((down, window)) = self.grab else { return };
        let now = cursor();
        let (dx, dy) = (now.x - down.x, now.y - down.y);
        if self.dragged || dx.abs() > 4 || dy.abs() > 4 {
            self.dragged = true;
            place(self.hwnd, window.x + dx, window.y + dy);
        }
    }

    /// Lets go; says what was clicked, unless it was a drag.
    pub fn release(&mut self, snap: bool) -> Option<Click> {
        let (down, window) = self.grab.take()?;
        // Safety: releases this thread's capture.
        unsafe {
            let _ = ReleaseCapture();
        }
        if !self.dragged {
            let r = frame_of(self.hwnd);
            let strip = (r.right - r.left) as f32 * TOP / SIDE;
            return Some(if ((down.y - window.y) as f32) < strip { Click::Sound } else { Click::Mic });
        }
        let (r, area) = (frame_of(self.hwnd), work_area(self.hwnd));
        let width = r.right - r.left;
        let mut x = r.left.clamp(area.left, (area.right - width).max(area.left));
        if snap {
            x = if x + width / 2 < (area.left + area.right) / 2 { area.left } else { area.right - width };
        }
        let y = r.top.clamp(area.top, (area.bottom - (r.bottom - r.top)).max(area.top));
        place(self.hwnd, x, y);
        let _ = std::fs::write(&self.spot, format!("{x},{y}"));
        None
    }
}

/// The Android switch above the microphone: sound bars in a frame, crossed out when off.
fn sound_switch(p: &Painter, main: Color, second: Color, end: Color, on: bool) {
    let (x, y) = (SIDE / 2.0, TOP - 21.0);
    let (from, to) = if on { (main, end) } else { (rgb(0x2A2F55), rgb(0x0B0E26)) };
    p.gradient(Rect::new(x - 16.0, y - 16.0, 32.0, 32.0), 16.0, from, to);
    p.ring(x, y, 17.0, 2.0, second);
    p.stroke(Rect::new(x - 6.0, y - 9.0, 12.0, 18.0), 2.5, 1.5, WHITE);
    for (i, tall) in [(-1.0, 2.5), (0.0, 4.5), (1.0, 2.5)] {
        p.fill(Rect::new(x + i * 3.0 - 0.8, y - tall, 1.6, tall * 2.0), 1.0, WHITE);
    }
    if !on {
        p.line((x - 9.0, y + 9.0), (x + 9.0, y - 9.0), 2.0, WHITE);
    }
}

/// The Android orb on an 80 by 80 canvas below the strip; listening it sends out rings and shows the voice.
fn orb(p: &Painter, main: Color, second: Color, end: Color, recording: bool, voice: f32, time: f32) {
    let c = SIDE / 2.0;
    let cy = TOP + c;
    for (radius, alpha) in [(39.0, 0.08), (34.0, 0.12), (29.0, 0.16)] {
        p.circle(c, cy, radius + 2.0 * voice, main.alpha(alpha));
    }
    if recording {
        for i in 0..3 {
            let part = (time * 0.7 + i as f32 / 3.0).fract();
            p.ring(c, cy, 26.0 + 13.0 * part, 1.5, second.alpha(0.75 * (1.0 - part)));
        }
    }
    let core = 24.0 + if recording { 3.0 * voice } else { 0.0 };
    p.gradient(Rect::new(c - core, cy - core, core * 2.0, core * 2.0), core, main, end);
    p.fill(Rect::new(c - core * 0.62, cy - core * 0.86, core * 1.24, core * 0.68), core * 0.34, WHITE.alpha(0.18));
    p.ring(c, cy, core + 1.5, 2.5, second);
    if recording {
        for i in -2i32..=2 {
            let wave = 0.5 + 0.5 * (time * 9.0 + i as f32 * 1.3).sin();
            let tall = 2.5 + (2.0 + 9.0 * voice) * wave * (1.0 - 0.18 * i.abs() as f32);
            p.fill(Rect::new(c + i as f32 * 6.0 - 1.8, cy - tall, 3.6, tall * 2.0), 2.0, WHITE);
        }
    } else {
        p.icon(icon::MIC, Rect::new(c - 16.0, cy - 16.0, 32.0, 32.0), 24.0, WHITE);
    }
}
