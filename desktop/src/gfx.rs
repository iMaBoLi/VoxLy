//! Direct2D and DirectWrite drawing, the Vazirmatn font and the colours of the Android app.

use windows::core::{Interface, Result, HSTRING, PCWSTR};
use windows::Win32::Graphics::Direct2D::Common::*;
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::DirectWrite::*;

static FONT: &[u8] = include_bytes!("../../app/src/main/res/font/vazirmatn.ttf");

/// 0xRRGGBB
#[derive(Clone, Copy, PartialEq)]
pub struct Color(pub u32, pub f32);

pub const fn rgb(value: u32) -> Color {
    Color(value, 1.0)
}

impl Color {
    pub fn alpha(self, a: f32) -> Color {
        Color(self.0, self.1 * a)
    }

    pub fn mix(self, other: Color, t: f32) -> Color {
        let part = |shift: u32| {
            let (a, b) = (((self.0 >> shift) & 255) as f32, ((other.0 >> shift) & 255) as f32);
            ((a + (b - a) * t) as u32) << shift
        };
        Color(part(16) | part(8) | part(0), self.1 + (other.1 - self.1) * t)
    }

    fn d2d(self) -> D2D1_COLOR_F {
        D2D1_COLOR_F {
            r: ((self.0 >> 16) & 255) as f32 / 255.0,
            g: ((self.0 >> 8) & 255) as f32 / 255.0,
            b: (self.0 & 255) as f32 / 255.0,
            a: self.1,
        }
    }
}

pub const WHITE: Color = rgb(0xFFFFFF);
pub const NEON: [Color; 3] = [rgb(0x4FE3F5), rgb(0x9D91FF), rgb(0xFF6B7A)];
pub const RED: Color = rgb(0xFF5A5F);
/// The dark island at the top, the same in every theme.
pub const INK: Color = rgb(0x0B0D1C);

#[derive(Clone, Copy)]
pub struct Theme {
    pub dark: bool,
    pub primary: Color,
    pub bg: Color,
    pub text: Color,
    pub card: Color,
    pub high: Color,
    pub muted: Color,
    pub outline: Color,
    pub line: Color,
    pub main: Color,
    pub second: Color,
    pub start: Color,
    pub end: Color,
}

pub const ACCENTS: [(&str, &str, [u32; 4]); 5] = [
    ("violet", "Violet", [0x7C6CFF, 0x35D0E5, 0x6A5AF0, 0xC24BB4]),
    ("ocean", "Ocean", [0x2F80ED, 0x2EE6C5, 0x1F5FD0, 0x1794B8]),
    ("sunset", "Sunset", [0xE8618C, 0xFFB454, 0xD6456F, 0xD97A24]),
    ("forest", "Forest", [0x1FA971, 0xA8E05F, 0x147A5C, 0x4E8F2A]),
    ("gold", "Gold", [0xC89B2B, 0xFFE08A, 0x9C7416, 0xB45A2A]),
];

impl Theme {
    /// `system_dark` decides the "system" theme.
    pub fn new(theme: &str, accent: &str, system_dark: bool) -> Theme {
        let dark = match theme {
            "light" => false,
            "dark" | "black" => true,
            _ => system_dark,
        };
        let [main, second, start, end] = ACCENTS.iter().find(|a| a.0 == accent).unwrap_or(&ACCENTS[0]).2;
        let pick = |light: u32, night: u32| rgb(if dark { night } else { light });
        let mut t = Theme {
            dark,
            primary: pick(0x5B4BE0, 0x9D91FF),
            bg: pick(0xF4F6FB, 0x0D1230),
            text: pick(0x111A33, 0xEAEDF8),
            card: pick(0xFFFFFF, 0x192444),
            high: pick(0xE8EBF5, 0x29365F),
            muted: pick(0x4A5472, 0xB0B9D6),
            outline: pick(0x8E97B3, 0x6F7AA0),
            line: pick(0xD5DAEA, 0x313D66),
            main: rgb(main),
            second: rgb(second),
            start: rgb(start),
            end: rgb(end),
        };
        if theme == "black" {
            (t.bg, t.card, t.high) = (rgb(0x000000), rgb(0x0C0C10), rgb(0x22222C));
        }
        t
    }
}

#[derive(Clone, Copy, Default)]
pub struct Rect {
    pub x: f32,
    pub y: f32,
    pub w: f32,
    pub h: f32,
}

impl Rect {
    pub fn new(x: f32, y: f32, w: f32, h: f32) -> Rect {
        Rect { x, y, w, h }
    }
    pub fn right(&self) -> f32 {
        self.x + self.w
    }
    pub fn bottom(&self) -> f32 {
        self.y + self.h
    }
    pub fn contains(&self, x: f32, y: f32) -> bool {
        x >= self.x && x < self.right() && y >= self.y && y < self.bottom()
    }
    pub fn inset(&self, x: f32, y: f32) -> Rect {
        Rect::new(self.x + x, self.y + y, (self.w - 2.0 * x).max(0.0), (self.h - 2.0 * y).max(0.0))
    }
    fn d2d(&self) -> D2D_RECT_F {
        D2D_RECT_F { left: self.x, top: self.y, right: self.right(), bottom: self.bottom() }
    }
}

fn point(x: f32, y: f32) -> D2D_POINT_2F {
    D2D_POINT_2F { x, y }
}

#[derive(Clone, Copy, PartialEq)]
pub enum Align {
    Start,
    Center,
}

#[derive(Clone, Copy)]
pub struct Style {
    pub size: f32,
    pub color: Color,
    pub bold: bool,
    pub align: Align,
    pub wrap: bool,
    /// Line height as a multiple of the size; 0 keeps the font's own.
    pub line: f32,
}

pub const fn style(size: f32, color: Color) -> Style {
    Style { size, color, bold: false, align: Align::Start, wrap: false, line: 0.0 }
}

impl Style {
    pub fn bold(mut self) -> Style {
        self.bold = true;
        self
    }
    pub fn center(mut self) -> Style {
        self.align = Align::Center;
        self
    }
    pub fn wrap(mut self) -> Style {
        self.wrap = true;
        self
    }
}

/// Right-to-left when the first letter is Persian, Arabic or Hebrew.
pub fn rtl(text: &str) -> bool {
    text.chars().find(|c| c.is_alphabetic()).is_some_and(|c| matches!(c, '\u{590}'..='\u{8ff}' | '\u{fb1d}'..='\u{fefc}'))
}

pub struct Gfx {
    pub d2d: ID2D1Factory,
    write: IDWriteFactory5,
    fonts: IDWriteFontCollection1,
}

impl Gfx {
    pub fn new() -> Result<Gfx> {
        // Safety: COM calls with valid arguments; the font bytes are static.
        unsafe {
            let d2d: ID2D1Factory = D2D1CreateFactory(D2D1_FACTORY_TYPE_SINGLE_THREADED, None)?;
            let write: IDWriteFactory5 = DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED)?;
            let loader = write.CreateInMemoryFontFileLoader()?;
            write.RegisterFontFileLoader(&loader)?;
            let file = loader.CreateInMemoryFontFileReference(&write, FONT.as_ptr().cast(), FONT.len() as u32, None)?;
            let builder: IDWriteFontSetBuilder1 = write.CreateFontSetBuilder()?.cast()?;
            builder.AddFontFile(&file)?;
            let fonts = write.CreateFontCollectionFromFontSet(&builder.CreateFontSet()?)?;
            Ok(Gfx { d2d, write, fonts })
        }
    }

    /// Text laid out in a box `width` wide and `height` high.
    pub fn layout(&self, text: &str, s: Style, width: f32, height: f32) -> Result<IDWriteTextLayout> {
        let weight = if s.bold { DWRITE_FONT_WEIGHT_BOLD } else { DWRITE_FONT_WEIGHT_NORMAL };
        let family = HSTRING::from("Vazirmatn");
        let collection: IDWriteFontCollection = self.fonts.cast()?;
        let text: Vec<u16> = text.encode_utf16().collect();
        // Safety: COM calls with valid arguments.
        unsafe {
            let format = self.write.CreateTextFormat(
                &family,
                &collection,
                weight,
                DWRITE_FONT_STYLE_NORMAL,
                DWRITE_FONT_STRETCH_NORMAL,
                s.size,
                PCWSTR(HSTRING::from("en-us").as_ptr()),
            )?;
            format.SetWordWrapping(if s.wrap { DWRITE_WORD_WRAPPING_WRAP } else { DWRITE_WORD_WRAPPING_NO_WRAP })?;
            if !s.wrap {
                let trimming = DWRITE_TRIMMING { granularity: DWRITE_TRIMMING_GRANULARITY_CHARACTER, delimiter: 0, delimiterCount: 0 };
                let sign = self.write.CreateEllipsisTrimmingSign(&format)?;
                format.SetTrimming(&trimming, &sign)?;
            }
            if s.line > 0.0 {
                format.SetLineSpacing(DWRITE_LINE_SPACING_METHOD_UNIFORM, s.size * s.line, s.size * s.line * 0.72)?;
            }
            format.SetTextAlignment(if s.align == Align::Center { DWRITE_TEXT_ALIGNMENT_CENTER } else { DWRITE_TEXT_ALIGNMENT_LEADING })?;
            self.write.CreateTextLayout(&text, &format, width.max(0.0), height.max(0.0))
        }
    }

    /// Width and height the text needs when at most `width` wide.
    pub fn measure(&self, text: &str, s: Style, width: f32) -> (f32, f32) {
        let mut m = DWRITE_TEXT_METRICS::default();
        // Safety: the struct is filled by the call.
        match self.layout(text, s, width, 100_000.0).and_then(|l| unsafe { l.GetMetrics(&mut m) }) {
            Ok(()) => (m.widthIncludingTrailingWhitespace, m.height),
            Err(_) => (0.0, 0.0),
        }
    }
}

/// Draws one frame on a render target. A failed resource only leaves that shape out.
pub struct Painter<'a> {
    pub rt: &'a ID2D1RenderTarget,
    pub gfx: &'a Gfx,
}

impl Painter<'_> {
    pub fn clear(&self, color: Color) {
        // Safety: between BeginDraw and EndDraw.
        unsafe { self.rt.Clear(Some(&color.d2d())) }
    }

    fn solid(&self, color: Color) -> Option<ID2D1SolidColorBrush> {
        // Safety: valid colour.
        unsafe { self.rt.CreateSolidColorBrush(&color.d2d(), None).ok() }
    }

    fn linear(&self, r: Rect, from: Color, to: Color) -> Option<ID2D1LinearGradientBrush> {
        let stops = [
            D2D1_GRADIENT_STOP { position: 0.0, color: from.d2d() },
            D2D1_GRADIENT_STOP { position: 1.0, color: to.d2d() },
        ];
        // Safety: valid stops and points.
        unsafe {
            let stops = self.rt.CreateGradientStopCollection(&stops, D2D1_GAMMA_2_2, D2D1_EXTEND_MODE_CLAMP).ok()?;
            let line = D2D1_LINEAR_GRADIENT_BRUSH_PROPERTIES { startPoint: point(r.x, r.y), endPoint: point(r.right(), r.bottom()) };
            self.rt.CreateLinearGradientBrush(&line, None, &stops).ok()
        }
    }

    fn rounded(r: Rect, radius: f32) -> D2D1_ROUNDED_RECT {
        let radius = radius.min(r.w / 2.0).min(r.h / 2.0);
        D2D1_ROUNDED_RECT { rect: r.d2d(), radiusX: radius, radiusY: radius }
    }

    pub fn fill(&self, r: Rect, radius: f32, color: Color) {
        if let Some(brush) = self.solid(color) {
            // Safety: live brush.
            unsafe { self.rt.FillRoundedRectangle(&Self::rounded(r, radius), &brush) }
        }
    }

    pub fn gradient(&self, r: Rect, radius: f32, from: Color, to: Color) {
        if let Some(brush) = self.linear(r, from, to) {
            // Safety: live brush.
            unsafe { self.rt.FillRoundedRectangle(&Self::rounded(r, radius), &brush) }
        }
    }

    pub fn stroke(&self, r: Rect, radius: f32, width: f32, color: Color) {
        if let Some(brush) = self.solid(color) {
            // Safety: live brush.
            unsafe { self.rt.DrawRoundedRectangle(&Self::rounded(r, radius), &brush, width, None) }
        }
    }

    pub fn line(&self, from: (f32, f32), to: (f32, f32), width: f32, color: Color) {
        if let Some(brush) = self.solid(color) {
            // Safety: live brush.
            unsafe { self.rt.DrawLine(point(from.0, from.1), point(to.0, to.1), &brush, width, None) }
        }
    }

    /// A ring coloured like the Android mark's: cyan through violet to red.
    pub fn neon_ring(&self, x: f32, y: f32, radius: f32, width: f32) {
        let r = Rect::new(x - radius, y - radius, radius * 2.0, radius * 2.0);
        if let Some(brush) = self.linear(r, NEON[0], NEON[2]) {
            // Safety: live brush.
            unsafe { self.rt.DrawRoundedRectangle(&Self::rounded(r, radius), &brush, width, None) }
        }
    }

    pub fn circle(&self, x: f32, y: f32, radius: f32, color: Color) {
        self.fill(Rect::new(x - radius, y - radius, radius * 2.0, radius * 2.0), radius, color);
    }

    pub fn ring(&self, x: f32, y: f32, radius: f32, width: f32, color: Color) {
        self.stroke(Rect::new(x - radius, y - radius, radius * 2.0, radius * 2.0), radius, width, color);
    }

    pub fn text(&self, text: &str, r: Rect, s: Style) {
        let Ok(layout) = self.gfx.layout(text, s, r.w, r.h) else { return };
        // Safety: live layout.
        unsafe {
            if rtl(text) {
                let _ = layout.SetReadingDirection(DWRITE_READING_DIRECTION_RIGHT_TO_LEFT);
            }
            if !s.wrap {
                let _ = layout.SetParagraphAlignment(DWRITE_PARAGRAPH_ALIGNMENT_CENTER);
            }
        }
        self.draw(&layout, r.x, r.y, s.color);
    }

    pub fn draw(&self, layout: &IDWriteTextLayout, x: f32, y: f32, color: Color) {
        if let Some(brush) = self.solid(color) {
            // Safety: live layout and brush.
            unsafe { self.rt.DrawTextLayout(point(x, y), layout, &brush, D2D1_DRAW_TEXT_OPTIONS_CLIP) }
        }
    }

    /// Colours the UTF-16 range `from..to` of a layout.
    pub fn tint(&self, layout: &IDWriteTextLayout, from: usize, to: usize, color: Color) {
        if let Some(brush) = self.solid(color) {
            let range = DWRITE_TEXT_RANGE { startPosition: from as u32, length: to.saturating_sub(from) as u32 };
            // Safety: live layout and brush.
            unsafe {
                let _ = layout.SetDrawingEffect(&brush, range);
            }
        }
    }

    /// An icon of `icons.rs` centred in `r`; `size` is the height of what it draws, roughly a letter's.
    pub fn icon(&self, icon: &[f32], r: Rect, size: f32, color: Color) {
        // The outlines leave a margin of about a tenth on each side of their 24 by 24 grid.
        let scale = size * 1.2 / 24.0;
        let (left, top) = (r.x + r.w / 2.0 - 12.0 * scale, r.y + r.h / 2.0 - 12.0 * scale);
        let (Some(brush), Ok(path)) = (self.solid(color), self.path(icon, |x, y| point(left + x * scale, top + y * scale))) else { return };
        // Safety: live geometry and brush.
        unsafe { self.rt.FillGeometry(&path, &brush, None) }
    }

    fn path(&self, commands: &[f32], at: impl Fn(f32, f32) -> D2D_POINT_2F) -> Result<ID2D1PathGeometry> {
        // Safety: every figure is begun and ended, and the sink closed, before the path is used.
        unsafe {
            let path = self.gfx.d2d.CreatePathGeometry()?;
            let sink = path.Open()?;
            sink.SetFillMode(D2D1_FILL_MODE_WINDING);
            let mut open = false;
            let mut rest = commands;
            while let Some((&command, c)) = rest.split_first() {
                let used = match command as u8 {
                    0 => {
                        if open {
                            sink.EndFigure(D2D1_FIGURE_END_CLOSED);
                        }
                        sink.BeginFigure(at(c[0], c[1]), D2D1_FIGURE_BEGIN_FILLED);
                        open = true;
                        2
                    }
                    1 => {
                        sink.AddLine(at(c[0], c[1]));
                        2
                    }
                    2 => {
                        sink.AddBezier(&D2D1_BEZIER_SEGMENT { point1: at(c[0], c[1]), point2: at(c[2], c[3]), point3: at(c[4], c[5]) });
                        6
                    }
                    _ => {
                        sink.EndFigure(D2D1_FIGURE_END_CLOSED);
                        open = false;
                        0
                    }
                };
                rest = &c[used..];
            }
            if open {
                sink.EndFigure(D2D1_FIGURE_END_CLOSED);
            }
            sink.Close()?;
            Ok(path)
        }
    }

    pub fn clip(&self, r: Rect) {
        // Safety: paired with `unclip`.
        unsafe { self.rt.PushAxisAlignedClip(&r.d2d(), D2D1_ANTIALIAS_MODE_PER_PRIMITIVE) }
    }

    pub fn unclip(&self) {
        // Safety: paired with `clip`.
        unsafe { self.rt.PopAxisAlignedClip() }
    }
}
