use std::net::SocketAddr;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::Arc;

use socket2::{Domain, Protocol, SockAddr, Socket, Type};

#[cfg(unix)]
use std::os::unix::io::AsRawFd;
#[cfg(windows)]
use std::os::windows::io::AsRawSocket;

use crate::RawSocket;

pub trait Protector: Send + Sync {
    fn protect(&self, fd: RawSocket) -> bool;
}

#[derive(Debug, Default)]
pub struct Evidence {
    pub protect_calls: AtomicU64,
    pub denied: AtomicU64,
    pub connects: AtomicU64,
    pub connect_failures: AtomicU64,
    pub protect_before_connect: AtomicBool,
}

pub struct Connector {
    protector: Arc<dyn Protector>,
    target: SocketAddr,
    evidence: Arc<Evidence>,
}

impl Connector {
    pub fn new(
        protector: Arc<dyn Protector>,
        target: SocketAddr,
        evidence: Arc<Evidence>,
    ) -> Connector {
        Connector {
            protector,
            target,
            evidence,
        }
    }

    pub fn connect(&self) -> Result<std::net::TcpStream, String> {
        let domain = if self.target.is_ipv4() {
            Domain::IPV4
        } else {
            Domain::IPV6
        };
        let socket = Socket::new(domain, Type::STREAM, Some(Protocol::TCP))
            .map_err(|err| format!("create the outbound socket: {err}"))?;
        let _ = socket.set_tcp_nodelay(true);

        let raw = raw_socket(&socket);
        self.evidence.protect_calls.fetch_add(1, Ordering::SeqCst);
        if !self.protector.protect(raw) {
            self.evidence.denied.fetch_add(1, Ordering::SeqCst);
            return Err("VpnService.protect refused the outbound socket".to_string());
        }
        self.evidence.protect_before_connect.store(
            self.evidence.connects.load(Ordering::SeqCst) == 0,
            Ordering::SeqCst,
        );

        match socket.connect(&SockAddr::from(self.target)) {
            Ok(()) => {}
            Err(err) => {
                self.evidence
                    .connect_failures
                    .fetch_add(1, Ordering::SeqCst);
                return Err(format!("connect {}: {err}", self.target));
            }
        }
        self.evidence.connects.fetch_add(1, Ordering::SeqCst);
        let stream: std::net::TcpStream = socket.into();
        let _ = stream.set_nodelay(true);
        Ok(stream)
    }
}

fn raw_socket(socket: &Socket) -> RawSocket {
    #[cfg(unix)]
    {
        socket.as_raw_fd() as RawSocket
    }
    #[cfg(windows)]
    {
        socket.as_raw_socket() as RawSocket
    }
}

pub struct NoProtection;

impl Protector for NoProtection {
    fn protect(&self, _fd: RawSocket) -> bool {
        true
    }
}
