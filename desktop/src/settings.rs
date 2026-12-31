//! Settings and recent texts, kept in %APPDATA%\VoxLy.

use serde_json::{json, Value};
use std::path::{Path, PathBuf};

pub fn app_dir() -> PathBuf {
    let base = std::env::var_os("APPDATA").map_or_else(std::env::temp_dir, PathBuf::from);
    let dir = base.join("VoxLy");
    let _ = std::fs::create_dir_all(&dir);
    dir
}

/// Writes through a temporary file, so a crash never leaves half a file.
fn save(path: &Path, text: &str) {
    let tmp = path.with_extension("tmp");
    if std::fs::write(&tmp, text).is_ok() {
        let _ = std::fs::rename(&tmp, path);
    }
}

macro_rules! settings {
    ($($name:ident: $type:ty = $default:expr),* $(,)?) => {
        #[derive(Clone)]
        pub struct Settings { $(pub $name: $type),* }

        impl Default for Settings {
            fn default() -> Self { Settings { $($name: $default),* } }
        }

        impl Settings {
            pub fn load(path: &Path) -> Settings {
                let mut s = Settings::default();
                let saved: Value = std::fs::read_to_string(path).ok()
                    .and_then(|t| serde_json::from_str(&t).ok()).unwrap_or(Value::Null);
                $(if let Some(v) = saved.get(stringify!($name)).and_then(Stored::read) { s.$name = v; })*
                s
            }

            pub fn save(&self, path: &Path) {
                let mut map = serde_json::Map::new();
                $(map.insert(stringify!($name).into(), self.$name.clone().into());)*
                save(path, &Value::Object(map).to_string());
            }
        }
    };
}

trait Stored: Sized {
    fn read(v: &Value) -> Option<Self>;
}
impl Stored for bool {
    fn read(v: &Value) -> Option<Self> {
        v.as_bool()
    }
}
impl Stored for f32 {
    fn read(v: &Value) -> Option<Self> {
        v.as_f64().map(|n| n as f32)
    }
}
impl Stored for u32 {
    fn read(v: &Value) -> Option<Self> {
        v.as_u64().map(|n| n as u32)
    }
}
impl Stored for String {
    fn read(v: &Value) -> Option<Self> {
        v.as_str().map(str::to_string)
    }
}

settings! {
    model_id: String = "fa".into(),
    lang: String = "fa".into(),
    accuracy: String = "best".into(),
    hotwords: String = String::new(),
    hotword_score: f32 = 1.3,
    threads: u32 = 0,
    mic: String = String::new(),
    auto_gain: bool = true,
    mic_gain: f32 = 1.0,
    high_pass: bool = true,
    catch_last_words: bool = true,
    stop_after: u32 = 0,
    voice_commands: bool = true,
    punctuation: bool = true,
    persian_letters: bool = true,
    digits: String = "keep".into(),
    replacements: String = String::new(),
    new_line: bool = true,
    system_sound: bool = false,
    autostart: bool = true,
    keep_screen_on: bool = true,
    auto_copy: bool = false,
    save_history: bool = true,
    typing_on: bool = true,
    auto_listen: bool = true,
    always_bubble: bool = true,
    space_after: bool = false,
    bubble_scale: f32 = 1.0,
    bubble_alpha: f32 = 1.0,
    voice_send: bool = true,
    send_phrase: String = "ارسال شود".into(),
    send_delay: f32 = 1.0,
    snap_to_edge: bool = true,
    theme: String = "system".into(),
    accent: String = "violet".into(),
    font_size: f32 = 22.0,
    line_spacing: f32 = 1.8,
    motion: bool = true,
}

#[derive(Clone, PartialEq)]
pub struct Entry {
    /// Milliseconds since 1970.
    pub time: u64,
    pub text: String,
    pub pinned: bool,
}

pub fn now_ms() -> u64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0, |d| d.as_millis() as u64)
}

pub fn load_history(path: &Path) -> Vec<Entry> {
    let saved: Value = std::fs::read_to_string(path).ok()
        .and_then(|t| serde_json::from_str(&t).ok()).unwrap_or(Value::Null);
    saved.as_array().map_or_else(Vec::new, |list| {
        list.iter()
            .filter_map(|e| Some(Entry {
                time: e["time"].as_u64()?,
                text: e["text"].as_str()?.to_string(),
                pinned: e["pinned"].as_bool().unwrap_or(false),
            }))
            .collect()
    })
}

pub fn save_history(path: &Path, entries: &[Entry]) {
    let list: Vec<Value> = entries.iter()
        .map(|e| json!({ "time": e.time, "text": e.text, "pinned": e.pinned }))
        .collect();
    save(path, &Value::Array(list).to_string());
}
