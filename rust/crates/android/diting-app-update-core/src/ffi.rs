use serde_json::{json, Value};

use crate::parse::{is_newer_version, parse_latest_release};
use crate::status::status_message;

pub const ABI_VERSION: u32 = 1;

const MAGIC: u32 = u32::from_le_bytes(*b"DUP1");

fn header() -> Vec<u8> {
    let mut bytes = Vec::with_capacity(8);
    bytes.extend_from_slice(&MAGIC.to_le_bytes());
    bytes.extend_from_slice(&ABI_VERSION.to_le_bytes());
    bytes
}

fn into_buffer(bytes: Vec<u8>) -> (*mut u8, usize) {
    let mut boxed = bytes.into_boxed_slice();
    let length = boxed.len();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    (pointer, length)
}

/// # Safety
///
/// `out_len` must be null or a valid, writable, aligned `*mut usize`.
unsafe fn respond(bytes: Option<Vec<u8>>, out_len: *mut usize) -> *mut u8 {
    if out_len.is_null() {
        return std::ptr::null_mut();
    }
    match bytes {
        Some(bytes) => {
            let (pointer, length) = into_buffer(bytes);
            *out_len = length;
            pointer
        }
        None => {
            *out_len = 0;
            std::ptr::null_mut()
        }
    }
}

/// # Safety
///
/// When `len` is non-zero, `text` must point to `len` readable bytes that stay
/// valid for the lifetime chosen by the caller.
unsafe fn input_at<'a>(text: *const u8, len: usize) -> &'a [u8] {
    if text.is_null() || len == 0 {
        &[]
    } else {
        std::slice::from_raw_parts(text, len)
    }
}

fn payload_of(answer: Value) -> Vec<u8> {
    let mut bytes = header();
    bytes.extend_from_slice(answer.to_string().as_bytes());
    bytes
}

fn handle_operation(request: &Value) -> Option<Value> {
    match request.get("op")?.as_str()? {
        "parseLatestRelease" => Some(parse_latest_release(
            request.get("payload")?.as_str()?,
            request.get("currentVersion")?.as_str()?,
        )),
        "isNewerVersion" => Some(json!({
            "value": is_newer_version(
                request.get("remote")?.as_str()?,
                request.get("current")?.as_str()?,
            ),
        })),
        "statusMessage" => Some(status_message(
            request.get("status")?.as_i64()?,
            request.get("body")?.as_str()?,
        )),
        _ => None,
    }
}

/// Handles one version or release-status request.
///
/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero. `out_len` must be a valid, writable, aligned
/// `*mut usize`. The returned buffer is released with
/// [`diting_app_update_core_free`] and the length it wrote.
#[no_mangle]
pub unsafe extern "C" fn diting_app_update_core_call(
    text: *const u8,
    len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    let request: Option<Value> = serde_json::from_slice(input_at(text, len)).ok();
    let answer = request.as_ref().and_then(handle_operation).map(payload_of);
    respond(answer, out_len)
}

#[no_mangle]
pub extern "C" fn diting_app_update_core_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub extern "C" fn diting_app_update_core_alloc(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

/// Releases a buffer returned by [`diting_app_update_core_call`] or
/// [`diting_app_update_core_alloc`].
///
/// # Safety
///
/// `pointer` must be null or a buffer previously returned by this crate with
/// exactly `size` bytes, and it must not have been released before.
#[no_mangle]
pub unsafe extern "C" fn diting_app_update_core_free(pointer: *mut u8, size: usize) {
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
        let parsed = handle_operation(&json!({
            "op": "parseLatestRelease",
            "payload": r#"{"tag_name":"v2.0.0","assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]}"#,
            "currentVersion": "1.0.0",
        }))
        .unwrap();
        assert_eq!(parsed["kind"], "available");
        assert_eq!(
            handle_operation(&json!({
                "op": "isNewerVersion",
                "remote": "1.2",
                "current": "1.1",
            }))
            .unwrap()["value"],
            true
        );
        assert_eq!(
            handle_operation(&json!({
                "op": "statusMessage",
                "status": 404,
                "body": "",
            }))
            .unwrap()["kind"],
            "notFound"
        );
        assert!(handle_operation(&json!({ "op": "nope" })).is_none());
    }
}
