use std::sync::OnceLock;

use diting_ffi_core::HandleRegistry;

use crate::ffi::{into_buffer, write_u32, NONE_LEN};
use crate::search::RuleSearchIndex;

pub const SEARCH_ABI_VERSION: u32 = 1;

const BUILD_MAGIC: u32 = u32::from_le_bytes(*b"DRS1");
const RESULT_MAGIC: u32 = u32::from_le_bytes(*b"DRQ1");

const MIN_ROW_BYTES: usize = 8;

static INDEXES: OnceLock<HandleRegistry<RuleSearchIndex>> = OnceLock::new();

fn index_registry() -> &'static HandleRegistry<RuleSearchIndex> {
    INDEXES.get_or_init(HandleRegistry::new)
}

pub fn register(index: RuleSearchIndex) -> u64 {
    index_registry().insert(index)
}

fn with_index<R>(handle: u64, body: impl FnOnce(&RuleSearchIndex) -> R) -> Option<R> {
    let index = index_registry().get(handle)?;
    Some(body(&index))
}

pub fn unregister(handle: u64) -> bool {
    index_registry().remove(handle).is_some()
}

#[cfg(test)]
fn live_handles() -> usize {
    index_registry().len()
}

struct Reader<'a> {
    bytes: &'a [u8],
    offset: usize,
}

impl<'a> Reader<'a> {
    fn u32(&mut self) -> Option<u32> {
        let end = self.offset.checked_add(4)?;
        let slice = self.bytes.get(self.offset..end)?;
        self.offset = end;
        Some(u32::from_le_bytes(slice.try_into().ok()?))
    }

    fn required_str(&mut self) -> Option<&'a str> {
        let length = self.u32()?;
        if length == NONE_LEN {
            return None;
        }
        self.text(length as usize)
    }

    fn optional_str(&mut self) -> Option<Option<&'a str>> {
        let length = self.u32()?;
        if length == NONE_LEN {
            return Some(None);
        }
        Some(Some(self.text(length as usize)?))
    }

    fn text(&mut self, length: usize) -> Option<&'a str> {
        let end = self.offset.checked_add(length)?;
        let slice = self.bytes.get(self.offset..end)?;
        self.offset = end;
        std::str::from_utf8(slice).ok()
    }
}

pub fn decode_build_payload(payload: &[u8]) -> Option<RuleSearchIndex> {
    let mut reader = Reader {
        bytes: payload,
        offset: 0,
    };
    if reader.u32()? != BUILD_MAGIC || reader.u32()? != SEARCH_ABI_VERSION {
        return None;
    }
    let rows = reader.u32()? as usize;
    if rows > payload.len() / MIN_ROW_BYTES {
        return None;
    }
    let mut index = RuleSearchIndex::with_capacity(rows);
    for _ in 0..rows {
        let pattern = reader.required_str()?;
        let target = reader.optional_str()?;
        index.push(pattern, target);
    }
    Some(index)
}

pub fn encode_hits(hits: &[u32]) -> Vec<u8> {
    let mut buffer = Vec::with_capacity(12 + hits.len() * 4);
    write_u32(&mut buffer, RESULT_MAGIC);
    write_u32(&mut buffer, SEARCH_ABI_VERSION);
    write_u32(&mut buffer, hits.len() as u32);
    for hit in hits {
        write_u32(&mut buffer, *hit);
    }
    buffer
}

/// # Safety
///
/// When `len` is non-zero, `pointer` must point to `len` readable bytes that
/// stay valid for the lifetime chosen by the caller.
unsafe fn input<'a>(pointer: *const u8, len: usize) -> &'a [u8] {
    if pointer.is_null() || len == 0 {
        &[]
    } else {
        std::slice::from_raw_parts(pointer, len)
    }
}

#[no_mangle]
pub extern "C" fn diting_rule_core_search_abi_version() -> u32 {
    SEARCH_ABI_VERSION
}

/// Builds a search index and returns its opaque handle.
///
/// Returns zero when the payload is malformed.
///
/// # Safety
///
/// `payload` must point to `len` readable bytes for the duration of the call,
/// or be null when `len` is zero.
#[no_mangle]
pub unsafe extern "C" fn diting_rule_core_search_build(payload: *const u8, len: usize) -> u64 {
    let built = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let index = decode_build_payload(input(payload, len))?;
        Some(register(index))
    }));
    match built {
        Ok(Some(handle)) if handle != 0 => handle,
        _ => 0,
    }
}

/// Queries an index built by [`diting_rule_core_search_build`].
///
/// Unknown, forged, or released handles yield a null pointer and a zero
/// length.
///
/// # Safety
///
/// `needle` must point to `needle_len` readable bytes for the duration of the
/// call, or be null when `needle_len` is zero. `out_len` must be a valid,
/// writable, aligned `*mut usize`. The returned buffer is released with
/// [`crate::ffi::diting_rule_core_free`].
#[no_mangle]
pub unsafe extern "C" fn diting_rule_core_search_query(
    handle: u64,
    needle: *const u8,
    needle_len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    if out_len.is_null() {
        return std::ptr::null_mut();
    }
    *out_len = 0;
    let queried = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let needle = std::str::from_utf8(input(needle, needle_len)).ok()?;
        let hits = with_index(handle, |index| index.matching(needle))?;
        Some(encode_hits(&hits))
    }));
    match queried {
        Ok(Some(buffer)) => {
            let (pointer, length) = into_buffer(buffer);
            *out_len = length;
            pointer
        }
        _ => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "C" fn diting_rule_core_search_free_index(handle: u64) -> u32 {
    u32::from(unregister(handle))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn build_payload(rows: &[(&str, Option<&str>)]) -> Vec<u8> {
        let mut payload = Vec::new();
        write_u32(&mut payload, BUILD_MAGIC);
        write_u32(&mut payload, SEARCH_ABI_VERSION);
        write_u32(&mut payload, rows.len() as u32);
        for (pattern, target) in rows {
            crate::ffi::write_str(&mut payload, pattern);
            crate::ffi::write_opt_str(&mut payload, *target);
        }
        payload
    }

    fn decode_hits(payload: &[u8]) -> Vec<u32> {
        let mut reader = Reader {
            bytes: payload,
            offset: 0,
        };
        assert_eq!(reader.u32().unwrap(), RESULT_MAGIC);
        assert_eq!(reader.u32().unwrap(), SEARCH_ABI_VERSION);
        let count = reader.u32().unwrap();
        (0..count).map(|_| reader.u32().unwrap()).collect()
    }

    #[test]
    fn payload_round_trip_returns_row_indices() {
        let payload = build_payload(&[
            ("||ads.example.com^", None),
            ("||safe.example.com^", Some("0.0.0.0")),
        ]);
        let index = decode_build_payload(&payload).expect("payload decodes");
        assert_eq!(index.len(), 2);
        assert_eq!(
            decode_hits(&encode_hits(&index.matching("example"))),
            vec![0, 1]
        );
        assert_eq!(
            decode_hits(&encode_hits(&index.matching("0.0.0.0"))),
            vec![1]
        );
    }

    #[test]
    fn malformed_payloads_are_rejected() {
        let good = build_payload(&[("||ads.example.com^", None)]);
        assert!(decode_build_payload(&good).is_some());

        let mut wrong_magic = good.clone();
        wrong_magic[0] ^= 0xFF;
        assert!(decode_build_payload(&wrong_magic).is_none());

        let mut wrong_abi = good.clone();
        wrong_abi[4] = 0xFF;
        assert!(decode_build_payload(&wrong_abi).is_none());

        assert!(decode_build_payload(&good[..good.len() - 1]).is_none());

        let mut oversized = Vec::new();
        write_u32(&mut oversized, BUILD_MAGIC);
        write_u32(&mut oversized, SEARCH_ABI_VERSION);
        write_u32(&mut oversized, u32::MAX);
        assert!(decode_build_payload(&oversized).is_none());
    }

    #[test]
    fn handles_are_released() {
        let before = live_handles();
        let handle = register(RuleSearchIndex::default());
        assert_ne!(handle, 0);
        assert_eq!(live_handles(), before + 1);
        assert_eq!(with_index(handle, |index| index.len()), Some(0));
        assert!(unregister(handle));
        assert_eq!(with_index(handle, |index| index.len()), None);
        assert!(!unregister(handle));
        assert_eq!(live_handles(), before);

        for forged in [0, handle, u64::MAX] {
            assert_eq!(with_index(forged, |index| index.len()), None);
        }
    }

    #[test]
    fn query_with_unknown_handles_fails_safely() {
        let needle = b"example";
        for forged in [0, u64::MAX] {
            let mut out_len = usize::MAX;
            let pointer = unsafe {
                diting_rule_core_search_query(forged, needle.as_ptr(), needle.len(), &mut out_len)
            };
            assert!(pointer.is_null());
            assert_eq!(out_len, 0);
        }
    }
}
