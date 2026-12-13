use super::*;

#[test]
fn u16_fields_accept_the_largest_length() {
    let bytes = vec![0x5a; u16::MAX as usize];
    let mut out = Vec::new();
    put_bytes_u16(&mut out, &bytes).expect("65535 bytes fit");
    assert_eq!(&out[..2], &[0xff, 0xff]);
    assert_eq!(out.len(), 2 + bytes.len());

    let mut out = Vec::new();
    put_text_u16(&mut out, &"a".repeat(u16::MAX as usize)).expect("65535 characters fit");
    assert_eq!(&out[..2], &[0xff, 0xff]);
}

#[test]
fn u16_fields_reject_oversized_values_without_writing() {
    let bytes = vec![0x5a; u16::MAX as usize + 1];
    let mut out = Vec::new();
    assert_eq!(
        put_bytes_u16(&mut out, &bytes).unwrap_err(),
        "payload field length 65536 exceeds u16::MAX"
    );
    assert!(
        out.is_empty(),
        "a rejected field leaves the frame untouched"
    );

    assert!(put_text_u16(&mut out, &"a".repeat(u16::MAX as usize + 1)).is_err());
    assert!(out.is_empty());
}
