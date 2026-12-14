//! Runs an embedded host against a local DNS upstream, without device privileges.
use std::error::Error;
use std::io;
use std::net::{Ipv4Addr, UdpSocket};
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::Arc;
use std::time::Duration;

use diting_dns_wire::build::{MessageBuilder, ParsedMessage, RData, ResourceRecord};
use diting_runtime::attribution::{AppUidResolver, UidResolver};
use diting_runtime::protect::Protector;
use diting_runtime::{Engine, LinkFault, MemoryLink, PacketLink};
use smoltcp::phy::ChecksumCapabilities;
use smoltcp::wire::{IpProtocol, Ipv4Packet, Ipv4Repr, UdpPacket, UdpRepr};

const WAIT: Duration = Duration::from_secs(5);
const ANSWER: Ipv4Addr = Ipv4Addr::new(192, 0, 2, 42);

// A real host substitutes its VPN exclusion or network binding operation here.
// Loopback sockets in this example require no OS routing changes.
#[derive(Default)]
struct HostCallbacks {
    protected: AtomicUsize,
    attributed: AtomicUsize,
    named: AtomicUsize,
}

impl Protector for HostCallbacks {
    fn protect(&self, _socket: i64) -> bool {
        self.protected.fetch_add(1, Ordering::Relaxed);
        true
    }
}

impl UidResolver for HostCallbacks {
    fn resolve(
        &self,
        _protocol: i32,
        _app: &[u8],
        _port: u16,
        _server: &[u8],
        _remote: u16,
    ) -> i32 {
        self.attributed.fetch_add(1, Ordering::Relaxed);
        1000
    }
}

impl AppUidResolver for HostCallbacks {
    fn package_for(&self, _uid: i32) -> String {
        self.named.fetch_add(1, Ordering::Relaxed);
        "example.host".to_string()
    }
}

// A TUN host would read and write its device with the same PacketLink contract.
struct HostLink(MemoryLink);

impl PacketLink for HostLink {
    fn recv(&self, buffer: &mut [u8]) -> Result<usize, LinkFault> {
        self.0.recv(buffer)
    }

    fn send(&self, packet: &[u8]) -> Result<(), LinkFault> {
        self.0.send(packet)
    }

    fn mtu(&self) -> usize {
        self.0.mtu()
    }

    fn close(&self) {
        self.0.close();
    }
}

fn main() -> Result<(), Box<dyn Error>> {
    run()
}

pub fn run() -> Result<(), Box<dyn Error>> {
    let upstream = UdpSocket::bind("127.0.0.1:0")?;
    upstream.set_read_timeout(Some(WAIT))?;
    let address = upstream.local_addr()?;
    let worker = std::thread::spawn(move || -> io::Result<()> {
        let mut buffer = [0u8; 4096];
        for _ in 0..2 {
            let (read, peer) = upstream.recv_from(&mut buffer)?;
            let query = ParsedMessage::parse(&buffer[..read]).ok_or_else(invalid_message)?;
            let name = &query.questions.first().ok_or_else(invalid_message)?.name;
            let answer = MessageBuilder::reply_to(&buffer[..read])
                .ok_or_else(invalid_message)?
                .set_recursion_available(true)
                .push_answer(ResourceRecord::new(name, 1, 1, 60, RData::A(ANSWER)))
                .finish()
                .ok_or_else(invalid_message)?;
            upstream.send_to(&answer, peer)?;
        }
        Ok(())
    });

    let engine = Arc::new(Engine::new());
    let result = exercise(&engine, &address.to_string());
    // Sessions retain an Arc, so stop before releasing the last host reference.
    engine.stop();
    let served = worker
        .join()
        .map_err(|_| io::Error::other("upstream panicked"))?;
    result?;
    served?;
    println!("standalone DNS and custom PacketLink returned {ANSWER}; host callbacks verified");
    Ok(())
}

fn exercise(engine: &Arc<Engine>, upstream: &str) -> Result<(), Box<dyn Error>> {
    let host = Arc::new(HostCallbacks::default());
    engine.protector().install(host.clone());
    engine.attribution().install_uid_resolver(host.clone());
    engine.attribution().install_app_resolver(host.clone());
    // For TLS, install custom trust before apply_dns_config with
    // set_upstream_trust. The default contains only the bundled ISRG roots.
    engine.apply_dns_config(
        &serde_json::json!({
            "mode": "single",
            "providers": [{"id": "local", "protocol": "PLAIN", "server": upstream}],
            "cache": {"enabled": false},
            "bootstrap": {"enabled": false, "ips": []}
        })
        .to_string(),
    )?;

    engine.start_standalone(0)?;
    let port = engine.standalone_port().ok_or_else(invalid_message)?;
    let client = UdpSocket::bind("127.0.0.1:0")?;
    client.set_read_timeout(Some(WAIT))?;
    client.send_to(
        &query_wire("standalone.test", 1)?,
        (Ipv4Addr::LOCALHOST, port),
    )?;
    let mut buffer = [0u8; 4096];
    let (read, _) = client.recv_from(&mut buffer)?;
    check_answer(&buffer[..read], 1)?;

    let link = Arc::new(HostLink(MemoryLink::new(1400)));
    engine.start_full_with_link(link.clone())?;
    link.0.feed(udp_packet(&query_wire("packet.test", 2)?));
    let packet = link
        .0
        .wait_outbound(WAIT)
        .ok_or_else(|| io::Error::new(io::ErrorKind::TimedOut, "no PacketLink response"))?;
    let ip = Ipv4Packet::new_checked(packet.as_slice()).map_err(|_| invalid_message())?;
    let udp = UdpPacket::new_checked(ip.payload()).map_err(|_| invalid_message())?;
    check_answer(udp.payload(), 2)?;
    if host.protected.load(Ordering::Relaxed) < 2
        || host.attributed.load(Ordering::Relaxed) == 0
        || host.named.load(Ordering::Relaxed) == 0
    {
        return Err(io::Error::other("host callbacks were not invoked").into());
    }
    Ok(())
}

fn query_wire(name: &str, id: u16) -> io::Result<Vec<u8>> {
    MessageBuilder::query(name, 1, 1)
        .set_id(id)
        .finish()
        .ok_or_else(invalid_message)
}

fn check_answer(wire: &[u8], id: u16) -> io::Result<()> {
    let answer = ParsedMessage::parse(wire).ok_or_else(invalid_message)?;
    if answer.id != id || !answer.answer_addrs().contains(&ANSWER.into()) {
        return Err(invalid_message());
    }
    Ok(())
}

fn invalid_message() -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, "unexpected DNS message")
}

fn udp_packet(query: &[u8]) -> Vec<u8> {
    let src = Ipv4Addr::new(10, 0, 0, 2);
    let dst = Ipv4Addr::new(198, 51, 100, 53);
    let ip = Ipv4Repr {
        src_addr: src,
        dst_addr: dst,
        next_header: IpProtocol::Udp,
        payload_len: 8 + query.len(),
        hop_limit: 64,
    };
    let mut bytes = vec![0; ip.buffer_len() + ip.payload_len];
    let checksums = ChecksumCapabilities::default();
    let mut packet = Ipv4Packet::new_unchecked(&mut bytes[..]);
    ip.emit(&mut packet, &checksums);
    UdpRepr {
        src_port: 40000,
        dst_port: 53,
    }
    .emit(
        &mut UdpPacket::new_unchecked(packet.payload_mut()),
        &src.into(),
        &dst.into(),
        query.len(),
        |out| out.copy_from_slice(query),
        &checksums,
    );
    bytes
}

#[cfg(test)]
mod tests {
    #[test]
    fn a_host_uses_standalone_dns_and_a_custom_packet_link_without_jni() {
        super::run().expect("the independent host completes both DNS paths");
    }
}
