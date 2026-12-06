mod support;

use std::net::{Ipv6Addr, UdpSocket};
use std::sync::Arc;
use std::time::Duration;

use diting_dns_core::{message, reply};
use diting_engine::{dns, resolver, tunnel::MemoryLink, Engine};

const HOST: &str = "dual-stack.test";
const IPV4: &str = "192.0.2.1";
const IPV6: &str = "2001:db8::1";

fn cached_engine() -> Arc<Engine> {
    let engine = Arc::new(Engine::new());
    engine
        .cache()
        .apply_policy(diting_dns_cache_core::policy::Config {
            enabled: true,
            ..Default::default()
        });
    for (qtype, address) in [(message::TYPE_A, IPV4), (message::TYPE_AAAA, IPV6)] {
        let query = resolver::build_query(HOST, qtype);
        let plan = reply::rewrite_ip(&query, address).unwrap();
        let wire = reply::render(&query, &plan).unwrap();
        assert!(engine.cache().put(&query, &wire));
    }
    engine
}

fn assert_answer(wire: &[u8], qtype: u16, block_ipv6: bool) {
    let extracted = message::extract(wire).expect("valid DNS reply");
    assert_eq!(extracted.rcode, 0);
    let expected = match qtype {
        message::TYPE_A => vec![IPV4.to_string()],
        _ if block_ipv6 => Vec::new(),
        _ => vec![IPV6.to_string()],
    };
    assert_eq!(extracted.ips, expected);
}

#[test]
fn switching_modes_preserves_cached_ipv4_fallback_and_allowed_aaaa() {
    let engine = cached_engine();
    // 同一会话反复切换：AAAA 缓存不能让 IPv6 优先模式丢掉已有 A 回答。
    for (block, prefer) in [(false, false), (false, true), (true, false), (false, true)] {
        engine.set_block_ipv6(block);
        engine.set_prefer_ipv6(prefer);
        for qtype in [message::TYPE_A, message::TYPE_AAAA] {
            let query = resolver::build_query(HOST, qtype);
            let wire = engine
                .runtime()
                .block_on(dns::serve_for_app(&engine, &query, "test"))
                .expect("DNS reply");
            assert_answer(&wire, qtype, block);
        }
    }
}

#[test]
fn dns_answers_cross_ipv4_and_ipv6_tunnels_in_both_dual_stack_modes() {
    for prefer in [false, true] {
        let engine = cached_engine();
        engine.set_prefer_ipv6(prefer);
        let link = Arc::new(MemoryLink::new(1400));
        engine.start_full_with_link(link.clone()).unwrap();
        let peers = [
            (
                support::wire::endpoint_v4([10, 0, 0, 2], 5353),
                support::wire::endpoint_v4([10, 0, 0, 1], 53),
            ),
            (
                support::wire::endpoint_v6(
                    "fd00:abcd::2".parse::<Ipv6Addr>().unwrap().octets(),
                    5353,
                ),
                support::wire::endpoint_v6(
                    "fd00:abcd::1".parse::<Ipv6Addr>().unwrap().octets(),
                    53,
                ),
            ),
        ];
        for (client, server) in peers {
            for qtype in [message::TYPE_A, message::TYPE_AAAA] {
                let query = resolver::build_query(HOST, qtype);
                link.feed(support::wire::emit_udp(client, server, &query));
                let answer = support::tunnel::wait_udp(&link, |packet| {
                    packet.src == server && packet.dst == client
                })
                .expect("DNS reply returns through the same IP family");
                assert_answer(&answer.payload, qtype, false);
                assert_eq!(&answer.payload[..2], &query[..2]);
            }
        }
        engine.stop();
    }
}

#[test]
fn uncached_a_does_not_query_or_wait_for_aaaa_in_prefer_mode() {
    for prefer in [false, true] {
        let socket = UdpSocket::bind("127.0.0.1:0").unwrap();
        socket
            .set_read_timeout(Some(Duration::from_secs(2)))
            .unwrap();
        let address = socket.local_addr().unwrap();
        let upstream = std::thread::spawn(move || {
            let mut types = Vec::new();
            let mut buffer = [0u8; 4096];
            while let Ok((size, peer)) = socket.recv_from(&mut buffer) {
                let query = &buffer[..size];
                let qtype = message::query_info(query).qtype;
                types.push(qtype);
                // AAAA 始终没有记录；A 查询不应先等它的结果。
                let plan = if qtype == message::TYPE_A {
                    reply::rewrite_ip(query, IPV4).unwrap()
                } else {
                    reply::block(query, reply::RESPONSE_NO_DATA).unwrap()
                };
                socket
                    .send_to(&reply::render(query, &plan).unwrap(), peer)
                    .unwrap();
                if qtype == message::TYPE_A {
                    break;
                }
            }
            types
        });
        let engine = Arc::new(Engine::new());
        engine
            .apply_dns_config(&support::config_json(
                "single",
                &[support::provider_json(
                    "p1",
                    "PLAIN",
                    &address.to_string(),
                    "",
                )],
                None,
            ))
            .unwrap();
        engine.set_prefer_ipv6(prefer);
        let query = resolver::build_query(HOST, message::TYPE_A);
        let wire = engine.runtime().block_on(async {
            tokio::time::timeout(
                Duration::from_secs(5),
                dns::serve_for_app(&engine, &query, "test"),
            )
            .await
            .expect("A lookup completes without an AAAA dependency")
            .unwrap()
        });
        let observed = upstream.join().unwrap();
        assert_answer(&wire, message::TYPE_A, false);
        assert_eq!(
            observed,
            vec![message::TYPE_A],
            "only the requested record type is forwarded"
        );
    }
}
