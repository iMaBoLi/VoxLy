#![windows_subsystem = "windows"]

mod app;
mod apps;
mod bubble;
mod catalog;
mod edits;
mod engine;
mod gfx;
mod icons;
mod keys;
mod layer;
mod loopback;
mod prefs;
mod screens;
mod settings;
mod store;
mod text;
mod tray;
mod typing;
mod ui;
mod uia;
mod win;

use app::{App, Post};
use bubble::{Bubble, Click};
use edits::{Edits, Field};
use gfx::{Gfx, Painter, Rect};
use std::cell::RefCell;
use windows::core::{w, Interface, Result};
use windows::Win32::Foundation::{GetLastError, ERROR_ALREADY_EXISTS, HWND, LPARAM, LRESULT, RECT, WPARAM};
use windows::Win32::System::Threading::CreateMutexW;
use windows::Win32::Graphics::Direct2D::Common::D2D_SIZE_U;
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::Gdi::{AddFontMemResourceEx, BeginPaint, EndPaint, InvalidateRect, HDC, PAINTSTRUCT};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::HiDpi::{GetDpiForWindow, SetProcessDpiAwarenessContext, DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2};
use windows::Win32::UI::Input::KeyboardAndMouse::{
    RegisterHotKey, ReleaseCapture, SetCapture, SetFocus, MOD_ALT, MOD_CONTROL, MOD_NOREPEAT, VK_ESCAPE, VK_SPACE,
};
use windows::Win32::UI::WindowsAndMessaging::*;

/// Everything owned by the window's thread.
struct Ui {
    app: App,
    gfx: Gfx,
    target: Option<ID2D1HwndRenderTarget>,
    edits: Edits,
    ticking: bool,
    watching: bool,
    bubble: Option<Bubble>,
    icon: HICON,
    /// Explorer sends this after a restart, when the icon has to be added again.
    taskbar: u32,
}

thread_local! {
    static UI: RefCell<Option<Ui>> = const { RefCell::new(None) };
}

/// Runs `f` unless the app is already busy (Windows sends some messages from inside our own calls).
fn with<T>(f: impl FnOnce(&mut Ui) -> T) -> Option<T> {
    UI.with(|ui| ui.try_borrow_mut().ok().and_then(|mut ui| ui.as_mut().map(f)))
}

fn scale(hwnd: HWND) -> f32 {
    // Safety: a live window.
    unsafe { GetDpiForWindow(hwnd) as f32 / 96.0 }
}

impl Ui {
    fn redraw(&self) {
        // Safety: a live window.
        unsafe {
            let _ = InvalidateRect(self.app.hwnd, None, false);
        }
    }

    /// Looks at the app in front; only what changes the window draws it again.
    fn watch(&mut self) {
        self.app.typing.practicing = self.edits.focused(Field::Practice);
        let before = (self.app.recording.is_some(), self.app.typing_status.clone());
        self.app.watch();
        if before != (self.app.recording.is_some(), self.app.typing_status.clone()) {
            self.redraw();
        }
    }

    /// Timers run only while needed, so an idle window uses no processor.
    fn clock(&mut self) {
        if let Some(bubble) = &mut self.bubble {
            bubble.sync(&self.app, &self.gfx);
        }
        // A hidden window is never painted, so an old message is dropped here.
        if self.app.toast.as_ref().is_some_and(|t| t.1.elapsed().as_secs_f32() >= 3.0) {
            self.app.toast = None;
        }
        let wanted = self.app.animating();
        if wanted != self.ticking {
            self.ticking = wanted;
            // Safety: a live window.
            unsafe {
                if wanted {
                    SetTimer(self.app.hwnd, 1, 50, None);
                } else {
                    let _ = KillTimer(self.app.hwnd, 1);
                }
            }
        }
        let wanted = self.app.settings.typing_on || self.app.typing.waiting();
        if wanted != self.watching {
            self.watching = wanted;
            // Safety: a live window.
            unsafe {
                if wanted {
                    SetTimer(self.app.hwnd, 2, 150, None);
                } else {
                    let _ = KillTimer(self.app.hwnd, 2);
                }
            }
        }
    }

    fn paint(&mut self) -> Result<()> {
        let hwnd = self.app.hwnd;
        let mut client = RECT::default();
        // Safety: a live window.
        unsafe { GetClientRect(hwnd, &mut client)? };
        let size = D2D_SIZE_U { width: client.right as u32, height: client.bottom as u32 };
        if size.width == 0 || size.height == 0 {
            return Ok(());
        }
        let scale = scale(hwnd);
        if self.target.is_none() {
            let properties = D2D1_HWND_RENDER_TARGET_PROPERTIES { hwnd, pixelSize: size, ..Default::default() };
            // Safety: valid window and size.
            let target = unsafe { self.gfx.d2d.CreateHwndRenderTarget(&Default::default(), &properties)? };
            self.target = Some(target);
        }
        let Some(target) = self.target.clone() else { return Ok(()) };
        let rt: ID2D1RenderTarget = target.cast()?;
        let again;
        // Safety: drawing happens between BeginDraw and EndDraw.
        let (boxes, result) = unsafe {
            let _ = target.Resize(&size);
            rt.SetDpi(96.0 * scale, 96.0 * scale);
            rt.BeginDraw();
            let mut frame = ui::Frame {
                p: Painter { rt: &rt, gfx: &self.gfx },
                t: self.app.theme,
                w: size.width as f32 / scale,
                h: size.height as f32 / scale,
                view: Rect::default(),
                hits: Vec::new(),
                slides: Vec::new(),
                boxes: Vec::new(),
                again: false,
            };
            ui::draw(&mut self.app, &mut frame);
            let ui::Frame { hits, slides, boxes, again: more, .. } = frame;
            again = more;
            self.app.hits = hits;
            self.app.slides = slides;
            (boxes, rt.EndDraw(None, None))
        };
        if result.is_err() {
            self.target = None; // the device was lost: build it again next time
        }
        let app = &mut self.app;
        let (text, search, practice, s) = (&app.text, &app.search, &app.practice, &app.settings);
        self.edits.sync(hwnd, &boxes, scale, &mut app.stale, |field| match field {
            Field::Message => text.clone(),
            Field::SendPhrase => s.send_phrase.clone(),
            Field::Hotwords => s.hotwords.clone(),
            Field::Replacements => s.replacements.clone(),
            Field::Search => search.clone(),
            Field::Practice => practice.clone(),
        });
        if again {
            // Safety: a live window.
            unsafe {
                let _ = PostMessageW(hwnd, WM_APP, WPARAM(0), LPARAM(0));
            }
        }
        Ok(())
    }

    fn typed(&mut self, field: Field) {
        let value = self.edits.read(field);
        self.edits.direct(field);
        let app = &mut self.app;
        match field {
            Field::Message => app.text = value,
            Field::SendPhrase => app.update(|s| s.send_phrase = value),
            Field::Hotwords => app.update(|s| s.hotwords = value),
            Field::Replacements => app.update(|s| s.replacements = value),
            Field::Search => app.search = value,
            Field::Practice => app.practice = value,
        }
        self.redraw();
    }

    fn slide(&mut self, x: f32) {
        if let Some(slide) = self.app.dragging.clone() {
            let part = ((x - slide.track.x) / slide.track.w.max(1.0)).clamp(0.0, 1.0);
            let value = slide.min + part * (slide.max - slide.min);
            let value = (value / slide.step).round() * slide.step;
            self.app.update(|s| (slide.set)(s, value));
            self.redraw();
        }
    }

    fn press(&mut self, x: f32, y: f32) {
        if let Some(slide) = self.app.slides.iter().find(|s| s.track.inset(-14.0, -14.0).contains(x, y)) {
            self.app.dragging = Some(slide.clone());
            // Safety: a live window.
            unsafe {
                SetCapture(self.app.hwnd);
            }
            return self.slide(x);
        }
        let hit = self.app.hits.iter().rev().find(|h| h.0.contains(x, y)).map(|h| h.1.clone());
        if let Some(act) = hit {
            act(&mut self.app);
            self.redraw();
        }
    }

    fn wheel(&mut self, notches: f32) {
        let app = &mut self.app;
        let most = (app.content_height - app.view_height).max(0.0);
        let at = app.scroll.entry(app.screen).or_default();
        *at = (*at - notches * 60.0).clamp(0.0, most);
        self.redraw();
    }
}

/// The floating microphone's window.
unsafe extern "system" fn mic_procedure(hwnd: HWND, message: u32, wparam: WPARAM, lparam: LPARAM) -> LRESULT {
    match message {
        WM_MOUSEACTIVATE => return LRESULT(MA_NOACTIVATE as isize),
        WM_LBUTTONDOWN => {
            with(|ui| ui.bubble.as_mut().map(Bubble::press));
        }
        WM_MOUSEMOVE => {
            with(|ui| ui.bubble.as_mut().map(Bubble::drag));
        }
        WM_LBUTTONUP => {
            with(|ui| {
                let snap = ui.app.settings.snap_to_edge;
                match ui.bubble.as_mut().and_then(|b| b.release(snap)) {
                    Some(Click::Mic) => {
                        ui.app.typing.practicing = ui.edits.focused(Field::Practice);
                        ui.app.toggle_typing();
                    }
                    Some(Click::Sound) => ui.app.update(|s| s.system_sound = !s.system_sound),
                    None => return,
                }
                ui.redraw();
                ui.clock();
            });
        }
        _ => return DefWindowProcW(hwnd, message, wparam, lparam),
    }
    LRESULT(0)
}

/// Dialogs run their own message loop, so they start only after the app is released.
fn run_deferred() {
    for job in with(|ui| std::mem::take(&mut ui.app.deferred)).unwrap_or_default() {
        job();
    }
}

unsafe extern "system" fn procedure(hwnd: HWND, message: u32, wparam: WPARAM, lparam: LPARAM) -> LRESULT {
    let point = || {
        let s = scale(hwnd);
        ((lparam.0 & 0xFFFF) as i16 as f32 / s, ((lparam.0 >> 16) & 0xFFFF) as i16 as f32 / s)
    };
    match message {
        WM_PAINT => {
            let mut paint = PAINTSTRUCT::default();
            BeginPaint(hwnd, &mut paint);
            with(|ui| {
                let _ = ui.paint();
                ui.clock();
            });
            let _ = EndPaint(hwnd, &paint);
        }
        WM_ERASEBKGND => return LRESULT(1),
        WM_SIZE => {
            with(|ui| ui.redraw());
        }
        WM_DPICHANGED => {
            let r = *(lparam.0 as *const RECT);
            let _ = SetWindowPos(hwnd, None, r.left, r.top, r.right - r.left, r.bottom - r.top, SWP_NOZORDER | SWP_NOACTIVATE);
        }
        WM_SETTINGCHANGE => {
            with(|ui| {
                ui.app.update(|_| {});
                ui.redraw();
            });
        }
        WM_APP => {
            with(|ui| {
                while let Ok(msg) = ui.app.inbox.try_recv() {
                    ui.app.receive(msg);
                }
                ui.redraw();
                ui.clock();
            });
        }
        WM_TIMER => {
            with(|ui| {
                if wparam.0 == 2 {
                    ui.watch();
                } else {
                    ui.redraw();
                }
                ui.clock();
            });
        }
        WM_HOTKEY => {
            with(|ui| {
                ui.app.typing.practicing = ui.edits.focused(Field::Practice);
                ui.app.toggle_typing();
                ui.redraw();
                ui.clock();
            });
        }
        WM_LBUTTONDOWN => {
            let (x, y) = point();
            let _ = SetFocus(hwnd);
            with(|ui| {
                ui.press(x, y);
                ui.clock();
            });
            run_deferred();
        }
        WM_MOUSEMOVE => {
            let (x, _) = point();
            with(|ui| ui.slide(x));
        }
        WM_LBUTTONUP => {
            with(|ui| ui.app.dragging = None);
            let _ = ReleaseCapture();
        }
        WM_MOUSEWHEEL => {
            let notches = ((wparam.0 >> 16) & 0xFFFF) as i16 as f32 / 120.0;
            with(|ui| ui.wheel(notches));
        }
        WM_COMMAND => {
            if ((wparam.0 >> 16) & 0xFFFF) as u32 == EN_CHANGE {
                with(|ui| {
                    if let Some(field) = ui.edits.field_of(HWND(lparam.0 as *mut _)) {
                        ui.typed(field);
                    }
                });
            }
        }
        WM_CTLCOLOREDIT => return edits::color(HDC(wparam.0 as *mut _)),
        WM_KEYDOWN if wparam.0 == VK_ESCAPE.0 as usize => {
            with(|ui| {
                ui.app.go(app::Screen::Home);
                ui.redraw();
            });
        }
        WM_GETMINMAXINFO => {
            let info = &mut *(lparam.0 as *mut MINMAXINFO);
            let s = scale(hwnd);
            info.ptMinTrackSize.x = (400.0 * s) as i32;
            info.ptMinTrackSize.y = (560.0 * s) as i32;
        }
        // With typing in other apps on, closing only hides: the icon next to the clock keeps VoxLy.
        WM_CLOSE => {
            if with(|ui| ui.app.settings.typing_on) == Some(true) {
                let _ = ShowWindow(hwnd, SW_HIDE);
            } else {
                let _ = DestroyWindow(hwnd);
            }
        }
        tray::CLICK => tray::clicked(hwnd, lparam.0 as u32),
        tray::SHOW => tray::show_window(hwnd),
        WM_DESTROY => {
            tray::remove(hwnd);
            PostQuitMessage(0);
        }
        _ => {
            if let Some(Some(icon)) = with(|ui| (ui.taskbar == message).then_some(ui.icon)) {
                tray::add(hwnd, icon);
            }
            return DefWindowProcW(hwnd, message, wparam, lparam);
        }
    }
    LRESULT(0)
}

fn main() -> Result<()> {
    // Safety: plain Win32 setup on the only window thread.
    unsafe {
        let _ = SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
        // The same font for the Windows text boxes.
        let font = include_bytes!("../../app/src/main/res/font/vazirmatn.ttf");
        let count = 0u32;
        AddFontMemResourceEx(font.as_ptr().cast(), font.len() as u32, None, &count);

        // One VoxLy at a time: a second start only brings up the first one's window.
        let _only = CreateMutexW(None, false, w!("VoxLy.single"))?;
        if GetLastError() == ERROR_ALREADY_EXISTS {
            if let Ok(first) = FindWindowW(w!("VoxLy"), None) {
                let _ = PostMessageW(first, tray::SHOW, WPARAM(0), LPARAM(0));
            }
            return Ok(());
        }

        let gfx = Gfx::new()?;
        let icon = tray::mark()?;
        let instance = GetModuleHandleW(None)?;
        let class = WNDCLASSW {
            lpfnWndProc: Some(procedure),
            hInstance: instance.into(),
            lpszClassName: w!("VoxLy"),
            hCursor: LoadCursorW(None, IDC_ARROW)?,
            hIcon: icon,
            ..Default::default()
        };
        RegisterClassW(&class);
        let hwnd = CreateWindowExW(
            WINDOW_EX_STYLE(0),
            class.lpszClassName,
            w!("VoxLy"),
            WS_OVERLAPPEDWINDOW | WS_CLIPCHILDREN,
            CW_USEDEFAULT, CW_USEDEFAULT, 0, 0,
            None, None, instance, None,
        )?;

        // The phone's shape, no taller than the screen.
        let s = scale(hwnd);
        let tall = (GetSystemMetrics(SM_CYFULLSCREEN) - 40).min((860.0 * s) as i32);
        SetWindowPos(hwnd, None, 0, 0, (440.0 * s) as i32, tall, SWP_NOMOVE | SWP_NOZORDER)?;

        let (send, inbox) = std::sync::mpsc::channel();
        let app = App::new(hwnd, Post { send, hwnd: hwnd.0 as isize }, inbox);
        win::dark_title(hwnd, app.theme.dark);
        UI.with(|ui| *ui.borrow_mut() = Some(Ui { app, gfx, target: None, edits: Edits::default(), ticking: false, watching: false, bubble: None, icon, taskbar: RegisterWindowMessageW(w!("TaskbarCreated")) }));
        tray::add(hwnd, icon);
        with(|ui| {
            ui.bubble = Bubble::new(Some(mic_procedure), ui.app.dir.join("bubble.txt")).ok();
        });
        if RegisterHotKey(hwnd, 1, MOD_CONTROL | MOD_ALT | MOD_NOREPEAT, VK_SPACE.0 as u32).is_err() {
            with(|ui| ui.app.typing_status = "Another app already uses Ctrl+Alt+Space".into());
        }
        // Started by Windows: only the icon next to the clock.
        if std::env::args().any(|a| a == win::HIDDEN) {
            with(|ui| ui.clock());
        } else {
            let _ = ShowWindow(hwnd, SW_SHOW);
        }

        let mut message = MSG::default();
        while GetMessageW(&mut message, None, 0, 0).as_bool() {
            // Esc goes back even while a text box has the focus.
            if message.message == WM_KEYDOWN && message.wParam.0 == VK_ESCAPE.0 as usize {
                message.hwnd = hwnd;
            }
            let _ = TranslateMessage(&message);
            DispatchMessageW(&message);
        }
    }
    Ok(())
}
