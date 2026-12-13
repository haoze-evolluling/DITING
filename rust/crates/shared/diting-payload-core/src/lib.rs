pub struct Reader<'a> {
    data: &'a [u8],
    position: usize,
}

impl<'a> Reader<'a> {
    pub const fn new(data: &'a [u8]) -> Self {
        Reader { data, position: 0 }
    }

    pub fn with_layout(data: &'a [u8], layout: u8) -> Option<Self> {
        let mut reader = Reader::new(data);
        if reader.u8()? != layout {
            return None;
        }
        Some(reader)
    }

    pub const fn position(&self) -> usize {
        self.position
    }

    pub fn remaining(&self) -> usize {
        self.data.len() - self.position
    }

    pub fn at_end(&self) -> bool {
        self.position == self.data.len()
    }

    pub fn take(&mut self, length: usize) -> Option<&'a [u8]> {
        let end = self.position.checked_add(length)?;
        if end > self.data.len() {
            return None;
        }
        let slice = &self.data[self.position..end];
        self.position = end;
        Some(slice)
    }

    pub fn u8(&mut self) -> Option<u8> {
        Some(self.take(1)?[0])
    }

    pub fn u16(&mut self) -> Option<u16> {
        Some(u16::from_le_bytes(self.take(2)?.try_into().ok()?))
    }

    pub fn u32(&mut self) -> Option<u32> {
        Some(u32::from_le_bytes(self.take(4)?.try_into().ok()?))
    }

    pub fn i32(&mut self) -> Option<i32> {
        Some(i32::from_le_bytes(self.take(4)?.try_into().ok()?))
    }

    pub fn i64(&mut self) -> Option<i64> {
        Some(i64::from_le_bytes(self.take(8)?.try_into().ok()?))
    }

    pub fn u64(&mut self) -> Option<u64> {
        Some(u64::from_le_bytes(self.take(8)?.try_into().ok()?))
    }

    pub fn bytes_u16(&mut self) -> Option<Vec<u8>> {
        let length = self.u16()? as usize;
        Some(self.take(length)?.to_vec())
    }

    pub fn bytes_u32(&mut self) -> Option<Vec<u8>> {
        let length = self.u32()? as usize;
        Some(self.take(length)?.to_vec())
    }

    pub fn text_u16(&mut self) -> Option<String> {
        String::from_utf8(self.bytes_u16()?).ok()
    }

    pub fn text_u32(&mut self) -> Option<String> {
        String::from_utf8(self.bytes_u32()?).ok()
    }

    pub fn text_u32_lossy(&mut self) -> Option<String> {
        let length = self.u32()? as usize;
        Some(String::from_utf8_lossy(self.take(length)?).into_owned())
    }

    pub fn count(&mut self, stride: usize) -> Option<usize> {
        let count = self.i64()?;
        if count < 0 || count as usize > self.data.len() {
            return None;
        }
        let count = count as usize;
        if count.saturating_mul(stride) > self.remaining() {
            return None;
        }
        Some(count)
    }
}

pub fn put_u16(out: &mut Vec<u8>, value: u16) {
    out.extend_from_slice(&value.to_le_bytes());
}

pub fn put_u32(out: &mut Vec<u8>, value: u32) {
    out.extend_from_slice(&value.to_le_bytes());
}

pub fn put_u64(out: &mut Vec<u8>, value: u64) {
    out.extend_from_slice(&value.to_le_bytes());
}

pub fn put_i64(out: &mut Vec<u8>, value: i64) {
    out.extend_from_slice(&value.to_le_bytes());
}

pub fn put_bytes_u16(out: &mut Vec<u8>, bytes: &[u8]) -> Result<(), String> {
    let length = u16::try_from(bytes.len())
        .map_err(|_| format!("payload field length {} exceeds u16::MAX", bytes.len()))?;
    put_u16(out, length);
    out.extend_from_slice(bytes);
    Ok(())
}

pub fn put_bytes_u32(out: &mut Vec<u8>, bytes: &[u8]) {
    put_u32(out, bytes.len() as u32);
    out.extend_from_slice(bytes);
}

pub fn put_text_u16(out: &mut Vec<u8>, text: &str) -> Result<(), String> {
    put_bytes_u16(out, text.as_bytes())
}

pub fn put_text_u32(out: &mut Vec<u8>, text: &str) {
    put_bytes_u32(out, text.as_bytes());
}

#[cfg(test)]
mod tests;
