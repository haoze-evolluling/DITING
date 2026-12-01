pub const RECORD_HEADER_LEN: usize = 10;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct RecordHeader {
    pub rrtype: u16,
    pub class: u16,
    pub ttl: u32,
    pub rd_length: usize,
}

pub fn read_u16(wire: &[u8], offset: usize) -> Option<u16> {
    let bytes = wire.get(offset..offset + 2)?;
    Some(u16::from_be_bytes([bytes[0], bytes[1]]))
}

pub fn read_u32(wire: &[u8], offset: usize) -> Option<u32> {
    let bytes = wire.get(offset..offset + 4)?;
    Some(u32::from_be_bytes([bytes[0], bytes[1], bytes[2], bytes[3]]))
}

/// 读取域名之后固定 10 字节的资源记录头；越界返回 `None`。
pub fn read_record_header(wire: &[u8], offset: usize) -> Option<RecordHeader> {
    Some(RecordHeader {
        rrtype: read_u16(wire, offset)?,
        class: read_u16(wire, offset + 2)?,
        ttl: read_u32(wire, offset + 4)?,
        rd_length: read_u16(wire, offset + 8)? as usize,
    })
}
