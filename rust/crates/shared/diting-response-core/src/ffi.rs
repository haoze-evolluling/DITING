// FFI boundary: the raw-pointer contract is uniform here - handles come from the matching
// `*_new` (or are null), payload buffers stay readable for their length, and out-buffers are
// released by the caller with the matching `*_free_bytes` - so it is documented once per module
// instead of repeating a `# Safety` section on every entry point.
#![allow(clippy::missing_safety_doc)]

use serde_json::{json, Value};

use diting_ffi_core::{alloc_zeroed, free_owned, respond};

use crate::chain::{self, DEFAULT_MAX_DEPTH};

pub const ABI_VERSION: u32 = 1;

const MAGIC: u32 = u32::from_le_bytes(*b"DRC1");

fn text_list(value: Option<&Value>) -> Vec<String> {
    value
        .and_then(Value::as_array)
        .map(|items| {
            items
                .iter()
                .filter_map(Value::as_str)
                .map(str::to_string)
                .collect()
        })
        .unwrap_or_default()
}

fn handle_operation(request: &Value) -> Option<Value> {
    match request.get("op")?.as_str()? {
        "response.plan" => {
            let names = text_list(request.get("names"));
            let max_depth = request
                .get("maxDepth")
                .and_then(Value::as_u64)
                .map(|n| n as usize)
                .unwrap_or(DEFAULT_MAX_DEPTH);
            let plan = chain::plan(&names, max_depth);
            Some(json!({
                "targets": plan.targets,
                "truncated": plan.truncated,
                "cycle": plan.cycle,
            }))
        }
        _ => None,
    }
}

fn header() -> Vec<u8> {
    let mut bytes = Vec::with_capacity(8);
    bytes.extend_from_slice(&MAGIC.to_le_bytes());
    bytes.extend_from_slice(&ABI_VERSION.to_le_bytes());
    bytes
}

fn payload(answer: Value) -> Vec<u8> {
    let mut bytes = header();
    bytes.extend_from_slice(answer.to_string().as_bytes());
    bytes
}

#[no_mangle]
pub unsafe extern "C" fn diting_response_core_call(
    text: *const u8,
    len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    let input = if text.is_null() || len == 0 {
        &[]
    } else {
        std::slice::from_raw_parts(text, len)
    };
    let request: Option<Value> = serde_json::from_slice(input).ok();
    let answer = request.as_ref().and_then(handle_operation).map(payload);
    respond(answer, out_len)
}

#[no_mangle]
pub extern "C" fn diting_response_core_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub extern "C" fn diting_response_core_alloc(size: usize) -> *mut u8 {
    alloc_zeroed(size)
}

#[no_mangle]
pub unsafe extern "C" fn diting_response_core_free(pointer: *mut u8, size: usize) {
    free_owned(pointer, size);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rejects_unknown_op() {
        assert!(handle_operation(&json!({ "op": "nope" })).is_none());
    }

    #[test]
    fn plans_targets() {
        let request = json!({
            "op": "response.plan",
            "names": ["a.example", "b.example", "a.example"],
            "maxDepth": 8
        });
        let answer = handle_operation(&request).unwrap();
        assert_eq!(answer["targets"], json!(["a.example", "b.example"]));
        assert_eq!(answer["cycle"], json!(true));
    }

    #[test]
    fn ffi_round_trip() {
        let request = json!({
            "op": "response.plan",
            "names": ["one.example", "two.example"],
        })
        .to_string();
        let mut out_len = 0usize;
        let pointer =
            unsafe { diting_response_core_call(request.as_ptr(), request.len(), &mut out_len) };
        assert!(!pointer.is_null());
        let bytes = unsafe { std::slice::from_raw_parts(pointer, out_len) };
        assert_eq!(&bytes[0..4], b"DRC1");
        let value: Value = serde_json::from_slice(&bytes[8..]).unwrap();
        assert_eq!(value["targets"], json!(["one.example", "two.example"]));
        unsafe { diting_response_core_free(pointer, out_len) };
    }
}
