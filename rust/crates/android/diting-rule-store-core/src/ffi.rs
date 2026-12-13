use serde_json::{json, Value};

use crate::identity::{identity, parse_flavor, predicate, rewrite_target_type};
use crate::import::{
    batches_json, commit_source_plan, import_plan, page_query, plan_json, remove_source_plan,
    set_source_enabled_plan, summary, tables_plan,
};
use crate::probe::{flag, integer, list, text};
use crate::rows::{rule_from_joined, rule_from_sources, subscriptions};

pub const ABI_VERSION: u32 = 1;

const MAGIC: u32 = u32::from_le_bytes(*b"DRS1");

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

fn payload(answer: Value) -> Vec<u8> {
    let mut bytes = header();
    bytes.extend_from_slice(answer.to_string().as_bytes());
    bytes
}

/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero.
unsafe fn call(
    text: *const u8,
    len: usize,
    handler: fn(&Value) -> Option<Value>,
) -> Option<Vec<u8>> {
    let request: Value = serde_json::from_slice(input_at(text, len)).ok()?;
    Some(payload(handler(&request)?))
}

#[no_mangle]
pub extern "C" fn diting_rule_store_core_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub extern "C" fn diting_rule_store_core_alloc(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

/// Releases a buffer returned by the row or plan entry points.
///
/// # Safety
///
/// `pointer` must be null or a buffer previously returned by this crate with
/// exactly `size` bytes, and it must not have been released before.
#[no_mangle]
pub unsafe extern "C" fn diting_rule_store_core_free(pointer: *mut u8, size: usize) {
    if pointer.is_null() || size == 0 {
        return;
    }
    drop(Box::from_raw(std::ptr::slice_from_raw_parts_mut(
        pointer, size,
    )));
}

/// Maps rule rows against their subscriptions.
///
/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero. `out_len` must be a valid, writable, aligned
/// `*mut usize`. The returned buffer is released with
/// [`diting_rule_store_core_free`].
#[no_mangle]
pub unsafe extern "C" fn diting_rule_store_core_rows(
    text: *const u8,
    len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    respond(call(text, len, rows), out_len)
}

/// Plans one rule-store mutation, query, or identity operation.
///
/// # Safety
///
/// `text` must point to `len` readable bytes for the duration of the call, or
/// be null when `len` is zero. `out_len` must be a valid, writable, aligned
/// `*mut usize`. The returned buffer is released with
/// [`diting_rule_store_core_free`].
#[no_mangle]
pub unsafe extern "C" fn diting_rule_store_core_plan(
    text: *const u8,
    len: usize,
    out_len: *mut usize,
) -> *mut u8 {
    respond(call(text, len, plan), out_len)
}

fn rows(request: &Value) -> Option<Value> {
    let kind = text(request, "kind").unwrap_or_else(|| String::from("block"));
    let names = subscriptions(request);
    let joined = list(request, "joined");
    let rules = if !joined.is_empty() {
        rule_from_joined(&kind, joined, &names)
    } else {
        rule_from_sources(
            &kind,
            list(request, "rules"),
            list(request, "sources"),
            &names,
        )
    };
    Some(json!({"rules": rules}))
}

fn plan(request: &Value) -> Option<Value> {
    let operation = text(request, "op").unwrap_or_default();
    Some(match operation.as_str() {
        "import" => {
            let parsed = crate::probe::get(request, "parsed")?;
            let source = text(request, "source").unwrap_or_default();
            let kind = text(request, "kind").unwrap_or_else(|| String::from("domain"));
            let plan = import_plan(
                parsed,
                &source,
                &kind,
                flag(request, "enabled").unwrap_or(true),
                integer(request, "chunkSize").unwrap_or(1000).max(1) as usize,
                integer(request, "nowMs").unwrap_or_default(),
            );
            json!({"batches": batches_json(&plan.batches), "summary": summary(&plan)})
        }
        "removeSource" => {
            let source = text(request, "source").unwrap_or_default();
            plan_json(&remove_source_plan(&source))
        }
        "commitSource" => {
            let staging = text(request, "staging").unwrap_or_default();
            let source = text(request, "source").unwrap_or_default();
            plan_json(&commit_source_plan(
                &staging,
                &source,
                flag(request, "enabled").unwrap_or(true),
            ))
        }
        "setSourceEnabled" => {
            let source = text(request, "source").unwrap_or_default();
            plan_json(&set_source_enabled_plan(
                &source,
                flag(request, "enabled").unwrap_or(false),
            ))
        }
        "identity" => {
            let rule = crate::probe::get(request, "rule")?;
            let package = text(request, "package");
            let kind = text(request, "kind").unwrap_or_else(|| String::from("block"));
            let built = identity(
                &kind,
                parse_flavor(&text(request, "flavor").unwrap_or_default()),
                rule,
                package.as_deref(),
                integer(request, "nowMs").unwrap_or_default(),
            );
            json!({
                "table": built.table,
                "sourceTable": built.source_table,
                "targetType": built.target_type.as_str(),
                "where": built.where_sql,
                "args": built.args,
                "row": Value::Object(built.row),
            })
        }
        "pageQuery" => page_query(
            &text(request, "kind").unwrap_or_else(|| String::from("block")),
            integer(request, "beforeId"),
            integer(request, "limit"),
        ),
        "predicate" => {
            let (where_sql, args) = predicate(
                &text(request, "name").unwrap_or_default(),
                &text(request, "package").unwrap_or_default(),
            );
            json!({"where": where_sql, "args": args})
        }
        "tables" => tables_plan(),
        "targetType" => json!({
            "type": rewrite_target_type(text(request, "target").as_deref()).as_str(),
        }),
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn header_carries_magic_and_version() {
        let bytes = header();
        assert_eq!(&bytes[0..4], b"DRS1");
        assert_eq!(
            u32::from_le_bytes([bytes[4], bytes[5], bytes[6], bytes[7]]),
            ABI_VERSION
        );
    }

    #[test]
    fn an_unknown_operation_is_rejected() {
        let request = b"{\"op\":\"nope\"}";
        let mut length = 3usize;
        let pointer =
            unsafe { diting_rule_store_core_plan(request.as_ptr(), request.len(), &mut length) };
        assert!(pointer.is_null());
        assert_eq!(length, 0);
    }

    #[test]
    fn rows_round_trip_through_the_boundary() {
        let request = json!({
            "kind": "block",
            "subscriptions": [{"id": 4, "name": "订阅A"}],
            "joined": [
                {"id": 9, "pattern": "a.test", "enabled": 1, "important": 0,
                 "sourceName": "sub_4", "sourceEnabled": 1},
                {"id": 9, "pattern": "a.test", "enabled": 1, "important": 0,
                 "sourceName": "useradd", "sourceEnabled": 1},
            ],
        })
        .to_string();
        let mut length = 0usize;
        let pointer =
            unsafe { diting_rule_store_core_rows(request.as_ptr(), request.len(), &mut length) };
        assert!(!pointer.is_null());
        let bytes = unsafe { std::slice::from_raw_parts(pointer, length) }.to_vec();
        unsafe { diting_rule_store_core_free(pointer, length) };
        let answer: Value = serde_json::from_slice(&bytes[8..]).expect("json");
        assert_eq!(answer["rules"][0]["subscriptionName"], json!("订阅A"));
        assert_eq!(answer["rules"][0]["source"], json!("subscription"));
    }

    #[test]
    fn target_type_is_reported_for_a_single_target() {
        for (target, expected) in [
            ("1.1.1.1", "IPv4"),
            ("::1", "IPv6"),
            ("a.test", "CNAME"),
            ("", "CNAME"),
        ] {
            let request = json!({"op": "targetType", "target": target}).to_string();
            let mut length = 0usize;
            let pointer = unsafe {
                diting_rule_store_core_plan(request.as_ptr(), request.len(), &mut length)
            };
            let bytes = unsafe { std::slice::from_raw_parts(pointer, length) }.to_vec();
            unsafe { diting_rule_store_core_free(pointer, length) };
            let answer: Value = serde_json::from_slice(&bytes[8..]).expect("json");
            assert_eq!(answer["type"], json!(expected), "target {target}");
        }
    }
}
