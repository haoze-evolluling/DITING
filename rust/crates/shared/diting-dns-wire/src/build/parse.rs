use std::net::IpAddr;

use crate::bits::{read_record_header, RECORD_HEADER_LEN};
use crate::build::edns::{decode_options, EdnsOption, OptBuilder};
use crate::build::message::{encode_message, MessageSections, ResourceRecord};
use crate::build::parse_rdata::parse_rdata;
use crate::build::rdata::RData;
use crate::build::types::{SVCB_KEY_IPV6HINT, TYPE_OPT};
use crate::message::{
    parse_header, parse_question, section_capacity, Question, MIN_QUESTION_WIRE_LEN,
    MIN_RECORD_WIRE_LEN,
};
use crate::name::unpack_name;

const FLAG_QR: u16 = 0x8000;
const FLAG_TC: u16 = 0x0200;
const RCODE_MASK: u16 = 0x000f;
const EXT_RCODE_SHIFT: u32 = 24;
const VERSION_SHIFT: u32 = 16;
const DO_BIT: u32 = 0x8000;
const Z_MASK: u32 = 0x7fff;
const DEFAULT_UDP_SIZE: u16 = 1232;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ParsedMessage {
    pub id: u16,
    pub flags: u16,
    pub questions: Vec<Question>,
    pub answers: Vec<ResourceRecord>,
    pub authorities: Vec<ResourceRecord>,
    pub additionals: Vec<ResourceRecord>,
    pub opt: Option<OptBuilder>,
}

impl ParsedMessage {
    pub fn parse(wire: &[u8]) -> Option<Self> {
        let header = parse_header(wire)?;

        let mut offset = 12usize;
        let mut questions = Vec::with_capacity(section_capacity(
            header.question_count,
            wire.len().saturating_sub(offset),
            MIN_QUESTION_WIRE_LEN,
        ));
        for _ in 0..header.question_count {
            let (question, next) = parse_question(wire, offset, true)?;
            if next <= offset {
                return None;
            }
            questions.push(question);
            offset = next;
        }
        if questions.len() != usize::from(header.question_count) {
            return None;
        }

        let mut opt = None;

        let mut answers = Vec::with_capacity(section_capacity(
            header.answer_count,
            wire.len().saturating_sub(offset),
            MIN_RECORD_WIRE_LEN,
        ));
        offset = parse_section(
            wire,
            offset,
            header.answer_count,
            false,
            &mut answers,
            &mut opt,
        )?;

        let mut authorities = Vec::with_capacity(section_capacity(
            header.authority_count,
            wire.len().saturating_sub(offset),
            MIN_RECORD_WIRE_LEN,
        ));
        offset = parse_section(
            wire,
            offset,
            header.authority_count,
            false,
            &mut authorities,
            &mut opt,
        )?;

        let mut additionals = Vec::with_capacity(section_capacity(
            header.additional_count,
            wire.len().saturating_sub(offset),
            MIN_RECORD_WIRE_LEN,
        ));
        parse_section(
            wire,
            offset,
            header.additional_count,
            true,
            &mut additionals,
            &mut opt,
        )?;

        Some(Self {
            id: header.id,
            flags: header.flags,
            questions,
            answers,
            authorities,
            additionals,
            opt,
        })
    }

    pub fn to_wire(&self) -> Option<Vec<u8>> {
        encode_message(MessageSections {
            id: self.id,
            flags: self.flags,
            questions: &self.questions,
            answers: &self.answers,
            authorities: &self.authorities,
            additionals: &self.additionals,
            opt: self.opt.as_ref(),
        })
    }

    pub fn rcode(&self) -> u8 {
        let low = (self.flags & RCODE_MASK) as u8;
        match &self.opt {
            Some(opt) => (opt.ext_rcode << 4) | low,
            None => low,
        }
    }

    pub fn set_rcode(&mut self, rcode: u8) {
        if rcode <= 0x0f {
            self.flags = (self.flags & !RCODE_MASK) | u16::from(rcode);
            if let Some(opt) = &mut self.opt {
                opt.ext_rcode = 0;
            }
        } else {
            self.flags &= !RCODE_MASK;
            let extended = rcode >> 4;
            self.opt
                .get_or_insert_with(|| OptBuilder::new(DEFAULT_UDP_SIZE))
                .ext_rcode = extended;
        }
    }

    pub fn is_response(&self) -> bool {
        self.flags & FLAG_QR != 0
    }

    pub fn question(&self) -> Option<&Question> {
        self.questions.first()
    }

    pub fn answer_addrs(&self) -> Vec<IpAddr> {
        self.answers
            .iter()
            .filter_map(|record| match &record.rdata {
                RData::A(address) => Some(IpAddr::V4(*address)),
                RData::Aaaa(address) => Some(IpAddr::V6(*address)),
                _ => None,
            })
            .collect()
    }

    pub fn answer_cnames(&self) -> Vec<String> {
        self.answers
            .iter()
            .filter_map(|record| match &record.rdata {
                RData::Cname(target) => Some(target.clone()),
                _ => None,
            })
            .collect()
    }

    /// Returns whether anything changed. Used when IPv6 answers are suppressed so
    pub fn strip_ipv6_hints(&mut self) -> bool {
        let mut changed = false;
        for record in self
            .answers
            .iter_mut()
            .chain(self.authorities.iter_mut())
            .chain(self.additionals.iter_mut())
        {
            match &mut record.rdata {
                RData::Https(svcb) | RData::Svcb(svcb) => {
                    let before = svcb.params.len();
                    svcb.params.retain(|param| param.key != SVCB_KEY_IPV6HINT);
                    changed |= svcb.params.len() != before;
                }
                _ => {}
            }
        }
        changed
    }

    pub fn take_opt(&mut self) -> Option<OptBuilder> {
        self.opt.take()
    }

    pub fn opt_options(&self) -> &[EdnsOption] {
        match &self.opt {
            Some(opt) => &opt.options,
            None => &[],
        }
    }

    pub fn push_opt_option(&mut self, option: EdnsOption) {
        self.opt
            .get_or_insert_with(|| OptBuilder::new(DEFAULT_UDP_SIZE))
            .options
            .push(option);
    }

    pub fn remove_opt_option(&mut self, code: u16) -> bool {
        let Some(opt) = &mut self.opt else {
            return false;
        };
        let before = opt.options.len();
        opt.options.retain(|option| option.code() != code);
        opt.options.len() != before
    }

    pub fn truncate_to(&mut self, max: usize) -> bool {
        match self.to_wire() {
            Some(wire) if wire.len() <= max => return false,
            None => return false,
            Some(_) => {}
        }

        self.flags |= FLAG_TC;
        while !self.additionals.is_empty() && !self.fits(max) {
            self.additionals.pop();
        }
        while !self.authorities.is_empty() && !self.fits(max) {
            self.authorities.pop();
        }
        while !self.answers.is_empty() && !self.fits(max) {
            self.answers.pop();
        }
        true
    }

    fn fits(&self, max: usize) -> bool {
        self.to_wire().is_some_and(|wire| wire.len() <= max)
    }
}

fn parse_section(
    wire: &[u8],
    mut offset: usize,
    count: u16,
    recognize_opt: bool,
    records: &mut Vec<ResourceRecord>,
    opt: &mut Option<OptBuilder>,
) -> Option<usize> {
    for _ in 0..count {
        let (name, next) = unpack_name(wire, offset, wire.len())?;
        let header = read_record_header(wire, next)?;
        let rdata_start = next + RECORD_HEADER_LEN;
        let rdata_end = rdata_start.checked_add(header.rd_length)?;
        if rdata_end > wire.len() {
            return None;
        }

        if recognize_opt && header.rrtype == TYPE_OPT && opt.is_none() && name == "." {
            let options = decode_options(&wire[rdata_start..rdata_end])?;
            *opt = Some(OptBuilder {
                udp_size: header.class,
                do_bit: header.ttl & DO_BIT != 0,
                ext_rcode: (header.ttl >> EXT_RCODE_SHIFT) as u8,
                version: (header.ttl >> VERSION_SHIFT) as u8,
                z: (header.ttl & Z_MASK) as u16,
                options,
            });
        } else {
            let rdata = parse_rdata(wire, rdata_start, header.rd_length, header.rrtype)?;
            records.push(ResourceRecord {
                name,
                rtype: header.rrtype,
                class: header.class,
                ttl: header.ttl,
                rdata,
            });
        }
        offset = rdata_end;
    }
    Some(offset)
}
