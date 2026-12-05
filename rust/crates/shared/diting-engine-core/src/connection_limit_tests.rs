use super::*;
use std::sync::{Arc, Barrier};

// 原始双查询实现，独立保留运算次序以逐事件差分。
fn original_allow(state: &mut State, kind: BucketKind, uid: i32, now_ns: i64) -> bool {
    if !state.config.enabled {
        return true;
    }
    if !state.buckets.contains_key(&uid) {
        state.cleanup_idle(now_ns);
        if state.buckets.len() >= MAX_UIDS {
            state.evict_oldest();
        }
        let burst = state.config.burst;
        state.buckets.insert(
            uid,
            UidBuckets {
                query: Bucket::new(burst, now_ns),
                connection: Bucket::new(burst, now_ns),
                last_seen_ns: now_ns,
            },
        );
    }
    let config = state.config;
    let bucket = state.buckets.get_mut(&uid).unwrap();
    bucket.last_seen_ns = now_ns;
    match kind {
        BucketKind::Query => bucket.query.allow(config.rate, config.burst, now_ns),
        BucketKind::Connection => bucket.connection.allow(config.rate, config.burst, now_ns),
    }
}

fn assert_state(actual: &State, reference: &State) {
    assert_eq!(actual.buckets.len(), reference.buckets.len());
    for (uid, bucket) in &actual.buckets {
        let expected = &reference.buckets[uid];
        assert_eq!(bucket.last_seen_ns, expected.last_seen_ns);
        for (actual, expected) in [
            (&bucket.query, &expected.query),
            (&bucket.connection, &expected.connection),
        ] {
            assert_eq!(actual.last_refill_ns, expected.last_refill_ns);
            assert_eq!(actual.tokens.to_bits(), expected.tokens.to_bits());
        }
    }
}

#[test]
fn mixed_events_match_original_tokens_cleanup_and_eviction() {
    for config in [
        Config::default(),
        Config {
            enabled: true,
            rate: 5,
            burst: 10,
        },
        Config {
            enabled: true,
            rate: 1000,
            burst: 2000,
        },
    ] {
        let actual = ConnectionLimiter::new(config);
        // 相同哈希种子保证时间戳并列时也按相同迭代次序淘汰。
        let mut reference = State {
            config: config.normalized(),
            buckets: HashMap::with_hasher(actual.state().buckets.hasher().clone()),
        };
        let mut random = 0x9e37_79b9u32;
        for event in 0..15_000i64 {
            random ^= random << 13;
            random ^= random >> 17;
            random ^= random << 5;
            let uid = if event < 5000 {
                event as i32
            } else {
                (random % 6000) as i32 - 2
            };
            let kind = if random & 1 == 0 {
                BucketKind::Query
            } else {
                BucketKind::Connection
            };
            let now = match event {
                0..=5999 => event,
                6000..=7999 => -event,
                8000..=9999 => IDLE_AFTER_NS + event,
                10_000..=11_999 => i64::MAX - event,
                _ => i64::MIN + event,
            };
            assert_eq!(
                actual.allow(kind, uid, now),
                original_allow(&mut reference, kind, uid, now)
            );
            if event % 251 == 0 {
                actual.cleanup_idle(now);
                reference.cleanup_idle(now);
            }
            if event % 97 == 0 {
                assert_state(&actual.state(), &reference);
            }
        }
        assert_state(&actual.state(), &reference);
    }
}

#[test]
fn concurrent_requests_share_exact_bursts_for_each_bucket_kind() {
    let limiter = Arc::new(ConnectionLimiter::new(Config {
        enabled: true,
        rate: 5,
        burst: 100,
    }));
    let barrier = Arc::new(Barrier::new(8));
    let mut threads = Vec::new();
    for _ in 0..8 {
        let limiter = Arc::clone(&limiter);
        let barrier = Arc::clone(&barrier);
        threads.push(std::thread::spawn(move || {
            barrier.wait();
            let mut allowed = [0usize; 2];
            for _ in 0..500 {
                allowed[0] += usize::from(limiter.allow(BucketKind::Query, -1, 0));
                allowed[1] += usize::from(limiter.allow(BucketKind::Connection, -1, 0));
            }
            allowed
        }));
    }
    let mut total = [0usize; 2];
    for thread in threads {
        let allowed = thread.join().unwrap();
        total[0] += allowed[0];
        total[1] += allowed[1];
    }
    assert_eq!(total, [100, 100]);
    assert_eq!(limiter.uid_count(), 1);
}

#[test]
fn existing_uids_do_not_trigger_cleanup_or_capacity_eviction() {
    let limiter = ConnectionLimiter::new(Config {
        enabled: true,
        rate: 5,
        burst: 10,
    });
    for uid in 0..MAX_UIDS as i32 {
        assert!(limiter.allow(BucketKind::Query, uid, 0));
    }
    for _ in 0..20 {
        limiter.allow(BucketKind::Query, 0, IDLE_AFTER_NS + 1);
    }
    assert_eq!(
        limiter.uid_count(),
        MAX_UIDS,
        "已有 UID 不扫描或淘汰其他过期桶"
    );
    assert!(limiter.state().buckets.contains_key(&1));
    assert!(limiter.allow(BucketKind::Connection, 0, IDLE_AFTER_NS + 1));
    assert!(limiter.allow(BucketKind::Query, 99999, IDLE_AFTER_NS + 1));
    assert_eq!(limiter.uid_count(), 2, "新 UID 才触发原有空闲清理");
    assert!(limiter.state().buckets.contains_key(&0));
    assert!(limiter.state().buckets.contains_key(&99999));
}
