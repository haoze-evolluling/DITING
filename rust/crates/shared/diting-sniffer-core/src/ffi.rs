// FFI boundary: the raw-pointer contract is uniform here - handles come from the matching
// `*_new` (or are null), payload buffers stay readable for their length, and out-buffers are
// released by the caller with the matching `*_free_bytes` - so it is documented once per module
// instead of repeating a `# Safety` section on every entry point.
#![allow(clippy::missing_safety_doc)]

use diting_ffi_core::{bytes_argument, free_owned, write_owned};

use crate::classify;
use crate::payload::encode;

pub const ABI_VERSION: u32 = 1;

const STATUS_BAD_ARGUMENT: u32 = 1;

#[cfg(test)]
const STATUS_OK: u32 = 0;

#[no_mangle]
pub extern "C" fn diting_sniffer_abi_version() -> u32 {
    ABI_VERSION
}

#[no_mangle]
pub unsafe extern "C" fn diting_sniffer_classify(
    data: *const u8,
    length: usize,
    out: *mut *mut u8,
    out_len: *mut usize,
) -> u32 {
    let Some(data) = bytes_argument(data, length) else {
        return STATUS_BAD_ARGUMENT;
    };
    let sniffed = classify(data);
    write_owned(encode(sniffed.kind as u8, &sniffed.host), out, out_len)
}

#[no_mangle]
pub unsafe extern "C" fn diting_sniffer_free_bytes(pointer: *mut u8, length: usize) {
    free_owned(pointer, length);
}

#[cfg(test)]
mod tests;
