use super::*;
use crate::netstack::Limits;
use smoltcp::socket::tcp::State;
use smoltcp::wire::TcpControl;

// 复用隧道集成测试的协议夹具，不再维护另一套 TCP 编码器。
#[allow(dead_code)]
#[path = "../../tests/support/wire.rs"]
mod wire;

fn key() -> TcpKey {
    TcpKey::new(
        "8.8.8.8:443".parse().unwrap(),
        "10.0.0.2:40000".parse().unwrap(),
    )
}

fn connected_net() -> Netstack {
    let mut net = Netstack::new(Limits::default());
    let key = key();
    let now = crate::netstack::now();
    net.ingress(
        wire::emit_tcp(key.remote, key.local, 1000, None, TcpControl::Syn, &[]),
        now,
    );
    net.poll(now);
    let syn_ack = wire::parse_tcp(&net.take_egress().unwrap()).unwrap();
    assert!(syn_ack.is_syn_ack());
    net.ingress(
        wire::emit_tcp(
            key.remote,
            key.local,
            1001,
            Some(syn_ack.seq_number + 1),
            TcpControl::None,
            &[],
        ),
        now,
    );
    net.poll(now);
    assert_eq!(net.tcp_flow(&key).unwrap().state(), State::Established);
    while net.take_egress().is_some() {}
    net
}

fn assert_entries(actual: &WriteBacklog, reference: &WriteBacklog) {
    assert_eq!(actual.entries.len(), reference.entries.len());
    for (key, entry) in &actual.entries {
        let expected = &reference.entries[key];
        assert_eq!(entry.data, expected.data);
        assert_eq!(entry.at, expected.at);
        assert_eq!(entry.close_after_pending, expected.close_after_pending);
        assert_eq!(
            entry
                .credit
                .as_ref()
                .map(|credit| (credit.available_permits(), credit.is_closed())),
            expected
                .credit
                .as_ref()
                .map(|credit| (credit.available_permits(), credit.is_closed()))
        );
    }
}

#[test]
fn empty_backlog_moves_the_buffer_and_returns_the_same_credit() {
    let mut actual_net = connected_net();
    let mut reference_net = connected_net();
    let mut actual = WriteBacklog::default();
    let mut reference = WriteBacklog::default();
    let credit = Arc::new(Semaphore::new(0));
    let reference_credit = Arc::new(Semaphore::new(0));
    for round in 0..8u8 {
        let data = vec![round; 512];
        let ptr = data.as_ptr();
        let expected = data.clone();
        assert_eq!(
            actual.enqueue_owned(key(), data, Some(Arc::clone(&credit)), &mut actual_net),
            reference.enqueue(
                key(),
                &expected,
                Some(Arc::clone(&reference_credit)),
                &mut reference_net
            )
        );
        assert_eq!(
            actual.entries[&key()].data.as_ptr(),
            ptr,
            "空积压时直接移动缓冲"
        );
        assert!(actual.entries[&key()].data.is_empty());
        assert_eq!(credit.available_permits(), (usize::from(round) + 1) * 512);
        assert_entries(&actual, &reference);
        let now = crate::netstack::now();
        actual_net.poll(now);
        reference_net.poll(now);
        loop {
            let packet = actual_net.take_egress();
            assert_eq!(packet, reference_net.take_egress());
            if packet.is_none() {
                break;
            }
        }
    }
    actual.close(key(), &mut actual_net);
    reference.close(key(), &mut reference_net);
    assert_entries(&actual, &reference);
    assert_eq!(
        actual_net.tcp_flow(&key()).unwrap().tx_bytes,
        reference_net.tcp_flow(&key()).unwrap().tx_bytes
    );
}

#[test]
fn existing_pending_bytes_keep_order_offsets_and_compaction() {
    for at in [0, 3, 64 * 1024] {
        let mut actual = WriteBacklog::default();
        let mut reference = WriteBacklog::default();
        for backlog in [&mut actual, &mut reference] {
            let mut data = vec![17; at];
            data.extend_from_slice(b"pending");
            backlog.entries.insert(
                key(),
                Entry {
                    data,
                    at,
                    close_after_pending: true,
                    credit: None,
                },
            );
        }
        let mut actual_net = Netstack::new(Limits::default());
        let mut reference_net = Netstack::new(Limits::default());
        assert_eq!(
            actual.enqueue_owned(key(), b"new".to_vec(), None, &mut actual_net),
            reference.enqueue(key(), b"new", None, &mut reference_net)
        );
        assert_entries(&actual, &reference);
        let entry = &actual.entries[&key()];
        assert_eq!(&entry.data[entry.at..], b"pendingnew");
        assert!(entry.close_after_pending);
        actual.flush_all(&mut actual_net);
        reference.flush_all(&mut reference_net);
        assert_entries(&actual, &reference);
    }
}

#[test]
fn empty_writes_retain_reusable_capacity() {
    let mut backlog = WriteBacklog::default();
    let mut data = Vec::with_capacity(128);
    data.clear();
    let ptr = data.as_ptr();
    backlog.entries.insert(
        key(),
        Entry {
            data,
            ..Entry::default()
        },
    );
    let mut net = Netstack::new(Limits::default());
    assert!(!backlog.enqueue_owned(key(), Vec::new(), None, &mut net));
    assert_eq!(backlog.entries[&key()].data.as_ptr(), ptr);
    assert_eq!(backlog.entries[&key()].data.capacity(), 128);
}

#[test]
fn pending_limit_is_still_strictly_greater_than_one_mebibyte() {
    let mut actual = WriteBacklog::default();
    let mut reference = WriteBacklog::default();
    let mut actual_net = Netstack::new(Limits::default());
    let mut reference_net = Netstack::new(Limits::default());
    let data = vec![7; MAX_PENDING_WRITE];
    assert!(!actual.enqueue_owned(key(), data.clone(), None, &mut actual_net));
    assert!(!reference.enqueue(key(), &data, None, &mut reference_net));
    assert_entries(&actual, &reference);
    assert!(actual.enqueue_owned(key(), vec![8], None, &mut actual_net));
    assert!(reference.enqueue(key(), &[8], None, &mut reference_net));
    assert_entries(&actual, &reference);
}

#[test]
fn first_credit_wins_and_forget_or_drop_closes_it() {
    for forget in [false, true] {
        let mut backlog = WriteBacklog::default();
        let mut net = Netstack::new(Limits::default());
        let first = Arc::new(Semaphore::new(0));
        let later = Arc::new(Semaphore::new(0));
        backlog.enqueue_owned(key(), vec![1], Some(Arc::clone(&first)), &mut net);
        backlog.enqueue_owned(key(), vec![2], Some(Arc::clone(&later)), &mut net);
        assert!(Arc::ptr_eq(
            backlog.entries[&key()].credit.as_ref().unwrap(),
            &first
        ));
        if forget {
            backlog.forget(&key());
        }
        drop(backlog);
        assert!(first.is_closed());
        assert!(!later.is_closed());
    }
}
