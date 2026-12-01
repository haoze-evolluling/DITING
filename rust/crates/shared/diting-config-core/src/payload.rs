use diting_payload_core::{put_i64, put_text_u32 as put_text, Reader};

use crate::dns_config::{normalize, NormalizedConfig, Provider};
use crate::dynamic::DynamicBlock;
use crate::protocol::{parse_protocol, parse_response_type};
use crate::rewrite;

pub const LAYOUT_VERSION: u8 = 1;

pub const OP_DNS_CONFIG: u8 = 0;
pub const OP_PROTOCOL: u8 = 1;
pub const OP_RESPONSE_TYPE: u8 = 2;
pub const OP_DOMAIN: u8 = 4;
pub const OP_REWRITE: u8 = 5;

const STATUS_OK: u8 = 0;
const STATUS_ERROR: u8 = 1;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Request {
    DnsConfig {
        mode: String,
        block_response: String,
        enabled: bool,
        request_threshold: i64,
        window_seconds: i64,
        nxdomain_seconds: i64,
        providers: Vec<Provider>,
    },
    Protocol {
        text: String,
    },
    ResponseType {
        text: String,
    },
    Domain {
        domain: String,
    },
    Rewrite {
        targets: Vec<String>,
    },
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Response {
    Ok(Vec<u8>),
    Error(String),
}

fn ok_text(text: &str) -> Response {
    let mut body = Vec::with_capacity(text.len() + 4);
    put_text(&mut body, text);
    Response::Ok(body)
}

fn ok_i64(value: i64) -> Response {
    let mut body = Vec::with_capacity(8);
    put_i64(&mut body, value);
    Response::Ok(body)
}

pub fn decode_request(payload: &[u8]) -> Option<Request> {
    let mut reader = Reader::new(payload);
    let op = reader.u8()?;
    let request = match op {
        OP_DNS_CONFIG => {
            let mode = reader.text_u32()?;
            let block_response = reader.text_u32()?;
            let enabled = match reader.i64()? {
                0 => false,
                1 => true,
                _ => return None,
            };
            let request_threshold = reader.i64()?;
            let window_seconds = reader.i64()?;
            let nxdomain_seconds = reader.i64()?;
            let count = reader.count(16)?;
            let mut providers = Vec::with_capacity(count);
            for _ in 0..count {
                providers.push(Provider {
                    id: reader.text_u32()?,
                    protocol: reader.text_u32()?,
                    server: reader.text_u32()?,
                    url: reader.text_u32()?,
                    weight: reader.i64()?,
                });
            }
            Request::DnsConfig {
                mode,
                block_response,
                enabled,
                request_threshold,
                window_seconds,
                nxdomain_seconds,
                providers,
            }
        }
        OP_PROTOCOL => Request::Protocol {
            text: reader.text_u32()?,
        },
        OP_RESPONSE_TYPE => Request::ResponseType {
            text: reader.text_u32()?,
        },
        OP_DOMAIN => Request::Domain {
            domain: reader.text_u32()?,
        },
        OP_REWRITE => {
            let count = reader.count(4)?;
            let mut targets = Vec::with_capacity(count);
            for _ in 0..count {
                targets.push(reader.text_u32()?);
            }
            Request::Rewrite { targets }
        }
        _ => return None,
    };
    if !reader.at_end() {
        return None;
    }
    Some(request)
}

pub fn handle(request: Request) -> Response {
    match request {
        Request::DnsConfig {
            mode,
            block_response,
            enabled,
            request_threshold,
            window_seconds,
            nxdomain_seconds,
            providers,
        } => {
            let dynamic = DynamicBlock::normalized(
                enabled,
                request_threshold,
                window_seconds,
                nxdomain_seconds,
            );
            match normalize(&mode, &block_response, dynamic, &providers) {
                Ok(config) => Response::Ok(encode_config(&config)),
                Err(message) => Response::Error(message),
            }
        }
        Request::Protocol { text } => ok_i64(parse_protocol(&text).code()),
        Request::ResponseType { text } => ok_i64(parse_response_type(&text).code()),
        Request::Domain { domain } => ok_text(&rewrite::normalize_domain(&domain)),
        Request::Rewrite { targets } => {
            let entry = rewrite::classify(&targets).unwrap_or_default();
            let mut body =
                Vec::with_capacity(entry.cname.len() + entry.ip4.len() + entry.ip6.len() + 12);
            put_text(&mut body, &entry.cname);
            put_text(&mut body, &entry.ip4);
            put_text(&mut body, &entry.ip6);
            Response::Ok(body)
        }
    }
}

fn encode_config(config: &NormalizedConfig) -> Vec<u8> {
    let mut body = Vec::new();
    put_text(&mut body, config.mode);
    put_i64(&mut body, config.block_response.code());
    put_i64(&mut body, i64::from(config.dynamic.enabled));
    put_i64(&mut body, config.dynamic.request_threshold);
    put_i64(&mut body, config.dynamic.window_seconds);
    put_i64(&mut body, config.dynamic.nxdomain_seconds);
    put_i64(&mut body, config.providers.len() as i64);
    for provider in &config.providers {
        put_text(&mut body, &provider.id);
        put_text(&mut body, provider.protocol.name());
        put_text(&mut body, &provider.server);
        put_text(&mut body, &provider.url);
        put_i64(&mut body, provider.weight);
    }
    body
}

pub fn encode_response(response: Response) -> Vec<u8> {
    match response {
        Response::Ok(body) => {
            let mut out = Vec::with_capacity(body.len() + 1);
            out.push(STATUS_OK);
            out.extend_from_slice(&body);
            out
        }
        Response::Error(message) => {
            let mut out = Vec::with_capacity(message.len() + 5);
            out.push(STATUS_ERROR);
            put_text(&mut out, &message);
            out
        }
    }
}

#[cfg(test)]
mod tests;
