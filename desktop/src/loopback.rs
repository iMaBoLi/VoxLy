//! The sound the PC itself is playing (WASAPI loopback), to be written along with the microphone.

use std::collections::VecDeque;
use std::sync::atomic::{AtomicBool, Ordering};
use tinyasr::SAMPLE_RATE;
use windows::Win32::Media::Audio::*;
use windows::Win32::System::Com::{CoCreateInstance, CoInitializeEx, CLSCTX_ALL, COINIT_MULTITHREADED};

/// The switch, read while recording so it works live.
pub static ON: AtomicBool = AtomicBool::new(false);

struct Capture {
    client: IAudioClient,
    reader: IAudioCaptureClient,
}

impl Capture {
    fn open() -> windows::core::Result<Capture> {
        // The model's format; Windows converts from whatever the speakers use.
        let format = WAVEFORMATEX {
            wFormatTag: 1, // PCM
            nChannels: 1,
            nSamplesPerSec: SAMPLE_RATE,
            nAvgBytesPerSec: SAMPLE_RATE * 2,
            nBlockAlign: 2,
            wBitsPerSample: 16,
            cbSize: 0,
        };
        // Safety: COM calls with valid arguments; `format` outlives Initialize.
        unsafe {
            let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
            let devices: IMMDeviceEnumerator = CoCreateInstance(&MMDeviceEnumerator, None, CLSCTX_ALL)?;
            let client: IAudioClient = devices.GetDefaultAudioEndpoint(eRender, eConsole)?.Activate(CLSCTX_ALL, None)?;
            let flags = AUDCLNT_STREAMFLAGS_LOOPBACK | AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY;
            client.Initialize(AUDCLNT_SHAREMODE_SHARED, flags, 10_000_000 /* 1 s */, 0, &format, None)?;
            let reader: IAudioCaptureClient = client.GetService()?;
            client.Start()?;
            Ok(Capture { client, reader })
        }
    }

    /// Moves everything played since the last call into `to`.
    fn drain(&self, to: &mut VecDeque<f32>) -> windows::core::Result<()> {
        // Safety: each buffer is read for its stated length and released before the next.
        unsafe {
            while self.reader.GetNextPacketSize()? > 0 {
                let (mut data, mut frames, mut flags) = (std::ptr::null_mut::<u8>(), 0u32, 0u32);
                self.reader.GetBuffer(&mut data, &mut frames, &mut flags, None, None)?;
                if flags & AUDCLNT_BUFFERFLAGS_SILENT.0 as u32 != 0 {
                    to.extend(std::iter::repeat(0.0).take(frames as usize));
                } else {
                    let samples = std::slice::from_raw_parts(data.cast::<i16>(), frames as usize);
                    to.extend(samples.iter().map(|&x| x as f32 / 32768.0));
                }
                self.reader.ReleaseBuffer(frames)?;
            }
        }
        Ok(())
    }
}

impl Drop for Capture {
    fn drop(&mut self) {
        // Safety: a started client.
        unsafe {
            let _ = self.client.Stop();
        }
    }
}

/// Lives as long as one recording.
#[derive(Default)]
pub struct Mixer {
    capture: Option<Capture>,
    waiting: VecDeque<f32>,
    /// Opening failed; not tried again until the switch goes off and on.
    failed: bool,
}

impl Mixer {
    /// Adds the PC's sound to a chunk of the microphone's.
    pub fn mix(&mut self, chunk: &mut [f32]) {
        if !ON.load(Ordering::Relaxed) {
            *self = Mixer::default();
            return;
        }
        if self.capture.is_none() && !self.failed {
            self.capture = Capture::open().ok();
            self.failed = self.capture.is_none();
        }
        let Some(capture) = &self.capture else { return };
        // The output device went away: open the new one with the next chunk.
        if capture.drain(&mut self.waiting).is_err() {
            self.capture = None;
        }
        // Never fall more than half a second behind the microphone.
        let extra = self.waiting.len().saturating_sub(SAMPLE_RATE as usize / 2);
        self.waiting.drain(..extra);
        // Nothing arrives while nothing plays.
        for x in chunk {
            let Some(played) = self.waiting.pop_front() else { break };
            *x = (*x + played).clamp(-1.0, 1.0);
        }
    }
}
