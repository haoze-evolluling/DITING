use super::*;

fn original_race(events: &[RaceEvent]) -> Vec<u8> {
    let mut out = Vec::with_capacity(4 + events.len() * 96);
    push_u32(&mut out, events.len() as u32);
    for event in events {
        push_str(&mut out, &event.query_name);
        push_i32(&mut out, i32::from(event.query_type));
        push_str(&mut out, &event.strategy);
        push_i32(&mut out, event.provider_count as i32);
        push_u8(&mut out, u8::from(event.success));
        push_i64(&mut out, event.elapsed_ms);
        push_str(&mut out, &event.selected_provider_id);
        push_i64(&mut out, event.selected_elapsed_ms);
        push_str(&mut out, &event.winner_provider_id);
        push_i64(&mut out, event.winner_elapsed_ms);
        push_u8(&mut out, u8::from(event.fallback_used));
        push_u8(&mut out, u8::from(event.fallback_success));
        push_str(&mut out, &event.error_message);
    }
    out
}

fn original_bootstrap(events: &[BootstrapEvent]) -> Vec<u8> {
    let mut out = Vec::with_capacity(4 + events.len() * 64);
    push_u32(&mut out, events.len() as u32);
    for event in events {
        push_str(&mut out, &event.ip_id);
        push_str(&mut out, &event.ip_name);
        push_str(&mut out, &event.ip);
        push_str(&mut out, &event.host);
        push_u8(&mut out, u8::from(event.success));
        push_i64(&mut out, event.elapsed_ms);
        push_u8(&mut out, u8::from(event.fallback_used));
        push_str(&mut out, &event.error_message);
    }
    out
}

#[test]
fn race_fields_and_large_batches_keep_bytes_without_spare_capacity() {
    for count in [0, 1, 2, 50, 100] {
        for length in [0, 1, 63, 64, 65, 4096] {
            let events: Vec<_> = (0..count)
                .map(|index| RaceEvent {
                    query_name: "域名\0.test".repeat(length),
                    query_type: if index % 2 == 0 { 0 } else { u16::MAX },
                    strategy: "smart_prediction".repeat(length),
                    provider_count: [i64::MIN, i64::MAX, -1, 0, 6][index % 5],
                    success: index % 2 == 0,
                    elapsed_ms: [i64::MIN, i64::MAX, 0][index % 3],
                    selected_provider_id: "selected-id".repeat(length),
                    selected_elapsed_ms: -17,
                    winner_provider_id: "赢家".repeat(length),
                    winner_elapsed_ms: 19,
                    fallback_used: index % 3 == 0,
                    fallback_success: index % 4 == 0,
                    error_message: "error\nmessage\0".repeat(length),
                })
                .collect();
            let payload = race_batch_payload(&events);
            assert_eq!(payload, original_race(&events));
            assert_eq!(payload.capacity(), payload.len(), "精确预留整个竞速批次");
        }
    }
}

#[test]
fn bootstrap_fields_and_large_batches_keep_bytes_without_spare_capacity() {
    for count in [0, 1, 2, 50, 100] {
        for length in [0, 1, 63, 64, 65, 4096] {
            let events: Vec<_> = (0..count)
                .map(|index| BootstrapEvent {
                    ip_id: "bootstrap-id".repeat(length),
                    ip_name: "名称\0".repeat(length),
                    ip: "2001:db8::1".repeat(length),
                    host: "host.test".repeat(length),
                    success: index % 2 == 0,
                    elapsed_ms: [i64::MIN, i64::MAX, 0][index % 3],
                    fallback_used: index % 3 == 0,
                    error_message: "error\nmessage".repeat(length),
                })
                .collect();
            let payload = bootstrap_batch_payload(&events);
            assert_eq!(payload, original_bootstrap(&events));
            assert_eq!(payload.capacity(), payload.len(), "精确预留整个引导批次");
        }
    }
}
