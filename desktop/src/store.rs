//! Downloaded models. A file under its final name is always complete and checked.

use crate::catalog::{Asset, Model, PARAGRAPHS, REVISION, VAD};
use sha2::{Digest, Sha256};
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::Duration;

pub fn file(dir: &Path, asset: &Asset) -> PathBuf {
    dir.join(asset.name.trim_end_matches(".gz"))
}

fn assets(model: &'static Model) -> [&'static Asset; 3] {
    [&VAD, &PARAGRAPHS, &model.asset]
}

pub fn installed(dir: &Path, model: &'static Model) -> bool {
    assets(model).iter().all(|a| file(dir, a).exists())
}

/// Downloads whatever `model` still needs, resuming partial files.
pub fn download(dir: &Path, model: &'static Model, cancel: &AtomicBool, progress: impl Fn(f32)) -> Result<(), String> {
    std::fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    let missing: Vec<&Asset> = assets(model).into_iter().filter(|a| !file(dir, a).exists()).collect();
    let total = missing.iter().map(|a| a.size).sum::<u64>().max(1);
    let mut before = 0;
    for asset in missing {
        fetch(dir, asset, cancel, |bytes| progress((before + bytes) as f32 / total as f32))?;
        before += asset.size;
    }
    Ok(())
}

/// The shared VAD and paragraph files stay.
pub fn delete(dir: &Path, model: &Model) {
    let _ = std::fs::remove_file(file(dir, &model.asset));
    let _ = std::fs::remove_file(dir.join(format!("{}.part", model.asset.name)));
}

/// curl.exe comes with Windows 10 and later, so no HTTP or TLS code is built in.
fn fetch(dir: &Path, asset: &Asset, cancel: &AtomicBool, progress: impl Fn(u64)) -> Result<(), String> {
    const NO_WINDOW: u32 = 0x0800_0000;
    let part = dir.join(format!("{}.part", asset.name));
    let length = || std::fs::metadata(&part).map_or(0, |m| m.len());
    if length() > asset.size {
        let _ = std::fs::remove_file(&part);
    }
    if length() < asset.size {
        let url = format!("https://huggingface.co/TelegramMessenger/TinyASR/resolve/{REVISION}/models/{}", asset.name);
        let system = std::env::var("SystemRoot").unwrap_or_else(|_| "C:\\Windows".into());
        let mut curl = Command::new(format!("{system}\\System32\\curl.exe"))
            .args(["-sSL", "--fail", "--connect-timeout", "15", "--speed-limit", "1", "--speed-time", "30", "-C", "-", "-o"])
            .arg(&part)
            .arg(url)
            .creation_flags(NO_WINDOW)
            .spawn()
            .map_err(|e| format!("cannot start curl: {e}"))?;
        loop {
            if cancel.load(Ordering::Relaxed) {
                let _ = curl.kill();
                let _ = curl.wait();
                return Err("cancelled".into());
            }
            if let Some(status) = curl.try_wait().map_err(|e| e.to_string())? {
                if !status.success() {
                    return Err("download failed; check the internet connection".into());
                }
                break;
            }
            progress(length());
            std::thread::sleep(Duration::from_millis(200));
        }
    }
    if length() != asset.size {
        return Err("download incomplete".into()); // kept for resume
    }
    let err = |e: std::io::Error| e.to_string();
    let mut hash = Sha256::new();
    std::io::copy(&mut std::fs::File::open(&part).map_err(err)?, &mut hash).map_err(err)?;
    let found: String = hash.finalize().iter().map(|b| format!("{b:02x}")).collect();
    if found != asset.sha256 {
        let _ = std::fs::remove_file(&part);
        return Err("checksum mismatch".into());
    }
    let unpacked = dir.join(format!("{}.tmp", asset.name));
    let mut input = flate2::read::GzDecoder::new(std::fs::File::open(&part).map_err(err)?);
    std::io::copy(&mut input, &mut std::fs::File::create(&unpacked).map_err(err)?).map_err(err)?;
    std::fs::rename(&unpacked, file(dir, asset)).map_err(err)?;
    let _ = std::fs::remove_file(&part);
    Ok(())
}
