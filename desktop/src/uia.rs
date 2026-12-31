//! Asks UI Automation whether the focused thing takes text. Browsers, Store apps, the terminal and
//! most modern apps draw their own cursor, so the classic Windows one says nothing about them.
//! It runs on its own thread: a hung app must not freeze VoxLy.

use std::sync::mpsc::{sync_channel, SyncSender};
use std::sync::{Mutex, OnceLock};
use windows::Win32::System::Com::{CoCreateInstance, CoInitializeEx, CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED};
use windows::Win32::UI::Accessibility::*;
use windows::Win32::UI::WindowsAndMessaging::GetForegroundWindow;

#[derive(Clone, Copy, Default)]
pub struct Field {
    pub editable: bool,
    pub password: bool,
}

/// The window last looked at and what was focused in it.
static SEEN: Mutex<(isize, Field)> = Mutex::new((0, Field { editable: false, password: false }));

/// What is known about the focused thing in `window`; asks for a fresh look for the next call.
pub fn field(window: isize) -> Field {
    static ASK: OnceLock<SyncSender<()>> = OnceLock::new();
    let ask = ASK.get_or_init(|| {
        let (send, requests) = sync_channel::<()>(1);
        std::thread::spawn(move || {
            // Safety: COM is set up and used on this thread only.
            let automation: windows::core::Result<IUIAutomation> = unsafe {
                let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
                CoCreateInstance(&CUIAutomation, None, CLSCTX_INPROC_SERVER)
            };
            let Ok(automation) = automation else { return };
            for () in requests {
                // Safety: no arguments.
                let window = unsafe { GetForegroundWindow().0 as isize };
                let field = look(&automation).unwrap_or_default();
                if let Ok(mut seen) = SEEN.lock() {
                    *seen = (window, field);
                }
            }
        });
        send
    });
    let _ = ask.try_send(()); // one request waiting is enough
    SEEN.lock().ok().filter(|s| s.0 == window).map_or_else(Field::default, |s| s.1)
}

fn look(automation: &IUIAutomation) -> windows::core::Result<Field> {
    // Safety: calls on live COM objects.
    unsafe {
        let element = automation.GetFocusedElement()?;
        if element.CurrentIsPassword()?.as_bool() {
            return Ok(Field { editable: false, password: true });
        }
        let kind = element.CurrentControlType()?;
        let read_only = element
            .GetCurrentPatternAs::<IUIAutomationValuePattern>(UIA_ValuePatternId)
            .and_then(|v| v.CurrentIsReadOnly())
            .ok()
            .map(|r| r.as_bool());
        let editable = if kind == UIA_EditControlTypeId {
            read_only != Some(true)
        } else if element.GetCurrentPatternAs::<IUIAutomationTextPattern>(UIA_TextPatternId).is_ok() {
            // A web page is a read-only document; a word processor or a terminal says nothing.
            match read_only {
                Some(read_only) => !read_only,
                None => kind == UIA_DocumentControlTypeId || has_caret(&element),
            }
        } else {
            false
        };
        Ok(Field { editable, password: false })
    }
}

fn has_caret(element: &IUIAutomationElement) -> bool {
    // Safety: calls on live COM objects; `active` is filled by the call.
    unsafe {
        let mut active = Default::default();
        element
            .GetCurrentPatternAs::<IUIAutomationTextPattern2>(UIA_TextPattern2Id)
            .and_then(|p| p.GetCaretRange(&mut active))
            .is_ok()
            && active.as_bool()
    }
}
