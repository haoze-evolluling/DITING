use super::*;
use crate::connection_limit::Config;
use crate::netstack::UdpDatagram;

fn datagram(port: u16, payload: &[u8]) -> UdpDatagram {
    UdpDatagram {
        local: "8.8.8.8:123".parse().unwrap(),
        peer: format!("10.0.0.2:{port}").parse().unwrap(),
        payload: payload.to_vec(),
    }
}

struct Harness {
    engine: Arc<Engine>,
    events: Arc<Events>,
    counters: Arc<TunnelCounters>,
    tasks: JoinSet<()>,
    permits: Arc<Semaphore>,
    relays: UdpRelays,
    generation: u64,
}

impl Harness {
    fn rate_exhausted() -> Self {
        let engine = Arc::new(Engine::new());
        let input = datagram(40000, b"");
        let uid = gate::context_for(&engine, PROTOCOL_UDP, input.peer, input.local).uid;
        engine.set_connection_rate_limit(Config {
            enabled: true,
            rate: 5,
            burst: 10,
        });
        // 未来时间使后续实际时钟不能补充额度，避免测试依赖调度耗时。
        for _ in 0..10 {
            assert!(engine.allow_connection_rate(BucketKind::Connection, uid, i64::MAX));
        }
        assert!(!engine.allow_connection_rate(BucketKind::Connection, uid, i64::MAX));
        Self {
            engine,
            events: Arc::new(Events::new(8)),
            counters: Arc::new(TunnelCounters::default()),
            tasks: JoinSet::new(),
            permits: Arc::new(Semaphore::new(1)),
            relays: UdpRelays::new(),
            generation: 7,
        }
    }

    fn deliver(&mut self, datagram: UdpDatagram) {
        dispatch_udp(
            &self.engine,
            &self.events,
            &self.counters,
            &mut self.tasks,
            &self.permits,
            &mut self.relays,
            &mut self.generation,
            datagram,
        );
    }
}

#[test]
fn an_existing_relay_does_not_consume_another_connection_token() {
    let mut harness = Harness::rate_exhausted();
    let input = datagram(40000, b"first");
    let key = TcpKey::new(input.local, input.peer);
    let (tx, mut rx) = mpsc::channel(4);
    harness.relays.insert(key, (3, tx));
    harness.deliver(input);
    harness.deliver(datagram(40000, b"second"));
    assert_eq!(rx.try_recv().unwrap(), b"first");
    assert_eq!(rx.try_recv().unwrap(), b"second");
    assert_eq!(harness.relays[&key].0, 3);
    assert_eq!(harness.generation, 7);
    assert_eq!(harness.counters.blocked_flows.load(Ordering::Relaxed), 0);
    assert!(harness.tasks.is_empty());
}

#[test]
fn a_rejected_new_relay_does_not_allocate_or_advance_generation() {
    let mut harness = Harness::rate_exhausted();
    harness.deliver(datagram(40000, b"blocked"));
    assert!(harness.relays.is_empty());
    assert_eq!(harness.generation, 7);
    assert_eq!(harness.counters.blocked_flows.load(Ordering::Relaxed), 1);
    assert!(harness.tasks.is_empty());
    assert!(harness.events.is_empty());
}

#[test]
fn full_and_closed_existing_channels_still_remove_the_relay() {
    for closed in [false, true] {
        let mut harness = Harness::rate_exhausted();
        let input = datagram(40000, b"next");
        let key = TcpKey::new(input.local, input.peer);
        let (tx, rx) = mpsc::channel(1);
        tx.try_send(b"already queued".to_vec()).unwrap();
        let mut rx = Some(rx);
        if closed {
            drop(rx.take());
        }
        harness.relays.insert(key, (3, tx));
        harness.deliver(input);
        assert!(!harness.relays.contains_key(&key));
        assert_eq!(harness.generation, 7);
        assert_eq!(harness.counters.blocked_flows.load(Ordering::Relaxed), 0);
        assert!(harness.tasks.is_empty());
        if let Some(mut rx) = rx {
            assert_eq!(rx.try_recv().unwrap(), b"already queued");
            assert!(rx.try_recv().is_err());
        }
    }
}
