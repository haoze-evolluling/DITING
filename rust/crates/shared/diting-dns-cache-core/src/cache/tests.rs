use std::sync::Arc;
use std::time::{Duration, Instant};

use super::*;

const CLASS_IN: u16 = 1;
const TYPE_A: u16 = 1;
const TYPE_AAAA: u16 = 28;

fn name_wire(name: &str) -> Vec<u8> {
    let trimmed = name.trim_end_matches('.');
    let mut out = Vec::new();
    if trimmed.is_empty() {
        out.push(0);
        return out;
    }
    for label in trimmed.split('.') {
        out.push(label.len() as u8);
        out.extend_from_slice(label.as_bytes());
    }
    out.push(0);
    out
}

fn query(name: &str, qtype: u16) -> Vec<u8> {
    let mut out = Vec::new();
    out.extend(0x1234u16.to_be_bytes());
    out.extend(0x0100u16.to_be_bytes());
    out.extend(1u16.to_be_bytes());
    out.extend(0u16.to_be_bytes());
    out.extend(0u16.to_be_bytes());
    out.extend(0u16.to_be_bytes());
    out.extend(name_wire(name));
    out.extend(qtype.to_be_bytes());
    out.extend(CLASS_IN.to_be_bytes());
    out
}

fn answer(name: &str, ttl: u32, rcode: u8, ips: &[[u8; 4]]) -> Vec<u8> {
    let mut out = Vec::new();
    out.extend(0x2222u16.to_be_bytes());
    out.extend((0x8180u16 | u16::from(rcode)).to_be_bytes());
    out.extend(1u16.to_be_bytes());
    out.extend((ips.len() as u16).to_be_bytes());
    out.extend(0u16.to_be_bytes());
    out.extend(0u16.to_be_bytes());
    out.extend(name_wire(name));
    out.extend(TYPE_A.to_be_bytes());
    out.extend(CLASS_IN.to_be_bytes());
    for ip in ips {
        out.extend(name_wire(name));
        out.extend(TYPE_A.to_be_bytes());
        out.extend(CLASS_IN.to_be_bytes());
        out.extend(ttl.to_be_bytes());
        out.extend(4u16.to_be_bytes());
        out.extend_from_slice(ip);
    }
    out
}

fn config() -> Config {
    Config {
        enabled: true,
        ..Config::default()
    }
    .normalized()
}

fn store(cache: &Cache, name: &str, ttl: u32, ips: &[[u8; 4]]) -> bool {
    let request = query(name, TYPE_A);
    let response = answer(name, ttl, 0, ips);
    cache.put(&request, &response)
}

fn force_expired(cache: &Cache, name: &str, stale_seconds: i64) {
    let request = query(name, TYPE_A);
    let (buffer, parts) = build_key(&request).expect("key");
    let key = &buffer[..parts.key_len];
    let now = Instant::now();
    let mut shard = write_guard(&cache.shards[shard_index(key)]);
    let entry = shard.entries.get_mut(key).expect("entry");
    entry.expires_at = now - Duration::from_secs(1);
    entry.expires_at_ms = now_wall_ms() - 1000;
    entry.stale_until = now + Duration::from_secs(stale_seconds.max(0) as u64);
}

#[test]
fn put_then_get_rewrites_id_ttl_and_metadata() {
    let cache = Cache::new(config());
    let request = query("zerocopy.example.", TYPE_A);
    let response = answer("zerocopy.example.", 300, 0, &[[1, 2, 3, 4], [5, 6, 7, 8]]);
    assert!(cache.put(&request, &response));

    let mut second = query("zerocopy.example.", TYPE_A);
    second[0] = 0x88;
    second[1] = 0x88;
    let hit = cache.get(&second, true).expect("hit");
    assert!(!hit.stale);
    assert!(!hit.is_negative);
    assert_eq!(hit.ip_list, vec!["1.2.3.4", "5.6.7.8"]);
    assert_eq!(hit.resolved_ips, "1.2.3.4,5.6.7.8");
    assert!(hit.chain_targets.is_empty());
    assert_eq!(&hit.wire[0..2], &[0x88, 0x88]);
    assert!(hit.wire.len() >= response.len());
    let stats = cache.stats();
    assert_eq!((stats.total_hits, stats.total_misses), (1, 0));
    cache.close();
}

#[test]
fn cache_round_trip_preserves_nonempty_chain_and_address_metadata() {
    let cache = Cache::new(config());
    let request = query("chain.example.", TYPE_A);
    let mut response = answer("chain.example.", 300, 0, &[[1, 2, 3, 4], [5, 6, 7, 8]]);
    response[6..8].copy_from_slice(&4u16.to_be_bytes());
    let cname = name_wire("Alias.Example.");
    let mut svcb = 1u16.to_be_bytes().to_vec();
    svcb.extend(name_wire("Service.Example."));
    for (rrtype, rdata) in [(5u16, cname), (65u16, svcb)] {
        response.extend(name_wire("chain.example."));
        response.extend(rrtype.to_be_bytes());
        response.extend(CLASS_IN.to_be_bytes());
        response.extend(300u32.to_be_bytes());
        response.extend((rdata.len() as u16).to_be_bytes());
        response.extend(rdata);
    }
    let expected = wire::parse_response(&response).expect("metadata");
    assert_eq!(expected.chain_targets.len(), 2);
    assert_eq!(expected.ips, ["1.2.3.4", "5.6.7.8"]);
    assert!(cache.put(&request, &response));
    let hit = cache.get(&request, true).expect("hit");
    assert_eq!(hit.chain_targets, expected.chain_targets);
    assert_eq!(hit.ip_list, expected.ips);
    assert_eq!(hit.resolved_ips, expected.resolved_ips);
    let rewritten = wire::parse_response(&hit.wire).expect("cached response");
    assert_eq!(rewritten.answer_ttl_offsets, expected.answer_ttl_offsets);
    for offset in expected.answer_ttl_offsets {
        let offset = usize::from(offset);
        let ttl = u32::from_be_bytes(hit.wire[offset..offset + 4].try_into().unwrap());
        assert!((299..=300).contains(&ttl));
    }
    cache.close();
}

#[test]
fn truncation_disables_caching() {
    let cache = Cache::new(config());
    let request = query("truncated.example.", TYPE_A);
    let mut response = answer("truncated.example.", 300, 0, &[[1, 2, 3, 4]]);
    response[2] |= 0x02;
    assert!(!cache.put(&request, &response));
    assert!(cache.get(&request, true).is_none());
    assert_eq!(cache.stats().total_misses, 1);
    cache.close();
}

#[test]
fn negative_answers_are_cached_and_flagged() {
    let cache = Cache::new(config());
    let request = query("nonexistent.example.", TYPE_A);
    let response = answer("nonexistent.example.", 10, RCODE_NAME_ERROR, &[]);
    assert!(cache.put(&request, &response));
    let hit = cache.get(&request, true).expect("hit");
    assert!(hit.is_negative);
    assert_eq!(hit.wire[3] & 0x0f, RCODE_NAME_ERROR);
    assert_eq!(cache.stats().negative_hits, 1);

    let request = query("nodata.example.", TYPE_AAAA);
    let response = answer("nodata.example.", 10, 0, &[]);
    assert!(cache.put(&request, &response));
    let hit = cache.get(&request, true).expect("hit");
    assert!(hit.is_negative);
    cache.close();
}

#[test]
fn negative_cache_keeps_authority_ttl_offsets() {
    let mut settings = config();
    settings.negative_ttl_seconds = 30;
    let cache = Cache::new(settings);
    let request = query("missing.example.", TYPE_A);
    let mut response = answer("missing.example.", 0, RCODE_NAME_ERROR, &[]);
    response[8..10].copy_from_slice(&1u16.to_be_bytes());
    let mut soa = vec![0, 0]; // Root MNAME and RNAME.
    for value in [1u32, 60, 60, 60, 60] {
        soa.extend(value.to_be_bytes());
    }
    response.extend(name_wire("missing.example."));
    response.extend(6u16.to_be_bytes());
    response.extend(CLASS_IN.to_be_bytes());
    response.extend(60u32.to_be_bytes());
    response.extend((soa.len() as u16).to_be_bytes());
    response.extend(soa);
    let expected = wire::parse_response(&response).expect("negative response");
    assert_eq!(expected.authority_ttl_offsets.len(), 1);
    assert!(expected.answer_ttl_offsets.is_empty());
    assert!(cache.put(&request, &response));
    let hit = cache.get(&request, true).expect("negative hit");
    assert!(hit.is_negative);
    let offset = usize::from(expected.authority_ttl_offsets[0]);
    let ttl = u32::from_be_bytes(hit.wire[offset..offset + 4].try_into().unwrap());
    assert!((29..=30).contains(&ttl));
    assert!(hit.chain_targets.is_empty());
    assert!(hit.ip_list.is_empty());
    cache.close();
}

#[test]
fn max_ttl_is_clamped_to_the_policy() {
    let mut config = config();
    config.mode = crate::policy::TtlMode::LimitMaxTtl;
    config.max_ttl_seconds = 60;
    let cache = Cache::new(config);
    assert!(store(&cache, "clamp.example.", 3600, &[[1, 2, 3, 4]]));
    let request = query("clamp.example.", TYPE_A);
    let (buffer, parts) = build_key(&request).expect("key");
    let key = &buffer[..parts.key_len];
    let shard = read_guard(&cache.shards[shard_index(key)]);
    let entry = shard.entries.get(key).expect("entry");
    assert_eq!(entry.created_at_ms + 60_000, entry.expires_at_ms);
    drop(shard);
    cache.close();
}

#[test]
fn fixed_ttl_overrides_the_upstream_value() {
    let mut config = config();
    config.mode = crate::policy::TtlMode::FixedTtl;
    config.fixed_ttl_seconds = 120;
    let cache = Cache::new(config);
    assert!(store(&cache, "fixed.example.", 5, &[[1, 2, 3, 4]]));
    let request = query("fixed.example.", TYPE_A);
    let hit = cache.get(&request, true).expect("hit");
    let ttl = ttl_at(&hit.wire, "fixed.example.");
    assert!((119..=120).contains(&ttl), "ttl was {ttl}");
    cache.close();
}

#[test]
fn scale_mode_multiplies_the_upstream_ttl() {
    let mut config = config();
    config.mode = crate::policy::TtlMode::Scale;
    config.ttl_scale_percent = 200;
    config.max_ttl_seconds = crate::policy::MAX_TTL_SECONDS;
    let cache = Cache::new(config);
    assert!(store(&cache, "scale.example.", 300, &[[1, 2, 3, 4]]));
    let request = query("scale.example.", TYPE_A);
    let (buffer, parts) = build_key(&request).expect("key");
    let key = &buffer[..parts.key_len];
    let shard = read_guard(&cache.shards[shard_index(key)]);
    let entry = shard.entries.get(key).expect("entry");
    assert_eq!(entry.created_at_ms + 600_000, entry.expires_at_ms);
    drop(shard);

    let hit = cache.get(&request, true).expect("hit");
    let ttl = ttl_at(&hit.wire, "scale.example.");
    assert!((599..=600).contains(&ttl), "ttl was {ttl}");
    cache.close();
}

#[test]
fn ttl_at_keeps_patched_ttls_consistent() {
    let cache = Cache::new(config());
    assert!(store(&cache, "bounded.example.", 60, &[[1, 1, 1, 1]]));
    let hit = cache
        .get(&query("bounded.example.", TYPE_A), true)
        .expect("hit");
    let ttl = ttl_at(&hit.wire, "bounded.example.");
    assert!((59..=60).contains(&ttl), "ttl was {ttl}");
    cache.close();
}

fn ttl_at(wire: &[u8], name: &str) -> u32 {
    let offset = 12 + name_wire(name).len() + 4 + name_wire(name).len() + 4;
    u32::from_be_bytes([
        wire[offset],
        wire[offset + 1],
        wire[offset + 2],
        wire[offset + 3],
    ])
}

#[test]
fn stale_fallback_serves_one_second_and_counts() {
    let mut config = config();
    config.stale_fallback_enabled = true;
    config.stale_fallback_seconds = 600;
    let cache = Cache::new(config.clone());
    assert!(store(&cache, "stale.example.", 300, &[[1, 1, 1, 1]]));
    force_expired(&cache, "stale.example.", 600);

    let request = query("stale.example.", TYPE_A);
    let hit = cache.get(&request, true).expect("stale candidate");
    assert!(hit.stale);
    assert_eq!(ttl_at(&hit.wire, "stale.example."), 1);
    assert_eq!(cache.stats().stale_hits, 1);

    let mut plain = config;
    plain.stale_fallback_enabled = false;
    plain.stale_fallback_seconds = 0;
    let cache = Cache::new(plain);
    assert!(store(&cache, "stale.example.", 300, &[[1, 1, 1, 1]]));
    force_expired(&cache, "stale.example.", 0);
    assert!(cache.get(&request, true).is_none());
    assert_eq!(cache.stats().entry_count, 0);
    cache.close();
}

#[test]
fn full_expiry_is_a_lazy_miss() {
    let cache = Cache::new(config());
    assert!(store(&cache, "expired.example.", 300, &[[1, 2, 3, 4]]));
    force_expired(&cache, "expired.example.", -1);
    assert!(cache
        .get(&query("expired.example.", TYPE_A), true)
        .is_none());
    assert_eq!(cache.stats().entry_count, 0);
    assert_eq!(cache.stats().evictions, 0, "lazy expiry is not an eviction");
    cache.close();
}

#[test]
fn refresh_slot_is_exclusive() {
    let cache = Cache::new(config());
    let request = query("refresh.example.", TYPE_A);
    assert!(store(&cache, "refresh.example.", 300, &[[1, 2, 3, 4]]));
    assert!(cache.refresh_begin(&request));
    assert!(!cache.refresh_begin(&request));
    cache.refresh_done(&request);
    assert!(cache.refresh_begin(&request));
    cache.refresh_done(&request);

    let unknown = query("unknown.example.", TYPE_A);
    assert!(!cache.refresh_begin(&unknown));
    cache.close();
}

#[test]
fn single_flight_recheck_does_not_count() {
    let cache = Cache::new(config());
    let request = query("once.example.", TYPE_A);
    assert!(cache.get(&request, true).is_none());
    assert!(store(&cache, "once.example.", 300, &[[192, 0, 2, 1]]));
    assert!(cache.get(&request, false).is_some());
    let stats = cache.stats();
    assert_eq!((stats.total_hits, stats.total_misses), (0, 1));
    cache.close();
}

#[test]
fn a_stale_recheck_does_not_count_as_a_stale_hit() {
    let mut config = config();
    config.stale_fallback_enabled = true;
    config.stale_fallback_seconds = 600;
    let cache = Cache::new(config);
    assert!(store(&cache, "recheck.example.", 300, &[[192, 0, 2, 9]]));
    force_expired(&cache, "recheck.example.", 600);

    let request = query("recheck.example.", TYPE_A);
    assert!(cache.get(&request, false).is_some());
    assert_eq!(cache.stats().stale_hits, 0);
    assert!(cache.get(&request, true).is_some());
    assert_eq!(cache.stats().stale_hits, 1);
    cache.close();
}

#[test]
fn disabling_the_cache_releases_entries() {
    let cache = Cache::new(config());
    assert!(store(&cache, "off.example.", 300, &[[192, 0, 2, 2]]));
    assert_eq!(cache.stats().entry_count, 1);
    cache.update_policy(Config {
        enabled: false,
        ..Config::default()
    });
    assert_eq!(cache.stats().entry_count, 0);
    cache.close();
}

#[test]
fn disabled_cache_stores_and_looks_up_nothing() {
    let cache = Cache::new(Config::default());
    assert!(!store(&cache, "disabled.example.", 300, &[[192, 0, 2, 3]]));
    assert!(cache
        .get(&query("disabled.example.", TYPE_A), true)
        .is_none());
    assert_eq!(cache.stats().total_misses, 0);
    assert!(!cache.stats().enabled);
    cache.close();
}

#[test]
fn clear_drops_every_shard_and_keeps_the_lru_consistent() {
    let cache = Cache::new(config());
    for index in 0..128 {
        let name = format!("clear-{index}.example.");
        assert!(store(&cache, &name, 300, &[[10, 0, 0, 1]]));
    }
    cache.clear();
    assert_eq!(cache.stats().entry_count, 0);
    assert!(store(&cache, "after-clear.example.", 300, &[[10, 0, 0, 2]]));
    assert!(cache
        .get(&query("after-clear.example.", TYPE_A), true)
        .is_some());
    cache.close();
}

#[test]
fn shards_evict_the_least_recently_used_entry() {
    let mut config = config();
    config.mode = crate::policy::TtlMode::FollowDnsTtl;
    let cache = Cache::new(config);
    for index in 0..DEFAULT_MAX_ENTRIES + 64 {
        let name = format!("bulk-{index}.example.");
        assert!(store(&cache, &name, 300, &[[10, 0, 0, 1]]));
    }
    let stats = cache.stats();
    assert!(stats.entry_count <= stats.max_entries);
    assert!(stats.evictions > 0);
    cache.close();
}

#[test]
fn snapshot_is_hot_first_and_capped() {
    let cache = Cache::new(config());
    for index in 0..3 {
        let name = format!("snapshot-{index}.example.");
        let request = query(&name, TYPE_A);
        assert!(store(&cache, &name, 300, &[[93, 184, 216, 34]]));
        for _ in 0..index {
            cache.get(&request, true);
        }
    }
    let entries = cache.snapshot(10);
    assert_eq!(entries.len(), 3);
    assert_eq!(entries[0].query_name, b"snapshot-2.example");
    assert_eq!(entries[0].hit_count, 2);
    assert!(entries[0].response_size > 0);
    assert!(entries[0].last_hit_at_ms > 0);
    assert_eq!(cache.snapshot(1).len(), 1);

    force_expired(&cache, "snapshot-2.example.", -1);
    let entries = cache.snapshot(10);
    assert!(entries
        .iter()
        .all(|entry| entry.query_name != b"snapshot-2.example"));
    cache.close();
}

#[test]
fn sweeper_reclaims_only_entries_past_the_stale_deadline() {
    let cache = Cache::new(config());
    assert!(store(&cache, "sweep-live.example.", 300, &[[10, 0, 0, 3]]));
    assert!(store(&cache, "sweep-dead.example.", 300, &[[10, 0, 0, 4]]));
    force_expired(&cache, "sweep-dead.example.", -1);
    cache.sweep_expired(Instant::now());
    assert_eq!(cache.stats().entry_count, 1);
    assert_eq!(cache.stats().evictions, 1);
    assert!(cache
        .get(&query("sweep-live.example.", TYPE_A), true)
        .is_some());
    cache.close();
}

#[test]
fn concurrent_workers_share_the_container() {
    let cache = Cache::new(config());
    let mut handles = Vec::new();
    for worker in 0..8 {
        let cache = Arc::clone(&cache);
        handles.push(std::thread::spawn(move || {
            for index in 0..64 {
                let name = format!("worker-{}.example.", worker % 5);
                let request = query(&name, TYPE_A);
                if index % 2 == 0 {
                    cache.get(&request, true);
                } else {
                    let response = answer(&name, 60, 0, &[[10, 0, 0, index as u8]]);
                    cache.put(&request, &response);
                }
            }
        }));
    }
    for handle in handles {
        handle.join().expect("worker");
    }
    let stats = cache.stats();
    assert!(stats.total_hits + stats.total_misses > 0);
    cache.close();
}

#[test]
fn same_key_replaces_the_previous_entry() {
    let cache = Cache::new(config());
    assert!(store(&cache, "replace.example.", 300, &[[10, 0, 0, 5]]));
    assert!(store(&cache, "replace.example.", 300, &[[10, 0, 0, 6]]));
    assert_eq!(cache.stats().entry_count, 1);
    let hit = cache
        .get(&query("replace.example.", TYPE_A), true)
        .expect("hit");
    assert_eq!(hit.ip_list, vec!["10.0.0.6"]);
    cache.close();
}

#[test]
fn snapshot_and_persistence_keep_explicit_metadata_and_the_original_key() {
    let cache = Cache::new(config());
    let key = b"lookup.example:1:1";
    let domain = b"explicit-metadata.example";
    let response = answer("lookup.example.", 300, 0, &[[192, 0, 2, 7]]);
    assert!(cache.put_keyed_meta(key, domain, TYPE_AAAA, 3, &response));
    let snapshot = cache.snapshot(1);
    assert_eq!(snapshot[0].key, key);
    assert_eq!(snapshot[0].query_name, domain);
    assert_eq!(
        (snapshot[0].query_type, snapshot[0].query_class),
        (TYPE_AAAA, 3)
    );

    let exported = cache.export();
    assert_eq!(exported.len(), 1);
    assert_eq!(exported[0].key, key);
    assert_eq!(exported[0].domain, domain);
    assert_eq!(exported[0].wire, response);
    assert_eq!((exported[0].qtype, exported[0].qclass), (TYPE_AAAA, 3));
    cache.clear();
    assert_eq!(cache.import(exported), 1);
    assert_eq!(cache.snapshot(1), snapshot);
    assert_eq!(
        cache.get_keyed(key, 0x9876, false).unwrap().ip_list,
        ["192.0.2.7"]
    );
    cache.close();
}

#[test]
fn importing_a_duplicate_key_replaces_data_without_growing_the_cache() {
    let cache = Cache::new(config());
    let request = query("restore.example.", TYPE_A);
    assert!(store(&cache, "restore.example.", 300, &[[192, 0, 2, 1]]));
    let exported = cache.export();
    cache.clear();
    assert_eq!(cache.import(exported.clone()), 1);
    let mut replacement = exported;
    replacement[0].wire = answer("restore.example.", 300, 0, &[[192, 0, 2, 2]]);
    replacement[0].ip_list = vec!["192.0.2.2".into()];
    replacement[0].resolved_ips = "192.0.2.2".into();
    assert_eq!(cache.import(replacement), 1);
    assert_eq!(cache.stats().entry_count, 1);
    let hit = cache.get(&request, true).unwrap();
    assert_eq!(hit.ip_list, ["192.0.2.2"]);
    assert_eq!(wire::parse_response(&hit.wire).unwrap().ips, ["192.0.2.2"]);
    cache.close();
}

#[test]
fn keyed_put_preserves_validation_and_borrows_the_domain() {
    let key = b"name:with:colon:28:65535";
    let (domain, qtype, qclass) = parse_key_parts(key).unwrap();
    assert_eq!(domain, b"name:with:colon");
    assert_eq!(domain.as_ptr(), key.as_ptr());
    assert_eq!((qtype, qclass), (28, 65535));
    let cache = Cache::new(config());
    let response = answer("example.", 300, 0, &[[192, 0, 2, 1]]);
    for invalid in [
        b"no-colon".as_slice(),
        b"example:1",
        b"example::1",
        b"example:65536:1",
        b"example:1:x",
    ] {
        assert!(!cache.put_keyed(invalid, &response));
    }
    assert!(cache.put_keyed(key, &response));
    assert_eq!(cache.snapshot(1)[0].query_name, domain);
    cache.close();
}

#[test]
fn malformed_queries_and_responses_are_rejected() {
    let cache = Cache::new(config());
    assert!(!cache.put(&[0u8; 4], &[0u8; 4]));
    assert!(cache.get(&[0u8; 4], true).is_none());
    assert!(!cache.put(&query("bad.example.", TYPE_A), &[0u8; 11]));
    cache.close();
}
