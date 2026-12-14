use std::slice;

mod registry;

pub use registry::{free_handle, with_handle, with_locked_handle, HandleRegistry};

pub const STATUS_OK: u32 = 0;
pub const STATUS_BAD_ARGUMENT: u32 = 1;

/// Reads an input buffer, treating a null pointer or a zero length as empty.
///
/// # Safety
///
/// If `text` is non-null and `len` is non-zero, `text` must point to `len`
/// readable bytes that remain valid for the returned slice's lifetime. The
/// caller must choose a lifetime that does not outlive that allocation.
#[must_use]
pub unsafe fn input_at<'a>(text: *const u8, len: usize) -> &'a [u8] {
    if text.is_null() || len == 0 {
        &[]
    } else {
        // SAFETY: The caller guarantees that non-null `text` points to `len`
        // readable bytes for the lifetime selected for the returned slice.
        unsafe { slice::from_raw_parts(text, len) }
    }
}

/// Returns a borrowed byte slice, or `None` when a non-empty input is null.
///
/// A zero length is accepted for any pointer and produces an empty slice.
///
/// # Safety
///
/// When `length` is non-zero, `pointer` must point to `length` readable bytes
/// that remain valid for the returned slice's lifetime. The caller must choose
/// a lifetime that does not outlive that allocation.
pub unsafe fn bytes_argument<'a>(pointer: *const u8, length: usize) -> Option<&'a [u8]> {
    if length == 0 {
        return Some(&[]);
    }
    if pointer.is_null() {
        return None;
    }
    // SAFETY: The caller guarantees `pointer` is valid for `length` readable
    // bytes and the lifetime selected for the returned slice.
    Some(unsafe { slice::from_raw_parts(pointer, length) })
}

/// Returns a borrowed UTF-8 string, or `None` for null non-empty or invalid input.
///
/// A zero length is accepted for any pointer and produces an empty string.
///
/// # Safety
///
/// When `length` is non-zero, `pointer` must point to `length` readable bytes
/// that remain valid for the returned string's lifetime. The caller must choose
/// a lifetime that does not outlive that allocation.
pub unsafe fn text_argument<'a>(pointer: *const u8, length: usize) -> Option<&'a str> {
    // SAFETY: The caller guarantees the pointer and length validity required by
    // `bytes_argument`; UTF-8 validation is performed before creating `&str`.
    std::str::from_utf8(unsafe { bytes_argument(pointer, length)? }).ok()
}

/// Transfers a byte vector to the caller through output pointers.
///
/// On success, the caller owns the returned allocation and must release it with
/// [`free_owned`] using the exact length written to `out_len`. If either output
/// pointer is null, returns [`STATUS_BAD_ARGUMENT`] and drops `bytes` normally.
/// An empty vector is a successful zero-length result; its pointer may be
/// non-null and must still be released with length zero.
///
/// # Safety
///
/// `out` and `out_len` must be non-null, properly aligned, writable pointers to
/// their respective types. They must refer to non-overlapping storage.
pub unsafe fn write_owned(bytes: Vec<u8>, out: *mut *mut u8, out_len: *mut usize) -> u32 {
    if out.is_null() || out_len.is_null() {
        return STATUS_BAD_ARGUMENT;
    }
    let mut boxed = bytes.into_boxed_slice();
    let length = boxed.len();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    // SAFETY: The caller guarantees both output pointers are writable, aligned,
    // and non-overlapping; null pointers were rejected above.
    unsafe {
        *out = pointer;
        *out_len = length;
    }
    STATUS_OK
}

/// Releases a byte allocation transferred by this crate.
///
/// A null pointer is a no-op regardless of `length`. A non-null pointer,
/// including a zero-length allocation pointer, is reconstructed as a boxed
/// slice and deallocated.
///
/// # Safety
///
/// For a non-null `pointer`, it must be the live allocation pointer returned by
/// [`write_owned`], [`into_buffer`], or [`alloc_zeroed`], and `length` must be
/// exactly the length used to create that allocation. It must not have already
/// been freed or otherwise be used or freed concurrently.
pub unsafe fn free_owned(pointer: *mut u8, length: usize) {
    if pointer.is_null() {
        return;
    }
    // SAFETY: The caller guarantees that this is the original allocation and
    // supplies the exact slice length required to reconstruct its Box.
    drop(unsafe { Box::from_raw(std::ptr::slice_from_raw_parts_mut(pointer, length)) });
}

/// Allocates a zero-initialized byte buffer for an FFI caller.
///
/// Returns null for `size == 0`; otherwise returns a pointer to `size` writable
/// bytes. The caller must release a non-null pointer with [`free_owned`] and
/// that same `size`.
#[must_use]
pub fn alloc_zeroed(size: usize) -> *mut u8 {
    if size == 0 {
        return std::ptr::null_mut();
    }
    let mut boxed = vec![0u8; size].into_boxed_slice();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    pointer
}

/// Converts a vector into a raw buffer and transfers its allocation to the caller.
///
/// The caller owns the returned allocation and must release it with
/// [`free_owned`] using the returned length. Empty vectors produce a zero-length
/// allocation whose pointer must still be passed back with that length.
#[must_use]
pub fn into_buffer(bytes: Vec<u8>) -> (*mut u8, usize) {
    let mut boxed = bytes.into_boxed_slice();
    let length = boxed.len();
    let pointer = boxed.as_mut_ptr();
    std::mem::forget(boxed);
    (pointer, length)
}

/// Returns an optional response buffer and writes its length to `out_len`.
///
/// `Some(bytes)` transfers the allocation to the caller, who must free the
/// returned pointer with [`free_owned`] and the written length. `None` produces
/// a null pointer and writes zero. A zero-length `Some` can also return a
/// non-null pointer with length zero. If `out_len` is null, returns null without
/// transferring any allocation.
///
/// # Safety
///
/// `out_len` must be non-null, properly aligned, writable storage for a `usize`.
pub unsafe fn respond(bytes: Option<Vec<u8>>, out_len: *mut usize) -> *mut u8 {
    if out_len.is_null() {
        return std::ptr::null_mut();
    }
    match bytes {
        Some(bytes) => {
            let (pointer, length) = into_buffer(bytes);
            // SAFETY: The caller guarantees `out_len` is writable and aligned;
            // null was rejected above.
            unsafe { *out_len = length };
            pointer
        }
        None => {
            // SAFETY: The caller guarantees `out_len` is writable and aligned;
            // null was rejected above.
            unsafe { *out_len = 0 };
            std::ptr::null_mut()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::{
        alloc_zeroed, bytes_argument, free_owned, input_at, into_buffer, respond, text_argument,
        write_owned, STATUS_BAD_ARGUMENT, STATUS_OK,
    };

    #[test]
    fn input_helpers_preserve_null_and_zero_length_contracts() {
        // SAFETY: Null and zero-length inputs do not get dereferenced.
        assert_eq!(unsafe { input_at(std::ptr::null(), 5) }, &[]);
        // SAFETY: A zero length does not dereference the dangling pointer.
        assert_eq!(
            unsafe { bytes_argument(std::ptr::dangling::<u8>(), 0) },
            Some(&[][..])
        );
        // SAFETY: A zero length does not dereference the dangling pointer.
        assert_eq!(
            unsafe { text_argument(std::ptr::dangling::<u8>(), 0) },
            Some("")
        );
        // SAFETY: Null with a non-zero length returns None without dereferencing.
        assert_eq!(unsafe { bytes_argument(std::ptr::null(), 1) }, None);
        // SAFETY: Null with a non-zero length returns None without dereferencing.
        assert_eq!(unsafe { text_argument(std::ptr::null(), 1) }, None);
    }

    #[test]
    fn owned_buffer_roundtrips_with_matching_length() {
        let (pointer, length) = into_buffer(vec![1, 2, 3]);
        assert_eq!(length, 3);
        // SAFETY: `pointer` refers to the just-created allocation and `length`
        // is its exact length; exclusive ownership is retained by this test.
        assert_eq!(
            unsafe { std::slice::from_raw_parts(pointer, length) },
            &[1, 2, 3]
        );
        // SAFETY: This is the original live allocation and exact length.
        unsafe { free_owned(pointer, length) };
    }

    #[test]
    fn write_owned_reports_bad_outputs_without_transfer() {
        let mut pointer = std::ptr::null_mut();
        let mut length = usize::MAX;
        // SAFETY: Both output slots are aligned and writable.
        assert_eq!(
            unsafe { write_owned(vec![4], &mut pointer, &mut length) },
            STATUS_OK
        );
        assert_eq!(length, 1);
        // SAFETY: `pointer` and `length` came from the successful transfer above.
        unsafe { free_owned(pointer, length) };
        // SAFETY: Null is rejected before either output is accessed.
        assert_eq!(
            unsafe { write_owned(vec![5], std::ptr::null_mut(), &mut length) },
            STATUS_BAD_ARGUMENT
        );
    }

    #[test]
    fn zeroed_allocation_is_released_with_original_size() {
        assert!(alloc_zeroed(0).is_null());
        let pointer = alloc_zeroed(4);
        assert!(!pointer.is_null());
        // SAFETY: `alloc_zeroed(4)` created four writable bytes still owned here.
        assert_eq!(
            unsafe { std::slice::from_raw_parts(pointer, 4) },
            &[0, 0, 0, 0]
        );
        // SAFETY: This is the original allocation and exact size.
        unsafe { free_owned(pointer, 4) };
    }

    #[test]
    fn respond_writes_null_and_zero_for_absent_payload() {
        let mut length = usize::MAX;
        // SAFETY: `length` is aligned writable storage.
        assert!(unsafe { respond(None, &mut length) }.is_null());
        assert_eq!(length, 0);
        // SAFETY: Null is rejected without dereferencing.
        assert!(unsafe { respond(Some(vec![1]), std::ptr::null_mut()) }.is_null());
    }
}
