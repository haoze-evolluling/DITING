//! C ABI 边界的通用编组工具：入参切片校验、拥有所有权的出参交接与释放。
//!
//! 各 crate 的 `ffi.rs` 只保留自己的导出符号与业务分派，指针契约统一在这里实现。
#![allow(clippy::missing_safety_doc)]

use std::slice;

pub const STATUS_OK: u32 = 0;
pub const STATUS_BAD_ARGUMENT: u32 = 1;

/// 空长度一律视为空切片；非空长度但空指针视为非法。
pub unsafe fn bytes_argument<'a>(pointer: *const u8, length: usize) -> Option<&'a [u8]> {
    if length == 0 {
        return Some(&[]);
    }
    if pointer.is_null() {
        return None;
    }
    Some(slice::from_raw_parts(pointer, length))
}

/// 在 `bytes_argument` 基础上要求合法 UTF-8。
pub unsafe fn text_argument<'a>(pointer: *const u8, length: usize) -> Option<&'a str> {
    std::str::from_utf8(bytes_argument(pointer, length)?).ok()
}

/// 把拥有所有权的字节交给调用方，由对应的 `*_free_bytes` 释放。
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

/// 释放由 `write_owned`、`into_buffer` 或 `alloc_zeroed` 交出的缓冲区。
pub unsafe fn free_owned(pointer: *mut u8, length: usize) {
    if pointer.is_null() {
        return;
    }
    drop(Box::from_raw(std::ptr::slice_from_raw_parts_mut(
        pointer, length,
    )));
}

/// 分配由调用方写入、随后用 `free_owned` 释放的零初始化缓冲区。
pub fn alloc_zeroed(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

/// 把拥有所有权的字节拆成指针与长度，供返回裸指针的调用约定使用。
pub unsafe fn into_buffer(bytes: Vec<u8>) -> (*mut u8, usize) {
    let mut boxed = bytes.into_boxed_slice();
    let length = boxed.len();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    (pointer, length)
}

/// `Option<Vec<u8>>` 形式的返回值：有内容时交接缓冲区，无内容时返回空指针。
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
