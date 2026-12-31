//! The recognized words as the user wants them written.

use crate::settings::Settings;
use tinyasr::{Event, Word};

/// `committed` words are final; `partial` ones may still change.
#[derive(Clone, Default, PartialEq)]
pub struct Transcript {
    committed: Vec<Word>,
    partial: Vec<Word>,
}

impl Transcript {
    pub fn apply(&mut self, events: Vec<Event>) {
        for event in events {
            match event {
                Event::Commit(words) => {
                    self.committed.extend(words);
                    self.partial.clear();
                }
                Event::Replace(words) => {
                    self.committed = words;
                    self.partial.clear();
                }
                Event::Partial { mut open, tail } => {
                    open.extend(tail);
                    self.partial = open;
                }
                Event::Eou { .. } => {}
            }
        }
    }

    pub fn committed(&self) -> String {
        join(self.committed.iter())
    }

    pub fn full(&self) -> String {
        join(self.committed.iter().chain(&self.partial))
    }
}

fn join<'a>(words: impl Iterator<Item = &'a Word>) -> String {
    let mut out = String::new();
    for word in words {
        if !word.join && !out.is_empty() && !out.ends_with('\n') {
            out.push(' ');
        }
        out.push_str(&word.text);
    }
    out
}

fn lower(c: char) -> char {
    c.to_lowercase().next().unwrap_or(c)
}

/// Replaces `words` where it stands as whole words, ignoring case.
fn replace_words(text: &str, words: &str, with: &str, mut hit: impl FnMut(&mut Vec<char>, &[char], usize) -> usize) -> String {
    let t: Vec<char> = text.chars().collect();
    let w: Vec<char> = words.chars().map(lower).collect();
    let with: Vec<char> = with.chars().collect();
    let mut out = Vec::with_capacity(t.len());
    let mut i = 0;
    while i < t.len() {
        let end = i + w.len();
        let found = !w.is_empty()
            && end <= t.len()
            && t[i..end].iter().zip(&w).all(|(&a, &b)| lower(a) == b)
            && (i == 0 || !t[i - 1].is_alphanumeric())
            && (end == t.len() || !t[end].is_alphanumeric());
        if found {
            let next = hit(&mut out, &t, end);
            out.extend_from_slice(&with);
            i = next;
            // a line break takes the blanks after it too
            if with.first() == Some(&'\n') {
                while i < t.len() && (t[i] == ' ' || t[i] == '\t') {
                    i += 1;
                }
            }
        } else {
            out.push(t[i]);
            i += 1;
        }
    }
    out.into_iter().collect()
}

/// Turns spoken commands such as "new line" into the mark itself.
fn spoken(mut text: String) -> String {
    const COMMANDS: [(&str, &str); 8] = [
        ("new paragraph", "\n\n"),
        ("پاراگراف جدید", "\n\n"),
        ("new line", "\n"),
        ("خط جدید", "\n"),
        ("question mark", "?"),
        ("exclamation mark", "!"),
        ("علامت سوال", "؟"),
        ("علامت تعجب", "!"),
    ];
    for (words, mark) in COMMANDS {
        text = replace_words(&text, words, mark, |out, t, end| {
            while matches!(out.last(), Some(' ' | '\t')) {
                out.pop();
            }
            if end < t.len() && ".,!?،؟".contains(t[end]) {
                end + 1
            } else {
                end
            }
        });
    }
    text
}

fn digit(c: char) -> Option<u32> {
    match c {
        '0'..='9' => Some(c as u32 - '0' as u32),
        '۰'..='۹' => Some(c as u32 - '۰' as u32),
        '٠'..='٩' => Some(c as u32 - '٠' as u32),
        _ => None,
    }
}

/// Removes punctuation; a dot or comma between two digits is part of the number and stays.
fn unmarked(text: &str) -> String {
    let t: Vec<char> = text.chars().collect();
    (0..t.len())
        .filter(|&i| {
            let c = t[i];
            if ".,٫٬".contains(c) {
                i > 0 && digit(t[i - 1]).is_some() && t.get(i + 1).is_some_and(|&n| digit(n).is_some())
            } else {
                !"!?;:،؛؟…".contains(c)
            }
        })
        .map(|i| t[i])
        .collect()
}

/// Commands, own replacements, letters, digits, punctuation.
pub fn polish(text: &str, s: &Settings) -> String {
    let mut out = text.to_string();
    if s.persian_letters && s.lang == "fa" {
        out = out.replace('ي', "ی").replace('ك', "ک");
    }
    if !s.punctuation {
        out = unmarked(&out);
    }
    if s.voice_commands {
        out = spoken(out); // after punctuation, so a spoken "question mark" survives
    }
    for line in s.replacements.lines() {
        if let Some((heard, written)) = line.split_once('=') {
            out = replace_words(&out, heard.trim(), written.trim(), |_, _, end| end);
        }
    }
    let zero = match s.digits.as_str() {
        "persian" => '۰',
        "latin" => '0',
        _ => return out,
    };
    out.chars().map(|c| digit(c).and_then(|d| char::from_u32(zero as u32 + d)).unwrap_or(c)).collect()
}

fn plain(c: char) -> char {
    match c {
        'ي' => 'ی',
        'ك' => 'ک',
        '\u{200c}' => ' ',
        _ => lower(c),
    }
}

/// `text` without a closing `phrase` (punctuation after it ignored), or None when it does not end with it.
pub fn strip_send_phrase(text: &str, phrase: &str) -> Option<String> {
    let wanted: Vec<char> = phrase.trim().chars().map(plain).collect();
    if wanted.is_empty() {
        return None;
    }
    let said: Vec<char> = text.trim_end_matches(|c: char| !c.is_alphanumeric()).chars().collect();
    let start = said.len().checked_sub(wanted.len())?;
    if !said[start..].iter().map(|&c| plain(c)).eq(wanted.iter().copied()) {
        return None;
    }
    let rest = &said[..start];
    if rest.last().is_some_and(|c| c.is_alphanumeric()) {
        return None; // only whole words
    }
    let rest: String = rest.iter().collect();
    Some(rest.trim_end_matches(|c: char| c.is_whitespace() || ",،؛;:-".contains(c)).to_string())
}

pub fn joined(before: &str, added: &str, new_line: bool) -> String {
    if added.is_empty() {
        return before.to_string();
    }
    if before.is_empty() {
        return added.to_string();
    }
    let gap = if before.ends_with('\n') { "" } else if new_line { "\n" } else { " " };
    format!("{before}{gap}{added}")
}
