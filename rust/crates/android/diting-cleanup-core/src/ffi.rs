use serde_json::Value;

use diting_ffi_core::{input_at, respond};

use crate::plan;

pub const ABI_VERSION: u32 = 1;

const MAGIC: u32 = u32::from_le_bytes(*b"DCL1");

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
    match request.get("op")?.as_str()? {
        "plan" => Some(plan::plan()),
        _ => None,
    }
}

/// Returns the cleanup catalog for the requested operation.
///
/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero. `out_len` must be a valid, writable, aligned
/// `*mut usize`. The returned buffer is released with
/// [`diting_cleanup_core_free`] and the length it wrote.
#[no_mangle]
pub unsafe extern "C" fn diting_cleanup_core_call(
    text: *const u8,
    len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    let request: Option<Value> = serde_json::from_slice(input_at(text, len)).ok();
    let answer = request.as_ref().and_then(handle_operation).map(payload_of);
    respond(answer, out_len)
}

#[no_mangle]
pub extern "C" fn diting_cleanup_core_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub extern "C" fn diting_cleanup_core_alloc(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

/// Releases a buffer returned by [`diting_cleanup_core_call`] or
/// [`diting_cleanup_core_alloc`].
///
/// # Safety
///
/// `pointer` must be null or a buffer previously returned by this crate with
/// exactly `size` bytes, and it must not have been released before.
#[no_mangle]
pub unsafe extern "C" fn diting_cleanup_core_free(pointer: *mut u8, size: usize) {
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
    use serde_json::json;

    #[test]
    fn only_plan_is_accepted() {
        assert!(handle_operation(&json!({ "op": "plan" })).is_some());
        assert!(handle_operation(&json!({ "op": "nope" })).is_none());
        assert!(handle_operation(&json!({})).is_none());
    }
}
