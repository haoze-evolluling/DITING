use crate::bits::{read_u16, RECORD_HEADER_LEN};
use crate::name::unpack_name;

/// Smallest possible wire encoding of a question: root name plus qtype/qclass.
pub const MIN_QUESTION_WIRE_LEN: usize = 1 + 4;
/// Smallest possible wire encoding of a resource record: root owner name plus
/// the fixed record header (empty RDATA is allowed).
pub const MIN_RECORD_WIRE_LEN: usize = 1 + RECORD_HEADER_LEN;

/// Clamps a section's preallocation to what the remaining wire bytes can hold.
///
/// Header counts are attacker-controlled, so reserving `count` elements up
/// front lets a 12-byte message with forged counts allocate megabytes before
/// parsing fails. Every element needs at least `min_element_len` wire bytes,
/// making `remaining / min_element_len` a sound upper bound; for well-formed
/// messages it equals `count`.
pub fn section_capacity(count: u16, remaining: usize, min_element_len: usize) -> usize {
    usize::from(count).min(remaining / min_element_len.max(1))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct MessageHeader {
    pub id: u16,
    pub flags: u16,
    pub question_count: u16,
    pub answer_count: u16,
    pub authority_count: u16,
    pub additional_count: u16,
}

impl MessageHeader {
    pub fn is_response(self) -> bool {
        self.flags & 0x8000 != 0
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Question {
    pub name: String,
    pub qtype: u16,
    pub qclass: u16,
}

pub fn parse_header(wire: &[u8]) -> Option<MessageHeader> {
    if wire.len() < 12 {
        return None;
    }
    Some(MessageHeader {
        id: read_u16(wire, 0)?,
        flags: read_u16(wire, 2)?,
        question_count: read_u16(wire, 4)?,
        answer_count: read_u16(wire, 6)?,
        authority_count: read_u16(wire, 8)?,
        additional_count: read_u16(wire, 10)?,
    })
}

pub fn parse_question(wire: &[u8], offset: usize, strict: bool) -> Option<(Question, usize)> {
    let (name, mut next) = unpack_name(wire, offset, wire.len())?;
    if strict && next + 4 > wire.len() {
        return None;
    }
    let qtype = match read_u16(wire, next) {
        Some(value) => {
            next += 2;
            value
        }
        None => {
            return Some((
                Question {
                    name,
                    qtype: 0,
                    qclass: 0,
                },
                wire.len(),
            ))
        }
    };
    if next == wire.len() {
        return Some((
            Question {
                name,
                qtype,
                qclass: 0,
            },
            next,
        ));
    }
    let qclass = match read_u16(wire, next) {
        Some(value) => {
            next += 2;
            value
        }
        None => {
            return Some((
                Question {
                    name,
                    qtype,
                    qclass: 0,
                },
                wire.len(),
            ))
        }
    };
    Some((
        Question {
            name,
            qtype,
            qclass,
        },
        next,
    ))
}
