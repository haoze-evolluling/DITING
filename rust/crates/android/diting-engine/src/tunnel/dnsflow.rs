use std::sync::Arc;
use std::time::Duration;

use tokio::sync::mpsc;

use crate::connection_limit::BucketKind;
use crate::engine::Engine;
use crate::netstack::{TcpKey, UdpDatagram};
use crate::tunnel::gate::FlowContext;
use crate::tunnel::queue::{Event, Events};

pub const DNS_IDLE_TIMEOUT: Duration = Duration::from_secs(15);

const MAX_FRAME: usize = 4096;

#[derive(Debug)]
pub enum Inbound {
    Data(Vec<u8>),
    Eof,
}

pub async fn serve_udp(
    engine: Arc<Engine>,
    events: Arc<Events>,
    datagram: UdpDatagram,
    context: FlowContext,
) {
    let Some(response) = crate::dns::serve_for_app(&engine, &datagram.payload, &context.app).await
    else {
        return;
    };
    engine
        .traffic()
        .record(context.uid, 0, response.len() as i64);
    events.push_command(Event::Datagram {
        local: datagram.local,
        peer: datagram.peer,
        payload: response,
    });
}

pub async fn serve_tcp(
    engine: Arc<Engine>,
    events: Arc<Events>,
    key: TcpKey,
    mut inbound: mpsc::Receiver<Inbound>,
    context: FlowContext,
) {
    let mut buffer: Vec<u8> = Vec::new();
    loop {
        let next = match tokio::time::timeout(DNS_IDLE_TIMEOUT, inbound.recv()).await {
            Err(_) => break,
            Ok(None) => break,
            Ok(Some(Inbound::Eof)) => break,
            Ok(Some(Inbound::Data(data))) => data,
        };
        buffer.extend_from_slice(&next);

        let mut frames = Frames::new(&mut buffer);
        while let Some(query) = frames.next() {
            if !engine.allow_connection_rate(
                BucketKind::Query,
                context.uid,
                crate::resolver::now_ns(),
            ) {
                events.push_command(Event::CloseWrite(key));
                return;
            }
            let Some(response) = crate::dns::serve_for_app(&engine, &query, &context.app).await
            else {
                continue;
            };
            let mut framed = Vec::with_capacity(2 + response.len());
            framed.extend_from_slice(&(response.len() as u16).to_be_bytes());
            framed.extend_from_slice(&response);
            engine.traffic().record(context.uid, 0, framed.len() as i64);
            events.push_command(Event::Write(key, framed, None));
        }
    }
    events.push_command(Event::CloseWrite(key));
}

pub fn take_frame(buffer: &mut Vec<u8>) -> Option<Vec<u8>> {
    Frames::new(buffer).next()
}

// Keep each query owned across await, but move the unconsumed tail only once per batch.
struct Frames<'a> {
    buffer: &'a mut Vec<u8>,
    consumed: usize,
}

impl<'a> Frames<'a> {
    fn new(buffer: &'a mut Vec<u8>) -> Self {
        Self {
            buffer,
            consumed: 0,
        }
    }

    fn next(&mut self) -> Option<Vec<u8>> {
        loop {
            let remaining = &self.buffer[self.consumed..];
            if remaining.len() < 2 {
                return None;
            }
            let length = usize::from(u16::from_be_bytes([remaining[0], remaining[1]]));
            if length == 0 {
                self.consumed += 2;
                continue;
            }
            if length > MAX_FRAME {
                self.consumed = self.buffer.len();
                return None;
            }
            if remaining.len() < 2 + length {
                return None;
            }
            let frame = remaining[2..2 + length].to_vec();
            self.consumed += 2 + length;
            return Some(frame);
        }
    }
}

impl Drop for Frames<'_> {
    fn drop(&mut self) {
        if self.consumed > 0 {
            self.buffer.drain(..self.consumed);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn framed(message: &[u8]) -> Vec<u8> {
        let mut out = Vec::new();
        out.extend_from_slice(&(message.len() as u16).to_be_bytes());
        out.extend_from_slice(message);
        out
    }

    #[test]
    fn a_frame_is_taken_only_when_it_is_complete() {
        let mut buffer = framed(b"abc");
        let partial = buffer.split_off(3);
        assert_eq!(take_frame(&mut buffer), None);
        buffer.extend_from_slice(&partial);
        assert_eq!(take_frame(&mut buffer), Some(b"abc".to_vec()));
        assert!(buffer.is_empty());
    }

    #[test]
    fn two_frames_in_one_chunk_are_both_read() {
        let mut buffer = framed(b"one");
        buffer.extend_from_slice(&framed(b"two"));
        assert_eq!(take_frame(&mut buffer), Some(b"one".to_vec()));
        assert_eq!(take_frame(&mut buffer), Some(b"two".to_vec()));
        assert_eq!(take_frame(&mut buffer), None);
    }

    #[test]
    fn a_zero_length_frame_is_skipped() {
        let mut buffer = vec![0, 0];
        buffer.extend_from_slice(&framed(b"x"));
        assert_eq!(take_frame(&mut buffer), Some(b"x".to_vec()));
    }

    // The former per-frame drain is an independent oracle for the batch cursor.
    fn reference_take_frame(buffer: &mut Vec<u8>) -> Option<Vec<u8>> {
        loop {
            if buffer.len() < 2 {
                return None;
            }
            let length = usize::from(u16::from_be_bytes([buffer[0], buffer[1]]));
            if length == 0 {
                buffer.drain(..2);
                continue;
            }
            if length > MAX_FRAME {
                buffer.clear();
                return None;
            }
            if buffer.len() < 2 + length {
                return None;
            }
            let frame = buffer[2..2 + length].to_vec();
            buffer.drain(..2 + length);
            return Some(frame);
        }
    }

    fn read_batch(buffer: &mut Vec<u8>) -> Vec<Vec<u8>> {
        let mut frames = Frames::new(buffer);
        let mut out = Vec::new();
        while let Some(frame) = frames.next() {
            out.push(frame);
        }
        out
    }

    #[test]
    fn batches_match_the_original_parser_at_every_chunk_boundary() {
        let mut wire = vec![0, 0, 0, 0];
        wire.extend(framed(b"one"));
        wire.extend(framed(b"two"));
        wire.extend([0, 0]);
        wire.extend(framed(&vec![7; MAX_FRAME]));
        wire.extend(framed(b"last"));
        wire.extend([0, 3, b'x']); // Keep the incomplete final frame.
        for split in 0..=wire.len() {
            let mut expected = Vec::new();
            let mut actual = Vec::new();
            for chunk in [&wire[..split], &wire[split..]] {
                expected.extend_from_slice(chunk);
                actual.extend_from_slice(chunk);
                let mut frames = Vec::new();
                while let Some(frame) = reference_take_frame(&mut expected) {
                    frames.push(frame);
                }
                assert_eq!(read_batch(&mut actual), frames, "split {split}");
                assert_eq!(actual, expected, "split {split}");
            }
        }
    }

    #[test]
    fn oversized_frame_after_valid_frames_discards_the_entire_tail() {
        let mut buffer = framed(b"valid");
        buffer.extend([0, 0]);
        buffer.extend((MAX_FRAME as u16 + 1).to_be_bytes());
        buffer.extend(framed(b"discarded"));
        assert_eq!(read_batch(&mut buffer), vec![b"valid".to_vec()]);
        assert!(buffer.is_empty());
    }

    #[test]
    fn early_batch_drop_preserves_the_remaining_frames() {
        let mut buffer = framed(b"one");
        buffer.extend(framed(b"two"));
        {
            let mut frames = Frames::new(&mut buffer);
            assert_eq!(frames.next(), Some(b"one".to_vec()));
        }
        assert_eq!(buffer, framed(b"two"));
    }

    #[test]
    fn an_oversized_length_discards_the_buffer() {
        let mut buffer = (MAX_FRAME as u16 + 1).to_be_bytes().to_vec();
        assert_eq!(take_frame(&mut buffer), None);
        assert!(buffer.is_empty());
    }
}
