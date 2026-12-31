//! An off-screen picture with transparency, for the floating microphone and the icon.

use crate::gfx::{Gfx, Painter};
use windows::core::{Interface, Result};
use windows::Win32::Foundation::RECT;
use windows::Win32::Graphics::Direct2D::Common::*;
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::Dxgi::Common::DXGI_FORMAT_B8G8R8A8_UNORM;
use windows::Win32::Graphics::Gdi::*;

/// A 32-bit bitmap selected into its own device context.
pub struct Layer {
    pub dc: HDC,
    pub bitmap: HBITMAP,
    pub width: i32,
    pub height: i32,
    before: HGDIOBJ,
}

impl Layer {
    pub fn new(width: i32, height: i32) -> Result<Layer> {
        let info = BITMAPINFO {
            bmiHeader: BITMAPINFOHEADER {
                biSize: std::mem::size_of::<BITMAPINFOHEADER>() as u32,
                biWidth: width,
                biHeight: -height,
                biPlanes: 1,
                biBitCount: 32,
                ..Default::default()
            },
            ..Default::default()
        };
        // Safety: a valid header; the objects are freed in `drop`.
        unsafe {
            let dc = CreateCompatibleDC(None);
            let mut bits = std::ptr::null_mut();
            match CreateDIBSection(dc, &info, DIB_RGB_COLORS, &mut bits, None, 0) {
                Ok(bitmap) => Ok(Layer { dc, bitmap, width, height, before: SelectObject(dc, bitmap) }),
                Err(e) => {
                    let _ = DeleteDC(dc);
                    Err(e)
                }
            }
        }
    }

    /// Clears the picture and draws on it; `units` is the width the drawing code counts in.
    pub fn draw(&self, gfx: &Gfx, units: f32, paint: impl FnOnce(&Painter)) -> Result<()> {
        let properties = D2D1_RENDER_TARGET_PROPERTIES {
            pixelFormat: D2D1_PIXEL_FORMAT { format: DXGI_FORMAT_B8G8R8A8_UNORM, alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED },
            ..Default::default()
        };
        let all = RECT { left: 0, top: 0, right: self.width, bottom: self.height };
        // Safety: drawing happens between BeginDraw and EndDraw on a bound device context.
        unsafe {
            let target = gfx.d2d.CreateDCRenderTarget(&properties)?;
            target.BindDC(self.dc, &all)?;
            let rt: ID2D1RenderTarget = target.cast()?;
            let dpi = 96.0 * self.width as f32 / units;
            rt.SetDpi(dpi, dpi);
            // ClearType needs an opaque background.
            rt.SetTextAntialiasMode(D2D1_TEXT_ANTIALIAS_MODE_GRAYSCALE);
            rt.BeginDraw();
            rt.Clear(None);
            paint(&Painter { rt: &rt, gfx });
            rt.EndDraw(None, None)
        }
    }
}

impl Drop for Layer {
    fn drop(&mut self) {
        // Safety: objects made in `new`.
        unsafe {
            SelectObject(self.dc, self.before);
            let _ = DeleteObject(self.bitmap);
            let _ = DeleteDC(self.dc);
        }
    }
}
