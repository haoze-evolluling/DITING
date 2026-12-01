// FFI boundary: the raw-pointer contract is uniform here - handles come from the matching
// `*_new` (or are null), payload buffers stay readable for their length, and out-buffers are
// released by the caller with the matching `*_free_bytes` - so it is documented once per module
// instead of repeating a `# Safety` section on every entry point.
#![allow(clippy::missing_safety_doc)]

use serde_json::Value;

use diting_ffi_core::{alloc_zeroed, free_owned, respond};

use crate::{catalog, expand};

pub const ABI_VERSION: u32 = 1;

const MAGIC: u32 = u32::from_le_bytes(*b"DSV1");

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
        "services.catalog" => Some(catalog::catalog_json()),
        "services.expand" => {
            let ids = text_list(request.get("serviceIds"));
            let kind = request
                .get("kind")
                .and_then(Value::as_str)
                .unwrap_or("block");
            Some(expand::expand(&ids, kind))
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
pub unsafe extern "C" fn diting_services_core_call(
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
pub extern "C" fn diting_services_core_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub extern "C" fn diting_services_core_alloc(size: usize) -> *mut u8 {
    alloc_zeroed(size)
}

#[no_mangle]
pub unsafe extern "C" fn diting_services_core_free(pointer: *mut u8, size: usize) {
    free_owned(pointer, size);
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn rejects_unknown_op() {
        assert!(handle_operation(&json!({ "op": "nope" })).is_none());
    }

    #[test]
    fn catalog_lists_groups() {
        let answer = handle_operation(&json!({ "op": "services.catalog" })).unwrap();
        assert!(answer["services"].as_array().unwrap().len() >= 10);
        assert_eq!(answer["categories"][0], json!("social"));
    }

    #[test]
    fn expand_round_trip() {
        let request =
            json!({ "op": "services.expand", "serviceIds": ["youtube"], "kind": "block" });
        let answer = handle_operation(&request).unwrap();
        assert_eq!(answer["kind"], json!("block"));
        assert_eq!(answer["count"], json!(8));
    }
}
