use super::*;

fn samples(count: usize, order: usize) -> Vec<FlowSession> {
    let mut sequences: Vec<u64> = (0..count as u64).collect();
    match order {
        0 | 3 | 6 => {
            let mut seed = 7u64;
            for index in (1..count).rev() {
                seed ^= seed << 13;
                seed ^= seed >> 7;
                seed ^= seed << 17;
                sequences.swap(index, seed as usize % (index + 1));
            }
        }
        2 | 5 => sequences.reverse(),
        _ => {}
    }
    sequences
        .into_iter()
        .enumerate()
        .map(|(index, sequence)| FlowSession {
            key: FlowKey {
                protocol: if index.is_multiple_of(2) {
                    FlowProtocol::Tcp
                } else {
                    FlowProtocol::Other("odd\"protocol".into())
                },
                src_ip: FlowAddr::V4(Ipv4Addr::new(10, 0, 0, 2)),
                src_port: index as u16,
                dst_ip: if index.is_multiple_of(3) {
                    FlowAddr::Other("unknown\naddress".into())
                } else {
                    FlowAddr::V6(Ipv6Addr::LOCALHOST)
                },
                dst_port: 443,
                uid: index as i32 - 1,
            },
            domain: format!("域名-{index}.test\0"),
            package: format!("com.example.app-{index}"),
            up_bytes: index as u64,
            down_bytes: u64::MAX - index as u64,
            status: [FlowStatus::Active, FlowStatus::Closed, FlowStatus::Failed][index % 3],
            first_seen_ms: i64::MIN + index as i64,
            last_seen_ms: i64::MAX - index as i64,
            seq: match order {
                3 => sequence % 11,
                4 => 17,
                5 => sequence / 8,
                6 => [0, u64::MAX, 1, u64::MAX - 1][sequence as usize % 4],
                _ => sequence,
            },
        })
        .collect()
}

fn original_snapshot(
    since_seq: u64,
    next_seq: u64,
    mut items: Vec<FlowSession>,
    limit: usize,
) -> OwnedSnapshot {
    items.sort_by_key(|session| session.seq);
    let total = items.len();
    let cap = if limit == 0 { total } else { limit };
    let truncated = total > cap;
    items.truncate(cap);
    OwnedSnapshot {
        base_seq: since_seq,
        next_seq,
        total,
        truncated,
        sessions: items,
    }
}

#[test]
fn every_selection_boundary_and_stable_tie_matches_original_json() {
    for count in [0, 1, 255, 256, 257, 512, 1024, 2048] {
        for order in 0..7 {
            let items = samples(count, order);
            for limit in [
                0,
                1,
                count / 4,
                count / 4 + 1,
                count / 2,
                count.saturating_sub(1),
                count,
                count + 1,
                usize::MAX,
            ] {
                let actual = OwnedSnapshot::from_collected(u64::MAX, 42, items.clone(), limit);
                let expected = original_snapshot(u64::MAX, 42, items.clone(), limit);
                assert_eq!(actual.base_seq, expected.base_seq);
                assert_eq!(actual.next_seq, expected.next_seq);
                assert_eq!(actual.total, expected.total);
                assert_eq!(actual.truncated, expected.truncated);
                assert_eq!(
                    actual.to_json(),
                    expected.to_json(),
                    "{count}/{order}/{limit}"
                );
            }
        }
    }
}

#[test]
fn partial_selection_moves_owned_strings_into_a_small_result_vector() {
    let items = samples(512, 0);
    let mut expected: Vec<_> = items
        .iter()
        .enumerate()
        .map(|(index, item)| (item.seq, index, item.domain.as_ptr(), item.package.as_ptr()))
        .collect();
    expected.sort_by_key(|&(seq, index, _, _)| (seq, index));
    expected.truncate(7);
    let snapshot = OwnedSnapshot::from_collected(0, 512, items, 7);
    assert_eq!(snapshot.total, 512);
    assert!(snapshot.truncated);
    assert_eq!(snapshot.sessions.len(), 7);
    assert_eq!(snapshot.sessions.capacity(), 7);
    for (actual, &(seq, _, domain, package)) in snapshot.sessions.iter().zip(&expected) {
        assert_eq!(actual.seq, seq);
        assert_eq!(actual.domain.as_ptr(), domain);
        assert_eq!(actual.package.as_ptr(), package);
    }
}
