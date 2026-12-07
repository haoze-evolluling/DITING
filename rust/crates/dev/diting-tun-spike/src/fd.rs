#[cfg(unix)]
pub use unix::TunFd;
#[cfg(unix)]
pub use unix::{dup_fd, FdSink, FdSource, OwnedFd};
#[cfg(not(unix))]
pub use unsupported::Unsupported;

pub const UNSUPPORTED: &str =
    "TUN file descriptors are only available on Android (unix); this host uses LoopbackSource";

#[cfg(unix)]
mod unix {
    use std::io;
    use std::os::unix::io::RawFd;

    use libc::{c_int, c_void, size_t};

    use super::super::io::{Fault, PacketSink, PacketSource};

    #[derive(Debug)]
    pub struct OwnedFd {
        raw: RawFd,
    }

    impl OwnedFd {
        pub fn as_raw_fd(&self) -> RawFd {
            self.raw
        }
    }

    impl Drop for OwnedFd {
        fn drop(&mut self) {
            unsafe {
                libc::close(self.raw);
            }
        }
    }

    pub fn dup_fd(raw: RawFd) -> Result<OwnedFd, String> {
        if raw < 0 {
            return Err(format!("invalid TUN file descriptor {raw}"));
        }
        let duped = unsafe { libc::dup(raw) };
        if duped < 0 {
            return Err(format!(
                "dup(TUN fd {raw}) failed: {}",
                io::Error::last_os_error()
            ));
        }
        let owned = OwnedFd { raw: duped };
        set_nonblocking(owned.raw)?;
        Ok(owned)
    }

    fn set_nonblocking(fd: RawFd) -> Result<(), String> {
        let flags = unsafe { libc::fcntl(fd, libc::F_GETFL) };
        if flags < 0 {
            return Err(format!(
                "fcntl(F_GETFL) failed: {}",
                io::Error::last_os_error()
            ));
        }
        if unsafe { libc::fcntl(fd, libc::F_SETFL, flags | libc::O_NONBLOCK) } < 0 {
            return Err(format!(
                "fcntl(F_SETFL, O_NONBLOCK) failed: {}",
                io::Error::last_os_error()
            ));
        }
        Ok(())
    }

    pub fn classify(errno: c_int) -> Fault {
        match errno {
            libc::EAGAIN | libc::EINTR => Fault::Again,
            libc::ENETDOWN | libc::EBUSY | libc::ENOBUFS | libc::EIO | libc::EMSGSIZE => {
                Fault::Backoff
            }
            _ => Fault::Fatal,
        }
    }

    pub struct FdSource {
        fd: OwnedFd,
    }

    impl FdSource {
        pub fn from_raw(raw: RawFd) -> Result<FdSource, String> {
            Ok(FdSource { fd: dup_fd(raw)? })
        }

        pub fn raw_fd(&self) -> RawFd {
            self.fd.as_raw_fd()
        }
    }

    impl PacketSource for FdSource {
        fn recv(&self, buf: &mut [u8]) -> Result<usize, Fault> {
            let read = unsafe {
                libc::read(
                    self.fd.as_raw_fd(),
                    buf.as_mut_ptr() as *mut c_void,
                    buf.len() as size_t,
                )
            };
            if read > 0 {
                return Ok(read as usize);
            }
            if read == 0 {
                return Err(Fault::Backoff);
            }
            Err(classify(
                io::Error::last_os_error().raw_os_error().unwrap_or(0),
            ))
        }

        fn wake(&self) {}
    }

    pub struct FdSink {
        fd: OwnedFd,
    }

    impl FdSink {
        pub fn from_raw(raw: RawFd) -> Result<FdSink, String> {
            Ok(FdSink { fd: dup_fd(raw)? })
        }
    }

    impl PacketSink for FdSink {
        fn send(&self, packet: &[u8]) -> Result<usize, Fault> {
            let written = unsafe {
                libc::write(
                    self.fd.as_raw_fd(),
                    packet.as_ptr() as *const c_void,
                    packet.len() as size_t,
                )
            };
            if written >= 0 {
                return Ok(written as usize);
            }
            Err(classify(
                io::Error::last_os_error().raw_os_error().unwrap_or(0),
            ))
        }
    }

    pub struct TunFd {
        pub reader: FdSource,
        pub writer: FdSink,
    }

    impl TunFd {
        pub fn from_raw(raw: RawFd) -> Result<TunFd, String> {
            Ok(TunFd {
                reader: FdSource::from_raw(raw)?,
                writer: FdSink::from_raw(raw)?,
            })
        }
    }
}

#[cfg(not(unix))]
mod unsupported {
    #[derive(Debug)]
    pub struct Unsupported;

    impl Unsupported {
        pub fn from_raw(_raw: i32) -> Result<Unsupported, String> {
            Err(super::UNSUPPORTED.to_string())
        }
    }
}
