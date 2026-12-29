use std::borrow::Cow;
use std::collections::HashSet;
use std::ptr;
use std::sync::{Mutex, OnceLock, PoisonError};

use diting_ffi_core::HandleRegistry;

use crate::document::parse_categorized_line;
use crate::ffi::{encode, into_buffer};
use crate::hierarchy::{is_plain_domain_rule, PlainAncestors};
use crate::keys::{
    allow_key_of, block_key_of, cosmetic_key, ip_key, removeparam_key, rewrite_key_of, rule_key,
    scriptlet_key, url_key,
};
use crate::models::CategorizedRules;

pub struct StreamParse<'a> {
    text: Cow<'a, str>,
    cursor: usize,
    chunk_lines: usize,
    badfilter_keys: HashSet<String>,
    plain_ancestors: PlainAncestors,
    done: bool,
}

impl<'a> StreamParse<'a> {
    pub fn new(text: impl Into<Cow<'a, str>>, chunk_lines: usize) -> Self {
        let text = text.into();
        let (badfilter_keys, plain_ancestors) = scan_plain_blocks(&text);
        Self {
            text,
            cursor: 0,
            chunk_lines: chunk_lines.max(1),
            badfilter_keys,
            plain_ancestors,
            done: false,
        }
    }

    pub fn next_rules(&mut self) -> Option<CategorizedRules> {
        if self.done {
            return None;
        }
        let mut block_rules = Vec::new();
        let mut allow_rules = Vec::new();
        let mut rewrite_rules = Vec::new();
        let mut url_block_rules = Vec::new();
        let mut url_allow_rules = Vec::new();
        let mut cosmetic_rules = Vec::new();
        let mut scriptlet_rules = Vec::new();
        let mut removeparam_rules = Vec::new();
        let mut ip_rules = Vec::new();
        let mut seen_block = HashSet::new();
        let mut seen_allow = HashSet::new();
        let mut seen_rewrite = HashSet::new();
        let mut seen_url_block = HashSet::new();
        let mut seen_url_allow = HashSet::new();
        let mut seen_cosmetic = HashSet::new();
        let mut seen_scriptlet = HashSet::new();
        let mut seen_removeparam = HashSet::new();
        let mut seen_ip = HashSet::new();

        let mut total_lines = 0u32;
        let mut duplicate_count = 0u32;
        let mut invalid_count = 0u32;
        let mut unsupported_count = 0u32;
        let mut ignored_count = 0u32;
        let mut badfiltered_count = 0u32;

        let mut lines_in_chunk = 0usize;
        let mut parsed_any = false;
        while lines_in_chunk < self.chunk_lines {
            let Some((start, end)) = self.take_line() else {
                self.done = true;
                break;
            };
            parsed_any = true;
            lines_in_chunk += 1;
            total_lines += 1;

            let classified = parse_categorized_line(&self.text.as_ref()[start..end]);
            invalid_count += classified.invalid_count;
            unsupported_count += classified.unsupported_count;
            ignored_count += classified.ignored_count;

            for rule in classified.block_rules {
                let key = block_key_of(&rule);
                if self.badfilter_keys.contains(&key) {
                    badfiltered_count += 1;
                    continue;
                }
                if !seen_block.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                if self.plain_ancestors.covers(&rule) {
                    duplicate_count += 1;
                    continue;
                }
                block_rules.push(rule);
            }
            for rule in classified.allow_rules {
                let key = allow_key_of(&rule);
                if self.badfilter_keys.contains(&key) {
                    badfiltered_count += 1;
                    continue;
                }
                if !seen_allow.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                allow_rules.push(rule);
            }
            for rule in classified.rewrite_rules {
                let key = rewrite_key_of(&rule);
                if self.badfilter_keys.contains(&key) {
                    badfiltered_count += 1;
                    continue;
                }
                if !seen_rewrite.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                rewrite_rules.push(rule);
            }
            for rule in classified.url_block_rules {
                let key = url_key("url_block", &rule.pattern, rule.app_scope.as_deref());
                if !seen_url_block.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                url_block_rules.push(rule);
            }
            for rule in classified.url_allow_rules {
                let key = url_key("url_allow", &rule.pattern, rule.app_scope.as_deref());
                if !seen_url_allow.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                url_allow_rules.push(rule);
            }
            for rule in classified.cosmetic_rules {
                let key = cosmetic_key(&rule.domain, &rule.selector, rule.is_exception);
                if !seen_cosmetic.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                cosmetic_rules.push(rule);
            }
            for rule in classified.scriptlet_rules {
                let key =
                    scriptlet_key(&rule.domain, &rule.name, &rule.args_json, rule.is_exception);
                if !seen_scriptlet.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                scriptlet_rules.push(rule);
            }
            for rule in classified.removeparam_rules {
                let key = removeparam_key(&rule.pattern, &rule.param);
                if !seen_removeparam.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                removeparam_rules.push(rule);
            }
            for rule in classified.ip_rules {
                let key = ip_key(&rule.cidr, rule.is_allow);
                if self.badfilter_keys.contains(&key) {
                    badfiltered_count += 1;
                    continue;
                }
                if !seen_ip.insert(key) {
                    duplicate_count += 1;
                    continue;
                }
                ip_rules.push(rule);
            }
        }

        if !parsed_any {
            return None;
        }
        Some(CategorizedRules {
            block_rules,
            allow_rules,
            rewrite_rules,
            url_block_rules,
            url_allow_rules,
            cosmetic_rules,
            scriptlet_rules,
            removeparam_rules,
            ip_rules,
            duplicate_count,
            invalid_count,
            unsupported_count,
            ignored_count,
            badfiltered_count,
            total_lines,
        })
    }

    pub fn next_chunk(&mut self) -> Option<Vec<u8>> {
        self.next_rules().map(|rules| encode(&rules))
    }

    fn take_line(&mut self) -> Option<(usize, usize)> {
        let length = self.text.len();
        if self.cursor > length {
            return None;
        }
        let start = self.cursor;
        match self.text.as_bytes()[start..]
            .iter()
            .position(|byte| *byte == b'\n')
        {
            Some(offset) => {
                let end = start + offset;
                self.cursor = end + 1;
                Some((start, end))
            }
            None => {
                self.cursor = length + 1;
                Some((start, length))
            }
        }
    }
}

fn scan_plain_blocks(text: &str) -> (HashSet<String>, PlainAncestors) {
    let mut keys = HashSet::new();
    let mut plain_rules: Vec<(bool, String)> = Vec::new();
    for line in text.split('\n') {
        let classified = parse_categorized_line(line);
        keys.extend(classified.badfilter_keys);
        for rule in &classified.block_rules {
            if is_plain_domain_rule(rule) {
                plain_rules.push((rule.important, rule.pattern.clone()));
            }
        }
    }
    let mut ancestors = PlainAncestors::default();
    for (important, pattern) in plain_rules {
        let key = rule_key("block", &pattern, important, None, false, None, false, None);
        if !keys.contains(&key) {
            ancestors.insert_owned_pattern(important, pattern);
        }
    }
    (keys, ancestors)
}

static STREAMS: OnceLock<HandleRegistry<Mutex<StreamParse<'static>>>> = OnceLock::new();

fn stream_registry() -> &'static HandleRegistry<Mutex<StreamParse<'static>>> {
    STREAMS.get_or_init(HandleRegistry::new)
}

fn with_stream<R>(handle: u64, run: impl FnOnce(&mut StreamParse<'static>) -> R) -> Option<R> {
    let stream = stream_registry().get(handle)?;
    let mut stream = stream.lock().unwrap_or_else(PoisonError::into_inner);
    Some(run(&mut stream))
}

/// Starts a chunked parse of the UTF-8 document in `text`.
///
/// Returns an opaque handle, or zero when the document is not valid UTF-8.
/// The handle is released with [`diting_rule_core_stream_free`].
///
/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero.
#[no_mangle]
pub unsafe extern "C" fn diting_rule_core_stream_begin(
    text: *const u8,
    len: usize,
    chunk_lines: usize,
) -> u64 {
    let bytes: &[u8] = if text.is_null() || len == 0 {
        &[]
    } else {
        std::slice::from_raw_parts(text, len)
    };
    let Ok(text) = std::str::from_utf8(bytes) else {
        return 0;
    };
    let stream = StreamParse::new(text.to_string(), chunk_lines);
    stream_registry().insert(Mutex::new(stream))
}

/// Produces the next encoded chunk of a stream.
///
/// Writes the chunk length to `out_len` and returns a buffer released with
/// [`crate::ffi::diting_rule_core_free`]. Returns null with a zero length once
/// the stream is exhausted or the handle is unknown.
///
/// # Safety
///
/// `out_len` must be a valid, writable, aligned `*mut usize`.
#[no_mangle]
pub unsafe extern "C" fn diting_rule_core_stream_next(handle: u64, out_len: *mut usize) -> *mut u8 {
    if out_len.is_null() {
        return ptr::null_mut();
    }
    *out_len = 0;
    let Some(bytes) = with_stream(handle, StreamParse::next_chunk).flatten() else {
        return ptr::null_mut();
    };
    let (pointer, length) = into_buffer(bytes);
    *out_len = length;
    pointer
}

/// Releases a stream started by [`diting_rule_core_stream_begin`].
///
/// Stale, forged, and already released handles are ignored.
#[no_mangle]
pub extern "C" fn diting_rule_core_stream_free(handle: u64) {
    let _ = stream_registry().remove(handle);
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::document::parse_document;

    fn stream_all(text: &str, chunk_lines: usize) -> CategorizedRules {
        let mut stream = StreamParse::new(text.to_string(), chunk_lines);
        let mut merged = CategorizedRules::default();
        while let Some(chunk) = stream.next_rules() {
            merged.block_rules.extend(chunk.block_rules);
            merged.allow_rules.extend(chunk.allow_rules);
            merged.rewrite_rules.extend(chunk.rewrite_rules);
            merged.url_block_rules.extend(chunk.url_block_rules);
            merged.url_allow_rules.extend(chunk.url_allow_rules);
            merged.cosmetic_rules.extend(chunk.cosmetic_rules);
            merged.scriptlet_rules.extend(chunk.scriptlet_rules);
            merged.removeparam_rules.extend(chunk.removeparam_rules);
            merged.ip_rules.extend(chunk.ip_rules);
            merged.duplicate_count += chunk.duplicate_count;
            merged.invalid_count += chunk.invalid_count;
            merged.unsupported_count += chunk.unsupported_count;
            merged.ignored_count += chunk.ignored_count;
            merged.badfiltered_count += chunk.badfiltered_count;
            merged.total_lines += chunk.total_lines;
        }
        merged
    }

    fn sorted_patterns(rules: &[crate::models::ParsedRule]) -> Vec<String> {
        let mut patterns: Vec<String> = rules.iter().map(|rule| rule.pattern.clone()).collect();
        patterns.sort();
        patterns
    }

    #[test]
    fn one_chunk_matches_the_whole_document_parse() {
        let text = "||ads.example.com^\n\
                    @@||safe.example.com^\n\
                    ||rw.example.com^$dnsrewrite=1.2.3.4\n\
                    ||tracker.example.com/pixel.js\n\
                    example.org##.ad\n\
                    ||ads.example.com^\n\
                    ! comment\n\
                    ||broken\n";
        let whole = parse_document(text);
        let streamed = stream_all(text, 1000);
        assert_eq!(
            sorted_patterns(&streamed.block_rules),
            sorted_patterns(&whole.block_rules)
        );
        assert_eq!(
            sorted_patterns(&streamed.allow_rules),
            sorted_patterns(&whole.allow_rules)
        );
        assert_eq!(streamed.rewrite_rules.len(), whole.rewrite_rules.len());
        assert_eq!(streamed.url_block_rules.len(), whole.url_block_rules.len());
        assert_eq!(streamed.cosmetic_rules.len(), whole.cosmetic_rules.len());
        assert_eq!(streamed.scriptlet_rules.len(), whole.scriptlet_rules.len());
        assert_eq!(
            streamed.removeparam_rules.len(),
            whole.removeparam_rules.len()
        );
        assert_eq!(streamed.ip_rules.len(), whole.ip_rules.len());
        assert_eq!(streamed.duplicate_count, whole.duplicate_count);
        assert_eq!(streamed.invalid_count, whole.invalid_count);
        assert_eq!(streamed.unsupported_count, whole.unsupported_count);
        assert_eq!(streamed.ignored_count, whole.ignored_count);
        assert_eq!(streamed.total_lines, whole.total_lines);
    }

    #[test]
    fn hierarchy_dedup_matches_the_document_across_chunks() {
        let text = "||wechat.qq.com^\n||qq.com^\n||mail.wechat.qq.com^\n||other.com^\n";
        let whole = parse_document(text);
        let streamed = stream_all(text, 1);
        assert_eq!(
            sorted_patterns(&streamed.block_rules),
            sorted_patterns(&whole.block_rules)
        );
        assert_eq!(streamed.duplicate_count, whole.duplicate_count);
    }

    #[test]
    fn a_badfiltered_parent_does_not_cover_later_chunks() {
        let text = "||qq.com^\n||qq.com^$badfilter\n||wechat.qq.com^\n";
        let streamed = stream_all(text, 1);
        assert_eq!(
            sorted_patterns(&streamed.block_rules),
            vec!["wechat.qq.com"]
        );
        assert_eq!(streamed.badfiltered_count, 1);
        assert_eq!(streamed.duplicate_count, 0);
    }

    #[test]
    fn badfilter_removes_a_rule_from_an_earlier_chunk() {
        let text = "||ads.example.com^\n||keep.example.com^\n||ads.example.com^$badfilter\n";
        let streamed = stream_all(text, 1);
        assert_eq!(
            sorted_patterns(&streamed.block_rules),
            vec!["keep.example.com"]
        );
        assert_eq!(streamed.badfiltered_count, 1);
    }

    #[test]
    fn url_badfilter_never_removes_url_rules() {
        let text = "||tracker.example.com/pixel.js\n\
                    ||tracker.example.com/pixel.js$badfilter\n";
        let whole = parse_document(text);
        let streamed = stream_all(text, 1);
        assert_eq!(streamed.url_block_rules.len(), whole.url_block_rules.len());
        assert_eq!(streamed.url_block_rules.len(), 1);
    }

    #[test]
    fn empty_document_yields_one_empty_segment() {
        let mut stream = StreamParse::new(String::new(), 4);
        let first = stream.next_rules().expect("one empty segment");
        assert_eq!(first.total_lines, 1);
        assert!(stream.next_rules().is_none());
    }

    #[test]
    fn ffi_stream_handles_round_trip_and_invalidate() {
        let document = b"||ads.example.com^\n||safe.example.com^\n";
        let handle = unsafe { diting_rule_core_stream_begin(document.as_ptr(), document.len(), 1) };
        assert_ne!(handle, 0);

        let mut out_len = 0usize;
        let pointer = unsafe { diting_rule_core_stream_next(handle, &mut out_len) };
        assert!(!pointer.is_null());
        assert!(out_len > 0);
        unsafe { crate::ffi::diting_rule_core_free(pointer, out_len) };

        diting_rule_core_stream_free(handle);

        for forged in [0, handle, u64::MAX] {
            let mut out_len = usize::MAX;
            let pointer = unsafe { diting_rule_core_stream_next(forged, &mut out_len) };
            assert!(pointer.is_null());
            assert_eq!(out_len, 0);
        }
        diting_rule_core_stream_free(handle);
    }

    #[test]
    fn invalid_utf8_does_not_open_a_stream() {
        let bytes = [0xFF_u8];
        let handle = unsafe { diting_rule_core_stream_begin(bytes.as_ptr(), bytes.len(), 1) };
        assert_eq!(handle, 0);
    }
}
