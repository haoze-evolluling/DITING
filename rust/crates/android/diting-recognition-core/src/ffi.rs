use serde_json::{json, Value};

use diting_ffi_core::{input_at, respond};

use crate::members::parse_members;
use crate::plan::plan;

pub const ABI_VERSION: u32 = 1;

const MAGIC: u32 = u32::from_le_bytes(*b"DRM1");

fn header() -> Vec<u8> {
    let mut bytes = Vec::with_capacity(8);
    bytes.extend_from_slice(&MAGIC.to_le_bytes());
    bytes.extend_from_slice(&ABI_VERSION.to_le_bytes());
    bytes
}

fn payload_of(answer: Value) -> Vec<u8> {
    let mut bytes = header();
    bytes.extend_from_slice(answer.to_string().as_bytes());
    bytes
}

fn handle_operation(request: &Value) -> Option<Value> {
    let plan = plan();
    match request.get("op")?.as_str()? {
        "plan" => Some(plan),
        "parse" => Some(parse_members(request.get("raw")?.as_str()?)),
        "avatarAccepted" => {
            let size = request.get("size")?.as_i64()?;
            let max = plan["maxAvatarBytes"].as_i64()?;
            Some(json!({ "value": size > 0 && size <= max }))
        }
        _ => None,
    }
}

/// Handles one member-list request.
///
/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero. `out_len` must be a valid, writable, aligned
/// `*mut usize`. The returned buffer is released with
/// [`diting_recognition_core_free`] and the length it wrote.
#[no_mangle]
pub unsafe extern "C" fn diting_recognition_core_call(
    text: *const u8,
    len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    let request: Option<Value> = serde_json::from_slice(input_at(text, len)).ok();
    let answer = request.as_ref().and_then(handle_operation).map(payload_of);
    respond(answer, out_len)
}

#[no_mangle]
pub extern "C" fn diting_recognition_core_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub extern "C" fn diting_recognition_core_alloc(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

/// Releases a buffer returned by [`diting_recognition_core_call`] or
/// [`diting_recognition_core_alloc`].
///
/// # Safety
///
/// `pointer` must be null or a buffer previously returned by this crate with
/// exactly `size` bytes, and it must not have been released before.
#[no_mangle]
pub unsafe extern "C" fn diting_recognition_core_free(pointer: *mut u8, size: usize) {
    if pointer.is_null() || size == 0 {
        return;
    }
    drop(Box::from_raw(std::ptr::slice_from_raw_parts_mut(
        pointer, size,
    )));
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn operations_are_dispatched() {
        assert!(handle_operation(&json!({ "op": "plan" })).is_some());
        let parsed = handle_operation(&json!({
            "op": "parse",
            "raw": r#"{"version":1,"sponsors":[]}"#,
        }))
        .unwrap();
        assert_eq!(parsed["ok"], true);
        assert_eq!(
            handle_operation(&json!({ "op": "avatarAccepted", "size": 1 })).unwrap()["value"],
            true
        );
        assert_eq!(
            handle_operation(&json!({ "op": "avatarAccepted", "size": 0 })).unwrap()["value"],
            false
        );
        assert_eq!(
            handle_operation(&json!({ "op": "avatarAccepted", "size": 1048577 })).unwrap()["value"],
            false
        );
        assert!(handle_operation(&json!({ "op": "nope" })).is_none());
    }
}
