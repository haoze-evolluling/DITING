use super::*;
use crate::netstack::{Limits, TcpKey};
use smoltcp::wire::TcpControl;
use std::sync::Arc;
use tokio::sync::Semaphore;

use crate::test_wire as wire;

fn key() -> TcpKey {
    TcpKey::new(
        "8.8.8.8:443".parse().unwrap(),
        "10.0.0.2:40000".parse().unwrap(),
    )
}

fn received_net(room: usize, credit: Option<Arc<Semaphore>>) -> Netstack {
    let mut net = Netstack::new(Limits {
        tcp_rx_bytes: 16384,
        flow_buffer_bytes: room,
        ..Limits::default()
    });
    let key = key();
    let now = Instant::from_millis(1);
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
    assert_eq!(net.tcp_flow(&key).unwrap().state(), tcp::State::Established);
    if let Some(credit) = credit {
        net.set_upload_gate(&key, credit);
    }
    for chunk in 0..8 {
        net.ingress(
            wire::emit_tcp(
                key.remote,
                key.local,
                1001 + chunk * 1024,
                Some(syn_ack.seq_number + 1),
                TcpControl::None,
                &vec![chunk as u8; 1024],
            ),
            now,
        );
        // 仅让协议栈收包，暂不运行待比较的数据搬运方法。
        net.iface.poll(now, &mut net.device, &mut net.sockets);
    }
    let handle = net.tcp[&key].handle;
    assert_eq!(net.sockets.get::<tcp::Socket>(handle).recv_queue(), 8192);
    net
}

// 上一轮 collect_tcp 的完整实现，独立保留拥有型票据路径作为差分基线。
fn original_collect(net: &mut Netstack) {
    let sockets = &mut net.sockets;
    let tcp = &mut net.tcp;
    let limits = net.limits;
    let stats = &mut net.stats;
    let mut scratch = [0u8; RECV_CHUNK];
    for flow in tcp.values_mut() {
        if flow.closed {
            continue;
        }
        let socket = sockets.get_mut::<tcp::Socket>(flow.handle);
        flow.state = socket.state();
        flow.may_recv = socket.may_recv();
        flow.may_send = socket.may_send();
        flow.recv_closed = matches!(
            flow.state,
            tcp::State::CloseWait
                | tcp::State::Closing
                | tcp::State::LastAck
                | tcp::State::TimeWait
                | tcp::State::Closed
        );
        let mut budget = flow
            .upload
            .as_ref()
            .map_or(usize::MAX, |gate| gate.available_permits());
        let room = limits.flow_buffer_bytes.saturating_sub(flow.buffered());
        let mut drained = 0usize;
        while socket.can_recv() && budget > 0 && drained < room {
            let want = RECV_CHUNK.min(budget).min(room - drained);
            match socket.recv_slice(&mut scratch[..want]) {
                Ok(0) => break,
                Ok(read) => {
                    flow.push_chunk(scratch[..read].to_vec());
                    flow.rx_bytes += read as u64;
                    drained += read;
                    budget -= read;
                }
                Err(_) => break,
            }
        }
        if drained > 0 {
            if let Some(gate) = &flow.upload {
                if let Ok(permit) = gate.clone().try_acquire_many_owned(drained as u32) {
                    permit.forget();
                }
            }
        }
        if flow.upload.is_none() && flow.buffered() > limits.flow_buffer_bytes {
            socket.abort();
            flow.clear_recv();
            flow.closed = true;
            stats.tcp_aborted_overflow += 1;
            sockets.remove(flow.handle);
            continue;
        }
        if socket.state() == tcp::State::Closed {
            flow.closed = true;
            stats.tcp_closed += 1;
            sockets.remove(flow.handle);
        }
    }
}

fn compare_and_take(actual: &mut Netstack, reference: &mut Netstack) -> Vec<u8> {
    actual.collect_tcp();
    original_collect(reference);
    assert_eq!(actual.stats(), reference.stats());
    let flow = &actual.tcp[&key()];
    let expected = &reference.tcp[&key()];
    assert_eq!(flow.rx_bytes, expected.rx_bytes);
    assert_eq!(flow.buffered(), expected.buffered());
    assert_eq!(flow.state, expected.state);
    assert_eq!(flow.closed, expected.closed);
    assert_eq!(flow.recv_closed, expected.recv_closed);
    assert_eq!(flow.may_recv, expected.may_recv);
    assert_eq!(flow.may_send, expected.may_send);
    if !flow.closed {
        assert_eq!(
            actual.sockets.get::<tcp::Socket>(flow.handle).recv_queue(),
            reference
                .sockets
                .get::<tcp::Socket>(expected.handle)
                .recv_queue()
        );
    }
    let data = actual.tcp.get_mut(&key()).unwrap().take_data();
    assert_eq!(data, reference.tcp.get_mut(&key()).unwrap().take_data());
    loop {
        let packet = actual.take_egress();
        assert_eq!(packet, reference.take_egress());
        if packet.is_none() {
            break;
        }
    }
    data
}

#[test]
fn credit_and_buffer_boundaries_match_owned_permits() {
    let payload: Vec<u8> = (0..8).flat_map(|chunk| vec![chunk; 1024]).collect();
    for room in [0, 1, 4095, 4096, 4097, 16384] {
        for permits in [0, 1, 7, 4095, 4096, 4097, 16384] {
            for closed in [false, true] {
                let credit = Arc::new(Semaphore::new(permits));
                let expected = Arc::new(Semaphore::new(permits));
                let mut actual = received_net(room, Some(Arc::clone(&credit)));
                let mut reference = received_net(room, Some(Arc::clone(&expected)));
                if closed {
                    credit.close();
                    expected.close();
                }
                let data = compare_and_take(&mut actual, &mut reference);
                assert_eq!(data, payload[..room.min(permits).min(payload.len())]);
                assert_eq!(credit.available_permits(), expected.available_permits());
                assert_eq!(credit.is_closed(), closed);
                assert_eq!(
                    credit.available_permits(),
                    if closed {
                        permits
                    } else {
                        permits - data.len()
                    }
                );
                assert_eq!(Arc::strong_count(&credit), 2);
            }
        }
    }
}

#[test]
fn replenished_credit_resumes_without_losing_or_reordering_bytes() {
    let credit = Arc::new(Semaphore::new(0));
    let expected = Arc::new(Semaphore::new(0));
    let mut actual = received_net(16384, Some(Arc::clone(&credit)));
    let mut reference = received_net(16384, Some(Arc::clone(&expected)));
    let mut received = Vec::new();
    for permits in [0, 1, 4095, 0, 4096, 17] {
        credit.add_permits(permits);
        expected.add_permits(permits);
        received.extend(compare_and_take(&mut actual, &mut reference));
        assert_eq!(credit.available_permits(), expected.available_permits());
    }
    let payload: Vec<u8> = (0..8).flat_map(|chunk| vec![chunk; 1024]).collect();
    assert_eq!(received, payload);
    assert_eq!(credit.available_permits(), 17);
}

#[test]
fn ungated_and_aborted_flows_keep_the_original_lifecycle() {
    for room in [0, 4095, 16384] {
        for aborted in [false, true] {
            let mut actual = received_net(room, None);
            let mut reference = received_net(room, None);
            if aborted {
                actual.tcp_abort_now(&key());
                reference.tcp_abort_now(&key());
            }
            compare_and_take(&mut actual, &mut reference);
            compare_and_take(&mut actual, &mut reference);
        }
    }
}
