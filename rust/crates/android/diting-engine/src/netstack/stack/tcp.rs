use smoltcp::socket::tcp;
use smoltcp::time::{Duration, Instant};

use crate::netstack::flow::{FlowOutput, TcpFlow, TcpKey};

use super::Netstack;

const EXPIRE_INTERVAL: Duration = Duration::from_secs(1);
const RECV_CHUNK: usize = 4096;

#[cfg(test)]
#[path = "tcp_output_tests.rs"]
mod output_tests;

#[cfg(test)]
#[path = "tcp_credit_tests.rs"]
mod credit_tests;

impl Netstack {
    pub fn take_opened(&mut self) -> Option<TcpKey> {
        self.opened.pop_front()
    }

    pub fn tcp_flow(&self, key: &TcpKey) -> Option<&TcpFlow> {
        self.tcp.get(key)
    }

    pub fn tcp_flow_count(&self) -> usize {
        self.tcp.len()
    }

    pub fn take_tcp_output(&mut self) -> Vec<FlowOutput> {
        let mut output = Vec::new();
        self.collect_tcp_output_into(&mut output);
        output
    }

    pub(crate) fn collect_tcp_output_into(&mut self, output: &mut Vec<FlowOutput>) {
        output.clear();
        for flow in self.tcp.values_mut() {
            let data = flow.take_data();
            let eof = flow.recv_closed && !flow.eof_reported;
            if eof {
                flow.eof_reported = true;
            }
            if data.is_empty() && !eof && !flow.closed {
                continue;
            }
            output.push(FlowOutput {
                key: flow.key,
                data,
                eof,
                closed: flow.closed,
            });
        }
    }

    pub fn tcp_write_now(&mut self, key: &TcpKey, data: &[u8], now: Instant) -> usize {
        let Some(flow) = self.tcp.get_mut(key) else {
            return 0;
        };
        if flow.closed {
            return 0;
        }
        let socket = self.sockets.get_mut::<tcp::Socket>(flow.handle);
        let written = socket.send_slice(data).unwrap_or(0);
        flow.tx_bytes += written as u64;
        flow.last_active = now;
        written
    }

    pub fn tcp_close_write_now(&mut self, key: &TcpKey) {
        if let Some(flow) = self.tcp.get_mut(key) {
            if !flow.closed {
                self.sockets.get_mut::<tcp::Socket>(flow.handle).close();
            }
        }
    }

    pub fn tcp_abort_now(&mut self, key: &TcpKey) {
        if let Some(flow) = self.tcp.get_mut(key) {
            if !flow.closed {
                self.sockets.get_mut::<tcp::Socket>(flow.handle).abort();
            }
        }
    }

    pub fn tcp_remove(&mut self, key: &TcpKey) {
        if let Some(flow) = self.tcp.remove(key) {
            if !flow.closed {
                self.sockets.remove(flow.handle);
            }
        }
    }

    pub fn abort_all_tcp(&mut self) {
        let sockets = &mut self.sockets;
        for flow in self.tcp.values_mut() {
            if !flow.closed {
                sockets.get_mut::<tcp::Socket>(flow.handle).abort();
            }
        }
    }

    pub(crate) fn set_upload_gate(
        &mut self,
        key: &TcpKey,
        gate: std::sync::Arc<tokio::sync::Semaphore>,
    ) {
        if let Some(flow) = self.tcp.get_mut(key) {
            flow.upload = Some(gate);
        }
    }

    pub fn tcp_requeue(&mut self, key: &TcpKey, data: Vec<u8>, eof: bool) {
        let Some(flow) = self.tcp.get_mut(key) else {
            return;
        };
        flow.push_chunk_front(data);
        if eof {
            flow.eof_reported = false;
        }
    }

    pub fn expire_idle(&mut self, now: Instant) {
        if self.next_expire.is_some_and(|next| now < next) {
            return;
        }
        self.next_expire = Some(now + EXPIRE_INTERVAL);

        let idle = self.limits.tcp_idle;
        let mut expired = std::mem::take(&mut self.expire_scratch);
        expired.clear();
        for (key, flow) in &self.tcp {
            if !flow.closed && now - flow.last_active >= idle {
                expired.push(*key);
            }
        }
        for key in &expired {
            self.stats.tcp_expired += 1;
            self.tcp_remove(key);
        }
        self.expire_scratch = expired;
    }

    pub(super) fn open_tcp(&mut self, key: TcpKey, now: Instant) {
        if self.tcp.len() >= self.limits.max_tcp_flows {
            self.stats.tcp_rejected += 1;
            return;
        }

        let mut socket = tcp::Socket::new(
            tcp::SocketBuffer::new(vec![0u8; self.limits.tcp_rx_bytes]),
            tcp::SocketBuffer::new(vec![0u8; self.limits.tcp_tx_bytes]),
        );
        socket.set_keep_alive(self.limits.keepalive);
        socket.set_timeout(Some(self.limits.tcp_idle));
        if socket.listen(key.local).is_err() {
            self.stats.tcp_rejected += 1;
            return;
        }

        let handle = self.sockets.add(socket);
        self.tcp.insert(key, TcpFlow::new(key, handle, now));
        self.opened.push_back(key);
        self.stats.tcp_accepted += 1;
    }

    pub(super) fn collect_tcp(&mut self) {
        let sockets = &mut self.sockets;
        let tcp = &mut self.tcp;
        let limits = self.limits;
        let stats = &mut self.stats;
        let mut scratch = [0u8; RECV_CHUNK];

        for flow in tcp.values_mut() {
            if flow.closed {
                continue;
            }
            let socket = sockets.get_mut::<tcp::Socket>(flow.handle);
            flow.state = socket.state();
            flow.may_recv = socket.may_recv();
            flow.may_send = socket.may_send();
            flow.recv_closed = matches!(
                flow.state,
                tcp::State::CloseWait
                    | tcp::State::Closing
                    | tcp::State::LastAck
                    | tcp::State::TimeWait
                    | tcp::State::Closed
            );

            let mut budget = flow
                .upload
                .as_ref()
                .map_or(usize::MAX, |gate| gate.available_permits());
            let room = limits.flow_buffer_bytes.saturating_sub(flow.buffered());
            let mut drained = 0usize;
            while socket.can_recv() && budget > 0 && drained < room {
                let want = RECV_CHUNK.min(budget).min(room - drained);
                match socket.recv_slice(&mut scratch[..want]) {
                    Ok(0) => break,
                    Ok(read) => {
                        flow.push_chunk(scratch[..read].to_vec());
                        flow.rx_bytes += read as u64;
                        drained += read;
                        budget -= read;
                    }
                    Err(_) => break,
                }
            }
            if drained > 0 {
                if let Some(gate) = &flow.upload {
                    if let Ok(permit) = gate.try_acquire_many(drained as u32) {
                        permit.forget();
                    }
                }
            }

            if flow.upload.is_none() && flow.buffered() > limits.flow_buffer_bytes {
                socket.abort();
                flow.clear_recv();
                flow.closed = true;
                stats.tcp_aborted_overflow += 1;
                sockets.remove(flow.handle);
                continue;
            }

            if socket.state() == tcp::State::Closed {
                flow.closed = true;
                stats.tcp_closed += 1;
                sockets.remove(flow.handle);
            }
        }
    }
}
