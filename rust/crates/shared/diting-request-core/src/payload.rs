use diting_payload_core::{put_i64, put_text_u32 as put_text, Reader};

use crate::match_rule::{decide, Decision};
use crate::rules::{normalize_all, Rule};

pub const LAYOUT_VERSION: u8 = 1;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct MatchRequest {
    pub scheme: String,
    pub host: String,
    pub path: String,
}

pub fn decode_rules(payload: &[u8]) -> Option<Vec<(String, String)>> {
    let mut reader = Reader::new(payload);
    let count = reader.count(8)?;
    let mut rules = Vec::with_capacity(count);
    for _ in 0..count {
        let kind = reader.text_u32()?;
        let pattern = reader.text_u32()?;
        rules.push((kind, pattern));
    }
    if !reader.at_end() {
        return None;
    }
    Some(rules)
}

pub fn build_rules(rules: &[(String, String)]) -> Vec<Rule> {
    normalize_all(rules)
}

pub fn decode_match(payload: &[u8]) -> Option<MatchRequest> {
    let mut reader = Reader::new(payload);
    let request = MatchRequest {
        scheme: reader.text_u32()?,
        host: reader.text_u32()?,
        path: reader.text_u32()?,
    };
    if !reader.at_end() {
        return None;
    }
    Some(request)
}

pub fn encode_match(rules: &[Rule], request: &MatchRequest) -> Vec<u8> {
    let decision = decide(rules, &request.scheme, &request.host, &request.path);
    encode_decision(&decision)
}

fn encode_decision(decision: &Decision) -> Vec<u8> {
    let mut body = Vec::with_capacity(decision.pattern.len() + decision.domain_host.len() + 24);
    put_i64(&mut body, i64::from(decision.matched));
    put_i64(&mut body, i64::from(decision.blocked));
    put_text(&mut body, &decision.pattern);
    put_text(&mut body, &decision.domain_host);
    body
}

#[cfg(test)]
mod tests;
