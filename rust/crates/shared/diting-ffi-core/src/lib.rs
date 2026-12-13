#![allow(clippy::missing_safety_doc)]

use std::slice;

mod registry;

pub use registry::{free_handle, with_handle, with_locked_handle, HandleRegistry};

pub const STATUS_OK: u32 = 0;
pub const STATUS_BAD_ARGUMENT: u32 = 1;

/// Reads an input buffer, treating a null pointer or a zero length as empty.
///
/// # Safety
///
/// When `text` is non-null and `len` is non-zero, it must point to `len`
/// readable bytes that stay valid for the lifetime chosen by the caller.
#[must_use]
pub unsafe fn input_at<'a>(text: *const u8, len: usize) -> &'a [u8] {
    if text.is_null() || len == 0 {
        &[]
    } else {
        slice::from_raw_parts(text, len)
    }
}

pub unsafe fn bytes_argument<'a>(pointer: *const u8, length: usize) -> Option<&'a [u8]> {
    if length == 0 {
        return Some(&[]);
    }
    if pointer.is_null() {
        return None;
    }
    Some(slice::from_raw_parts(pointer, length))
}

pub unsafe fn text_argument<'a>(pointer: *const u8, length: usize) -> Option<&'a str> {
    std::str::from_utf8(bytes_argument(pointer, length)?).ok()
}

pub unsafe fn write_owned(bytes: Vec<u8>, out: *mut *mut u8, out_len: *mut usize) -> u32 {
    if out.is_null() || out_len.is_null() {
        return STATUS_BAD_ARGUMENT;
    }
    let mut boxed = bytes.into_boxed_slice();
    let length = boxed.len();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    *out = pointer;
    *out_len = length;
    STATUS_OK
}

pub unsafe fn free_owned(pointer: *mut u8, length: usize) {
    if pointer.is_null() {
        return;
    }
    drop(Box::from_raw(std::ptr::slice_from_raw_parts_mut(
        pointer, length,
    )));
}

pub fn alloc_zeroed(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

pub unsafe fn into_buffer(bytes: Vec<u8>) -> (*mut u8, usize) {
    let mut boxed = bytes.into_boxed_slice();
    let length = boxed.len();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    (pointer, length)
}

pub unsafe fn respond(bytes: Option<Vec<u8>>, out_len: *mut usize) -> *mut u8 {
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
