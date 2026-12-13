use std::collections::HashSet;

use super::{build_query, random_id};

const HEADER_LEN: usize = 12;

#[test]
fn a_valid_query_keeps_the_existing_wire_layout() {
    let query = build_query("example.com", 1).expect("valid name");
    assert_eq!(query.len(), HEADER_LEN + 13 + 4);
    assert_eq!(
        &query[2..],
        b"\x01\x00\x00\x01\x00\x00\x00\x00\x00\x00\x07example\x03com\x00\x00\x01\x00\x01"
    );

    let dotted = build_query("example.com.", 1).expect("a trailing dot is legal");
    assert_eq!(&dotted[2..], &query[2..]);
}

#[test]
fn invalid_names_are_rejected_before_a_query_is_built() {
    for domain in ["", ".", "..", "a..b", ".a", "a.b.."] {
        assert!(
            build_query(domain, 1).is_err(),
            "{domain:?} must be rejected"
        );
    }
    assert!(
        build_query("a.", 1).is_ok(),
        "a trailing dot alone is legal"
    );
}

#[test]
fn labels_are_limited_to_63_bytes() {
    assert!(build_query(&"a".repeat(63), 1).is_ok());
    assert!(build_query(&"a".repeat(64), 1).is_err());

    let nested = format!("{}.{}", "a".repeat(63), "b".repeat(64));
    assert!(build_query(&nested, 1).is_err());
}

#[test]
fn names_are_limited_to_255_wire_octets() {
    let at_limit = format!(
        "{}.{}.{}.{}",
        "a".repeat(63),
        "b".repeat(63),
        "c".repeat(63),
        "d".repeat(61)
    );
    let query = build_query(&at_limit, 1).expect("255 octets is legal");
    assert_eq!(query.len(), HEADER_LEN + 255 + 4);

    let over_limit = format!(
        "{}.{}.{}.{}",
        "a".repeat(63),
        "b".repeat(63),
        "c".repeat(63),
        "d".repeat(62)
    );
    assert!(build_query(&over_limit, 1).is_err());
}

#[test]
fn transaction_ids_come_from_the_random_source() {
    let mut ids = HashSet::new();
    for _ in 0..64 {
        ids.insert(random_id().expect("os entropy"));
    }
    assert!(ids.len() > 1, "transaction ids must not follow a counter");
}
