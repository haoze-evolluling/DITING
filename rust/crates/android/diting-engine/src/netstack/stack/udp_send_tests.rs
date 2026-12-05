use super::*;
use crate::netstack::Limits;
use smoltcp::time::Instant;

// 优化前实现，保留独立的二次查表以比较错误、计数与出站包字节。
fn original_send(
    net: &mut Netstack,
    local: IpEndpoint,
    peer: IpEndpoint,
    payload: &[u8],
) -> Result<(), UdpSendError> {
    let Some(binding) = net.udp.get(&local.port) else {
        return Err(UdpSendError::NotBound);
    };
    let socket = net.sockets.get_mut::<udp::Socket>(binding.handle);
    let metadata = udp::UdpMetadata {
        endpoint: peer,
        local_address: Some(local.addr),
        meta: Default::default(),
    };
    socket
        .send_slice(payload, metadata)
        .map_err(|_| UdpSendError::Full)?;
    if let Some(binding) = net.udp.get_mut(&local.port) {
        binding.tx_bytes += payload.len() as u64;
    }
    net.stats.udp_datagrams_out += 1;
    Ok(())
}

fn assert_state(actual: &Netstack, reference: &Netstack) {
    assert_eq!(actual.stats(), reference.stats());
    assert_eq!(actual.udp.len(), reference.udp.len());
    for (port, binding) in &actual.udp {
        let expected = &reference.udp[port];
        assert_eq!(binding.tx_bytes, expected.tx_bytes);
        assert_eq!(binding.rx_bytes, expected.rx_bytes);
    }
}

#[test]
fn ipv4_and_ipv6_replies_match_original_bytes_and_counters() {
    let mut actual = Netstack::new(Limits::default());
    let mut reference = Netstack::new(Limits::default());
    for port in [53, 123, 443, 9999] {
        actual.ensure_udp(port);
        reference.ensure_udp(port);
    }
    let mut emitted = 0usize;
    for round in 0..32u8 {
        for port in [53, 123, 443, 9999, 5555] {
            for (local, peer) in [
                (format!("8.8.8.8:{port}"), "10.0.0.2:54321"),
                (format!("[2001:db8::1]:{port}"), "[2001:db8::2]:54321"),
            ] {
                let local = local.parse().unwrap();
                let peer = peer.parse().unwrap();
                let payload = vec![round; round as usize * 3];
                assert_eq!(
                    actual.udp_send_now(local, peer, &payload),
                    original_send(&mut reference, local, peer, &payload)
                );
                assert_state(&actual, &reference);
                for net in [&mut actual, &mut reference] {
                    net.poll(Instant::from_millis(i64::from(round) + 1));
                }
                loop {
                    let packet = actual.take_egress();
                    assert_eq!(packet, reference.take_egress());
                    if packet.is_none() {
                        break;
                    }
                    emitted += 1;
                }
                assert_state(&actual, &reference);
            }
        }
    }
    assert_eq!(emitted, 32 * 4 * 2, "每个有效绑定的 IPv4/IPv6 回包均发出");
}

#[test]
fn full_unbound_and_empty_datagrams_keep_original_accounting() {
    for slots in [0, 1, 2] {
        for bytes in [0, 1, 8] {
            let limits = Limits {
                udp_slots: slots,
                udp_tx_bytes: bytes,
                ..Limits::default()
            };
            let mut actual = Netstack::new(limits);
            let mut reference = Netstack::new(limits);
            actual.ensure_udp(53);
            reference.ensure_udp(53);
            let peer = "10.0.0.2:54321".parse().unwrap();
            for payload in [b"".as_slice(), b"x", b"12345678", b"too-large", b"x", b""] {
                for port in [53, 54] {
                    let local = format!("8.8.8.8:{port}").parse().unwrap();
                    let before = actual.stats().udp_datagrams_out;
                    let tx_before = actual.udp[&53].tx_bytes;
                    let result = actual.udp_send_now(local, peer, payload);
                    assert_eq!(result, original_send(&mut reference, local, peer, payload));
                    if result.is_err() {
                        assert_eq!(actual.stats().udp_datagrams_out, before);
                        assert_eq!(actual.udp[&53].tx_bytes, tx_before);
                    }
                    if port == 54 {
                        assert_eq!(result, Err(UdpSendError::NotBound));
                    }
                    assert_state(&actual, &reference);
                }
            }
        }
    }
}
