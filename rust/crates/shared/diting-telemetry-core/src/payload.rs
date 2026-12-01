use diting_payload_core::{put_text_u32 as put_text, Reader};

use crate::logagg::LogItem;
use crate::traffic::Delta;
use crate::uidcache::{Addr, FlowKey};

pub const LAYOUT_VERSION: u8 = 2;

fn item(reader: &mut Reader<'_>) -> Option<LogItem> {
    let blocked = reader.u8()? != 0;
    let cached = reader.u8()? != 0;
    let query_type = reader.i32()?;
    let response_time_ms = reader.i64()?;
    let timestamp_ms = reader.i64()?;
    let ttl = reader.i64()?;
    let domain = reader.text_u32_lossy()?;
    let app_name = reader.text_u32_lossy()?;
    let resolved_ips = reader.text_u32_lossy()?;
    let blocked_by = reader.text_u32_lossy()?;
    let error_message = reader.text_u32_lossy()?;
    let client_ip = reader.text_u32_lossy()?;
    let client_name = reader.text_u32_lossy()?;
    let protocol = reader.text_u32_lossy()?;
    let upstream_provider = reader.text_u32_lossy()?;
    let rcode = reader.text_u32_lossy()?;
    let cache_hit = reader.text_u32_lossy()?;
    Some(LogItem {
        domain,
        blocked,
        query_type,
        response_time_ms,
        app_name,
        resolved_ips,
        blocked_by,
        error_message,
        cached,
        timestamp_ms,
        ttl,
        client_ip,
        client_name,
        protocol,
        upstream_provider,
        rcode,
        cache_hit,
    })
}

fn put_item(out: &mut Vec<u8>, item: &LogItem) {
    out.push(u8::from(item.blocked));
    out.push(u8::from(item.cached));
    out.extend_from_slice(&item.query_type.to_le_bytes());
    out.extend_from_slice(&item.response_time_ms.to_le_bytes());
    out.extend_from_slice(&item.timestamp_ms.to_le_bytes());
    out.extend_from_slice(&item.ttl.to_le_bytes());
    put_text(out, &item.domain);
    put_text(out, &item.app_name);
    put_text(out, &item.resolved_ips);
    put_text(out, &item.blocked_by);
    put_text(out, &item.error_message);
    put_text(out, &item.client_ip);
    put_text(out, &item.client_name);
    put_text(out, &item.protocol);
    put_text(out, &item.upstream_provider);
    put_text(out, &item.rcode);
    put_text(out, &item.cache_hit);
}

pub fn decode_log_push(payload: &[u8]) -> Option<LogItem> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let item = item(&mut reader)?;
    if !reader.at_end() {
        return None;
    }
    Some(item)
}

pub fn encode_log_push(item: &LogItem) -> Vec<u8> {
    let mut out = Vec::with_capacity(96);
    out.push(LAYOUT_VERSION);
    put_item(&mut out, item);
    out
}

pub fn encode_log_batch(items: &[LogItem]) -> Vec<u8> {
    let mut out = Vec::with_capacity(1 + 4 + items.len() * 96);
    out.push(LAYOUT_VERSION);
    out.extend_from_slice(&(items.len() as u32).to_le_bytes());
    for item in items {
        put_item(&mut out, item);
    }
    out
}

pub fn decode_log_batch(payload: &[u8]) -> Option<Vec<LogItem>> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let count = reader.u32()? as usize;
    let mut items = Vec::with_capacity(count.min(64));
    for _ in 0..count {
        items.push(item(&mut reader)?);
    }
    if !reader.at_end() {
        return None;
    }
    Some(items)
}

pub fn encode_traffic_tick(deltas: &[Delta]) -> Vec<u8> {
    let mut out = Vec::with_capacity(1 + 4 + deltas.len() * 20);
    out.push(LAYOUT_VERSION);
    out.extend_from_slice(&(deltas.len() as u32).to_le_bytes());
    for delta in deltas {
        out.extend_from_slice(&delta.uid.to_le_bytes());
        out.extend_from_slice(&delta.tx.to_le_bytes());
        out.extend_from_slice(&delta.rx.to_le_bytes());
    }
    out
}

pub fn decode_traffic_tick(payload: &[u8]) -> Option<Vec<Delta>> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let count = reader.u32()? as usize;
    let mut deltas = Vec::with_capacity(count.min(64));
    for _ in 0..count {
        deltas.push(Delta {
            uid: reader.i32()?,
            tx: reader.u64()?,
            rx: reader.u64()?,
        });
    }
    if !reader.at_end() {
        return None;
    }
    Some(deltas)
}

pub fn decode_flow_lookup(payload: &[u8]) -> Option<(FlowKey, i64)> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let app = read_addr(&mut reader)?;
    let server = read_addr(&mut reader)?;
    let app_port = reader.i32()?;
    let server_port = reader.i32()?;
    let protocol = reader.i32()?;
    let now_ns = reader.i64()?;
    if !reader.at_end() {
        return None;
    }
    Some((
        FlowKey::new(app, app_port, server, server_port, protocol),
        now_ns,
    ))
}

pub fn decode_flow_store(payload: &[u8]) -> Option<(FlowKey, i64, i32)> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let app = read_addr(&mut reader)?;
    let server = read_addr(&mut reader)?;
    let app_port = reader.i32()?;
    let server_port = reader.i32()?;
    let protocol = reader.i32()?;
    let now_ns = reader.i64()?;
    let uid = reader.i32()?;
    if !reader.at_end() {
        return None;
    }
    Some((
        FlowKey::new(app, app_port, server, server_port, protocol),
        now_ns,
        uid,
    ))
}

pub fn encode_flow_key(key: &FlowKey, now_ns: i64, uid: Option<i32>) -> Vec<u8> {
    let mut out = Vec::with_capacity(64);
    out.push(LAYOUT_VERSION);
    for address in [key.app, key.server] {
        out.push(address.as_bytes().len() as u8);
        out.extend_from_slice(address.as_bytes());
    }
    out.extend_from_slice(&(key.app_port as i32).to_le_bytes());
    out.extend_from_slice(&(key.server_port as i32).to_le_bytes());
    out.extend_from_slice(&(key.protocol as i32).to_le_bytes());
    out.extend_from_slice(&now_ns.to_le_bytes());
    if let Some(uid) = uid {
        out.extend_from_slice(&uid.to_le_bytes());
    }
    out
}

fn read_addr(reader: &mut Reader<'_>) -> Option<Addr> {
    let length = reader.u8()? as usize;
    if length != 4 && length != 16 {
        return None;
    }
    Addr::from_bytes(reader.take(length)?)
}

#[cfg(test)]
mod tests;
