use diting_payload_core::{put_bytes_u16 as push_text, Reader};

use crate::message::Extracted;

pub const LAYOUT_VERSION: u8 = 1;

pub const FLAG_BLOCKED: u8 = 1 << 0;
pub const FLAG_RECURSION_AVAILABLE: u8 = 1 << 0;

const QUERY_HEADER: usize = 1 + 1 + 2 + 2;
const VALIDATION_LEN: usize = 1 + 1 + 2;
const EXTRACT_HEADER: usize = 1 + 2 + 1;

pub fn encode_query_info(valid: bool, name: &str, qtype: u16) -> Result<Vec<u8>, String> {
    let mut out = Vec::with_capacity(QUERY_HEADER + name.len());
    out.push(LAYOUT_VERSION);
    out.push(u8::from(valid));
    out.extend_from_slice(&qtype.to_le_bytes());
    push_text(&mut out, name.as_bytes())?;
    Ok(out)
}

pub fn decode_query_info(payload: &[u8]) -> Option<(bool, String, u16)> {
    if payload.len() < QUERY_HEADER || payload[0] != LAYOUT_VERSION {
        return None;
    }
    let valid = match payload[1] {
        0 => false,
        1 => true,
        _ => return None,
    };
    let qtype = u16::from_le_bytes(payload[2..4].try_into().ok()?);
    let length = u16::from_le_bytes(payload[4..6].try_into().ok()?) as usize;
    if payload.len() - QUERY_HEADER != length {
        return None;
    }
    let name = std::str::from_utf8(&payload[QUERY_HEADER..]).ok()?;
    Some((valid, name.to_string(), qtype))
}

pub fn encode_validation(status: u8, rcode: u16) -> Vec<u8> {
    let mut out = Vec::with_capacity(VALIDATION_LEN);
    out.push(LAYOUT_VERSION);
    out.push(status);
    out.extend_from_slice(&rcode.to_le_bytes());
    out
}

pub fn decode_validation(payload: &[u8]) -> Option<(u8, u16)> {
    if payload.len() != VALIDATION_LEN || payload[0] != LAYOUT_VERSION {
        return None;
    }
    let rcode = u16::from_le_bytes(payload[2..4].try_into().ok()?);
    Some((payload[1], rcode))
}

pub fn encode_extracted(extracted: &Extracted) -> Result<Vec<u8>, String> {
    let question = extracted.question_name.as_bytes();
    let mut out = Vec::with_capacity(
        EXTRACT_HEADER
            + 2
            + question.len()
            + 2
            + extracted.addresses.len() * (1 + 4 + 2)
            + 2
            + extracted.chain_targets.len() * 3
            + 2
            + extracted.ips.len() * 2
            + 2
            + extracted.resolved_ips.len(),
    );
    out.push(LAYOUT_VERSION);
    out.extend_from_slice(&extracted.rcode.to_le_bytes());
    out.push(if extracted.blocked { FLAG_BLOCKED } else { 0 });
    push_text(&mut out, question)?;

    out.extend_from_slice(&count_u16(extracted.addresses.len())?.to_le_bytes());
    for record in &extracted.addresses {
        out.push(record.rrtype);
        out.extend_from_slice(&record.ttl.to_le_bytes());
        push_text(&mut out, &record.address)?;
    }

    out.extend_from_slice(&count_u16(extracted.chain_targets.len())?.to_le_bytes());
    for target in &extracted.chain_targets {
        out.push(target.kind.code());
        push_text(&mut out, target.domain.as_bytes())?;
    }

    out.extend_from_slice(&count_u16(extracted.ips.len())?.to_le_bytes());
    for ip in &extracted.ips {
        push_text(&mut out, ip.as_bytes())?;
    }

    push_text(&mut out, extracted.resolved_ips.as_bytes())?;
    Ok(out)
}

fn count_u16(count: usize) -> Result<u16, String> {
    u16::try_from(count).map_err(|_| format!("payload count {count} exceeds u16::MAX"))
}

pub fn decode_extracted(payload: &[u8]) -> Option<Extracted> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let rcode = reader.u16()?;
    let flags = reader.u8()?;
    if flags & !FLAG_BLOCKED != 0 {
        return None;
    }
    let question_name = reader.text_u16()?;
    let address_count = reader.u16()? as usize;
    let mut addresses = Vec::with_capacity(address_count);
    for _ in 0..address_count {
        let rrtype = reader.u8()?;
        if rrtype != 1 && rrtype != 28 {
            return None;
        }
        let ttl = reader.u32()?;
        let address = reader.bytes_u16()?;
        addresses.push(crate::message::AddressRecord {
            rrtype,
            ttl,
            address,
        });
    }
    let chain_count = reader.u16()? as usize;
    let mut chain_targets = Vec::with_capacity(chain_count);
    for _ in 0..chain_count {
        let kind = reader.u8()?;
        let domain = reader.text_u16()?;
        chain_targets.push(diting_dns_wire::ChainTarget {
            domain,
            kind: diting_dns_wire::ChainKind::from_code(kind)?,
        });
    }
    let ip_count = reader.u16()? as usize;
    let mut ips = Vec::with_capacity(ip_count);
    for _ in 0..ip_count {
        ips.push(reader.text_u16()?);
    }
    let resolved_ips = reader.text_u16()?;
    if !reader.at_end() {
        return None;
    }
    Some(Extracted {
        rcode,
        blocked: flags & FLAG_BLOCKED != 0,
        question_name,
        addresses,
        chain_targets,
        ips,
        resolved_ips,
    })
}

pub fn encode_reply(plan: &crate::reply::ReplyPlan) -> Result<Vec<u8>, String> {
    let mut out = Vec::with_capacity(6 + plan.answers.len() * 12);
    out.push(LAYOUT_VERSION);
    out.push(plan.status);
    out.extend_from_slice(&plan.rcode.to_le_bytes());
    out.push(if plan.recursion_available {
        FLAG_RECURSION_AVAILABLE
    } else {
        0
    });
    out.extend_from_slice(&count_u16(plan.answers.len())?.to_le_bytes());
    for answer in &plan.answers {
        out.extend_from_slice(&answer.rrtype.to_le_bytes());
        out.extend_from_slice(&answer.class.to_le_bytes());
        out.extend_from_slice(&answer.ttl.to_le_bytes());
        push_text(&mut out, answer.name.as_bytes())?;
        push_text(&mut out, &answer.rdata)?;
    }
    Ok(out)
}

pub fn decode_reply(payload: &[u8]) -> Option<crate::reply::ReplyPlan> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let status = reader.u8()?;
    if status > crate::reply::PLAN_NOT_APPLICABLE {
        return None;
    }
    let rcode = reader.u16()?;
    let flags = reader.u8()?;
    if flags & !FLAG_RECURSION_AVAILABLE != 0 {
        return None;
    }
    let answer_count = reader.u16()? as usize;
    let mut answers = Vec::with_capacity(answer_count);
    for _ in 0..answer_count {
        let rrtype = reader.u16()?;
        let class = reader.u16()?;
        let ttl = reader.u32()?;
        let name = reader.text_u16()?;
        let rdata = reader.bytes_u16()?;
        answers.push(crate::reply::ReplyRecord {
            rrtype,
            class,
            ttl,
            name,
            rdata,
        });
    }
    if !reader.at_end() {
        return None;
    }
    Some(crate::reply::ReplyPlan {
        status,
        rcode,
        recursion_available: flags & FLAG_RECURSION_AVAILABLE != 0,
        answers,
    })
}

pub fn encode_lookup(
    entry: Option<&diting_config_core::rewrite::Entry>,
) -> Result<Vec<u8>, String> {
    let mut out = vec![LAYOUT_VERSION, u8::from(entry.is_some())];
    if let Some(entry) = entry {
        push_text(&mut out, entry.cname.as_bytes())?;
        push_text(&mut out, entry.ip4.as_bytes())?;
        push_text(&mut out, entry.ip6.as_bytes())?;
    }
    Ok(out)
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct LookupResult {
    pub cname: String,
    pub ip4: String,
    pub ip6: String,
}

pub fn decode_lookup(payload: &[u8]) -> Option<Option<LookupResult>> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    match reader.u8()? {
        0 => {
            if reader.at_end() {
                Some(None)
            } else {
                None
            }
        }
        1 => {
            let result = LookupResult {
                cname: reader.text_u16()?,
                ip4: reader.text_u16()?,
                ip6: reader.text_u16()?,
            };
            if reader.at_end() {
                Some(Some(result))
            } else {
                None
            }
        }
        _ => None,
    }
}

pub fn encode_rewrite_entries(entries: &[(String, Vec<String>)]) -> Result<Vec<u8>, String> {
    let count = u32::try_from(entries.len())
        .map_err(|_| format!("payload count {} exceeds u32::MAX", entries.len()))?;
    let mut out = vec![LAYOUT_VERSION];
    out.extend_from_slice(&count.to_le_bytes());
    for (domain, targets) in entries {
        push_text(&mut out, domain.as_bytes())?;
        out.extend_from_slice(&count_u16(targets.len())?.to_le_bytes());
        for target in targets {
            push_text(&mut out, target.as_bytes())?;
        }
    }
    Ok(out)
}

pub fn decode_rewrite_entries(payload: &[u8]) -> Option<Vec<(String, Vec<String>)>> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let count = reader.u32()? as usize;
    let mut entries = Vec::with_capacity(count);
    for _ in 0..count {
        let domain = reader.text_u16()?;
        let target_count = reader.u16()? as usize;
        let mut targets = Vec::with_capacity(target_count);
        for _ in 0..target_count {
            targets.push(reader.text_u16()?);
        }
        entries.push((domain, targets));
    }
    if reader.at_end() {
        Some(entries)
    } else {
        None
    }
}

#[cfg(test)]
mod tests;
