use diting_payload_core::{put_text_u32 as put_text, Reader};

use crate::tuning::Tuning;

pub const LAYOUT_VERSION: u8 = 1;

pub const TUNING_FIELDS: usize = 15;

pub fn encode_target(host: &str, port: &str) -> Vec<u8> {
    let mut out = vec![LAYOUT_VERSION];
    put_text(&mut out, host);
    put_text(&mut out, port);
    out
}

pub fn decode_target(payload: &[u8]) -> Option<(String, String)> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let host = reader.text_u32_lossy()?;
    let port = reader.text_u32_lossy()?;
    if !reader.at_end() {
        return None;
    }
    Some((host, port))
}

pub fn encode_address(address: &str) -> Vec<u8> {
    let mut out = vec![LAYOUT_VERSION];
    put_text(&mut out, address);
    out
}

pub fn decode_address(payload: &[u8]) -> Option<String> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let address = reader.text_u32_lossy()?;
    if !reader.at_end() {
        return None;
    }
    Some(address)
}

pub fn encode_tuning(tuning: &Tuning) -> Vec<u8> {
    let mut out = Vec::with_capacity(1 + TUNING_FIELDS * 8);
    out.push(LAYOUT_VERSION);
    for field in tuning.fields() {
        out.extend_from_slice(&field.to_le_bytes());
    }
    out
}

pub fn decode_tuning(payload: &[u8]) -> Option<Tuning> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let mut fields = [0i64; TUNING_FIELDS];
    for field in fields.iter_mut() {
        *field = reader.i64()?;
    }
    if !reader.at_end() {
        return None;
    }
    Some(Tuning::from_fields(fields))
}

pub fn encode_ids(ids: &[u64]) -> Vec<u8> {
    let mut out = Vec::with_capacity(1 + 4 + ids.len() * 8);
    out.push(LAYOUT_VERSION);
    out.extend_from_slice(&(ids.len() as u32).to_le_bytes());
    for id in ids {
        out.extend_from_slice(&id.to_le_bytes());
    }
    out
}

pub fn decode_ids(payload: &[u8]) -> Option<Vec<u64>> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let count = reader.u32()? as usize;
    if count > payload.len() / 8 {
        return None;
    }
    let mut ids = Vec::with_capacity(count.min(64));
    for _ in 0..count {
        ids.push(reader.u64()?);
    }
    if !reader.at_end() {
        return None;
    }
    Some(ids)
}

#[cfg(test)]
mod tests;
