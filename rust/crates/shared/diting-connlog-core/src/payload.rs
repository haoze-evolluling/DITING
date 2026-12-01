use diting_payload_core::{put_text_u32, Reader};

pub const LAYOUT_VERSION: u8 = 1;

const HEADER: usize = 1 + 4 + 4;

#[derive(Debug, Clone, PartialEq)]
pub struct MarkRequest {
    pub prefix: String,
    pub app: String,
    pub dest: String,
    pub port: i32,
    pub protocol: i32,
    pub reason: String,
}

pub fn decode_mark(payload: &[u8]) -> Option<MarkRequest> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let port = reader.i32()?;
    let protocol = reader.i32()?;
    let prefix = reader.text_u32()?;
    let app = reader.text_u32()?;
    let dest = reader.text_u32()?;
    let reason = reader.text_u32()?;
    if !reader.at_end() {
        return None;
    }
    Some(MarkRequest {
        prefix,
        app,
        dest,
        port,
        protocol,
        reason,
    })
}

pub fn encode_mark(
    prefix: &str,
    app: &str,
    dest: &str,
    port: i32,
    protocol: i32,
    reason: &str,
) -> Vec<u8> {
    let mut out = Vec::with_capacity(HEADER + prefix.len() + app.len() + dest.len() + reason.len());
    out.push(LAYOUT_VERSION);
    out.extend_from_slice(&port.to_le_bytes());
    out.extend_from_slice(&protocol.to_le_bytes());
    for text in [prefix, app, dest, reason] {
        put_text_u32(&mut out, text);
    }
    out
}

#[cfg(test)]
mod tests;
