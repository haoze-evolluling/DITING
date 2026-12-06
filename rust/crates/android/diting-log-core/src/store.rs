pub const MAX_FILE_BYTES: i64 = 2 * 1024 * 1024;

pub const MAX_FILES: usize = 3;

const LOG_SUFFIX: &str = ".log";
const RULE: &str =
    "================================================================================";
const TITLE_PREFIX: &str = "                 DITING RUNTIME LOGS EXPORT (";
const EXPORTED_LABEL: &str = "                 Exported: ";
pub const UNREADABLE: &str = "(无法读取该文件)";
const CRASH_TITLE: &str = "---- 系统 crash 缓冲区 ----";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Entry<T = String> {
    pub name: T,
    pub last_modified: i64,
    pub length: i64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Section<T = String> {
    pub name: T,
    pub content: Option<T>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Index<T = String> {
    pub files: Vec<Entry<T>>,
    pub keep: usize,
}

pub fn index(entries: Vec<Entry>) -> Index {
    index_entries(entries)
}

pub(crate) fn index_entries<T: AsRef<str>>(mut files: Vec<Entry<T>>) -> Index<T> {
    files.retain(|entry| entry.name.as_ref().ends_with(LOG_SUFFIX));
    files.sort_by_key(|entry| std::cmp::Reverse(entry.last_modified));
    let keep = files.len().min(MAX_FILES);
    Index { files, keep }
}

pub fn total_bytes(files: &[Entry]) -> i64 {
    files
        .iter()
        .fold(0i64, |sum, file| sum.saturating_add(file.length))
}

pub fn document(sections: &[Section], crash: &str, exported_at: &str) -> Option<String> {
    render_document("", sections, crash, exported_at)
}

pub(crate) fn render_document<T: std::ops::Deref<Target = str>>(
    prefix: &str,
    sections: &[Section<T>],
    crash: &str,
    exported_at: &str,
) -> Option<String> {
    let crash = crash.trim_end_matches('\n');
    if sections.is_empty() && crash.is_empty() {
        return None;
    }
    let file_bytes: usize = sections
        .iter()
        .map(|section| {
            "----  ----\n\n\n".len()
                + section.name.len()
                + section.content.as_deref().unwrap_or(UNREADABLE).len()
        })
        .sum();
    let header_bytes = prefix.len()
        + 2 * RULE.len()
        + TITLE_PREFIX.len()
        + EXPORTED_LABEL.len()
        + exported_at.len()
        + "\n FILE(S))\n\n\n\n".len()
        + sections.len().checked_ilog10().unwrap_or(0) as usize
        + 1;
    let mut text = String::with_capacity(
        header_bytes
            + file_bytes
            + if crash.is_empty() {
                0
            } else {
                CRASH_TITLE.len() + 1 + crash.len()
            },
    );
    text.push_str(prefix);
    use std::fmt::Write;
    write!(
        text,
        "{RULE}\n{TITLE_PREFIX}{} FILE(S))\n{EXPORTED_LABEL}{exported_at}\n{RULE}\n\n",
        sections.len(),
    )
    .expect("writing to a String");
    for (index, section) in sections.iter().enumerate() {
        if index > 0 {
            text.push_str("\n\n");
        }
        text.push_str("---- ");
        text.push_str(&section.name);
        text.push_str(" ----\n");
        text.push_str(section.content.as_deref().unwrap_or(UNREADABLE));
    }
    if !crash.is_empty() {
        if !sections.is_empty() {
            text.push_str("\n\n");
        }
        text.push_str(CRASH_TITLE);
        text.push('\n');
        text.push_str(crash);
    }
    Some(text)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn entry(name: &str, last_modified: i64) -> Entry {
        Entry {
            name: name.to_string(),
            last_modified,
            length: 100,
        }
    }

    #[test]
    fn only_log_files_survive_newest_first() {
        let listing = vec![
            entry("runtime-20260101-000000.log", 10),
            entry(".capture", 99),
            entry("runtime-20260103-000000.log", 30),
            entry("notes.txt", 50),
            entry("runtime-20260102-000000.log", 20),
        ];
        let indexed = index(listing);
        assert_eq!(
            indexed
                .files
                .iter()
                .map(|file| file.name.as_str())
                .collect::<Vec<_>>(),
            vec![
                "runtime-20260103-000000.log",
                "runtime-20260102-000000.log",
                "runtime-20260101-000000.log",
            ]
        );
        assert_eq!(indexed.keep, 3);
        assert_eq!(total_bytes(&indexed.files), 300);
    }

    #[test]
    fn a_trim_keeps_the_newest_three_and_deletes_the_rest() {
        let listing: Vec<Entry> = (0..5)
            .map(|index| entry(&format!("runtime-{index}.log"), index as i64))
            .collect();
        let indexed = index(listing);
        assert_eq!(indexed.keep, MAX_FILES);
        assert_eq!(indexed.files.len(), 5);
        let deleted: Vec<&str> = indexed.files[indexed.keep..]
            .iter()
            .map(|file| file.name.as_str())
            .collect();
        assert_eq!(deleted, vec!["runtime-1.log", "runtime-0.log"]);
    }

    #[test]
    fn equal_stamps_keep_the_listing_order() {
        let listing = vec![entry("a.log", 7), entry("b.log", 7), entry("c.log", 7)];
        let indexed = index(listing);
        assert_eq!(
            indexed
                .files
                .iter()
                .map(|file| file.name.as_str())
                .collect::<Vec<_>>(),
            vec!["a.log", "b.log", "c.log"]
        );
    }

    #[test]
    fn nothing_to_export_answers_none() {
        assert_eq!(document(&[], "", "2026-01-01 00:00:00"), None);
        assert!(document(&[], "*** *** ***\npid: 1", "2026-01-01 00:00:00").is_some());
    }

    #[test]
    fn the_document_wraps_the_files_and_the_crash_buffer() {
        let sections = vec![
            Section {
                name: "runtime-20260101-000000.log".into(),
                content: Some("first\nline".into()),
            },
            Section {
                name: "runtime-20260102-000000.log".into(),
                content: None,
            },
        ];
        let rule = "=".repeat(80);
        let expected = format!(
            "{rule}\n{TITLE_PREFIX}2 FILE(S))\n{EXPORTED_LABEL}2026-01-02 03:04:05\n{rule}\n\n\
---- runtime-20260101-000000.log ----\nfirst\nline\n\n\
---- runtime-20260102-000000.log ----\n{UNREADABLE}\n\n\
{CRASH_TITLE}\n*** *** ***\npid: 1",
        );
        assert_eq!(
            document(&sections, "*** *** ***\npid: 1\n", "2026-01-02 03:04:05").as_deref(),
            Some(expected.as_str())
        );
    }

    #[test]
    fn one_file_without_a_crash_has_no_trailing_section() {
        let sections = vec![Section {
            name: "runtime.log".into(),
            content: Some("only".into()),
        }];
        let text = document(&sections, "", "stamp").unwrap();
        assert!(text.ends_with("---- runtime.log ----\nonly"));
        assert!(text.contains("(1 FILE(S))"));
        assert!(!text.contains(CRASH_TITLE));
    }
}
