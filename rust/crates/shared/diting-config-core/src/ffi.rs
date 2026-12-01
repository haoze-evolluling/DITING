// FFI boundary: the raw-pointer contract is uniform here - handles come from the matching
// `*_new` (or are null), payload buffers stay readable for their length, and out-buffers are
// released by the caller with the matching `*_free_bytes` - so it is documented once per module
// instead of repeating a `# Safety` section on every entry point.
#![allow(clippy::missing_safety_doc)]

use std::slice;

use diting_ffi_core::{free_owned, write_owned};

use crate::payload::{decode_request, encode_response, handle};

pub const ABI_VERSION: u32 = 1;

const STATUS_BAD_ARGUMENT: u32 = 1;
const STATUS_BAD_PAYLOAD: u32 = 2;

#[cfg(test)]
const STATUS_OK: u32 = 0;

#[no_mangle]
pub extern "C" fn diting_config_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub unsafe extern "C" fn diting_config_call(
    request: *const u8,
    request_len: usize,
    out: *mut *mut u8,
    out_len: *mut usize,
) -> u32 {
    if out.is_null() || out_len.is_null() || (request.is_null() && request_len != 0) {
        return STATUS_BAD_ARGUMENT;
    }
    let payload = if request_len == 0 {
        &[][..]
    } else {
        slice::from_raw_parts(request, request_len)
    };
    let Some(decoded) = decode_request(payload) else {
        return STATUS_BAD_PAYLOAD;
    };
    write_owned(encode_response(handle(decoded)), out, out_len)
}

#[no_mangle]
pub unsafe extern "C" fn diting_config_free_bytes(pointer: *mut u8, length: usize) {
    free_owned(pointer, length);
}

#[cfg(test)]
mod tests;
