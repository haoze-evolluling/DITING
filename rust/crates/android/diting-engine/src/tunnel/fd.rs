use crate::tunnel::link::{LinkFault, PacketLink};

#[cfg(unix)]
mod unix {
    use std::io;
    use std::os::fd::RawFd;
    use std::sync::atomic::{AtomicBool, Ordering};
    use std::sync::Mutex;
    use std::time::Duration;

    use super::{LinkFault, PacketLink};

    const POLL_INTERVAL_MS: i32 = 250;

    pub struct TunFd {
        reader: RawFd,
        writer: RawFd,
        closed: AtomicBool,
        reader_lock: Mutex<()>,
        writer_lock: Mutex<()>,
        mtu: usize,
    }

    impl TunFd {
        /// Duplicates a TUN descriptor for packet I/O.
        ///
        /// The duplicated descriptors share open-file-description status flags with `fd`.
        /// This method sets `O_NONBLOCK`, which therefore also affects the caller's descriptor.
        ///
        /// # Errors
        ///
        /// Returns an error if the descriptor cannot be duplicated or configured.
        pub fn open(fd: i32, mtu: usize) -> io::Result<Self> {
            let reader = duplicate(fd)?;
            let writer = match duplicate(fd) {
                Ok(writer) => writer,
                Err(error) => {
                    close_fd(reader);
                    return Err(error);
                }
            };
            Ok(Self {
                reader,
                writer,
                closed: AtomicBool::new(false),
                reader_lock: Mutex::new(()),
                writer_lock: Mutex::new(()),
                mtu,
            })
        }

        pub fn reader_fd(&self) -> RawFd {
            self.reader
        }

        pub fn writer_fd(&self) -> RawFd {
            self.writer
        }

        fn is_closed(&self) -> bool {
            self.closed.load(Ordering::Acquire)
        }

        #[cfg(test)]
        pub(super) fn lock_reader_for_test(&self) -> std::sync::MutexGuard<'_, ()> {
            self.reader_lock.lock().expect("TUN reader lock poisoned")
        }

        #[cfg(test)]
        pub(super) fn lock_writer_for_test(&self) -> std::sync::MutexGuard<'_, ()> {
            self.writer_lock.lock().expect("TUN writer lock poisoned")
        }

        #[cfg(test)]
        pub(super) fn is_closed_for_test(&self) -> bool {
            self.is_closed()
        }
    }

    impl Drop for TunFd {
        fn drop(&mut self) {
            self.close();
        }
    }

    impl PacketLink for TunFd {
        fn recv(&self, buffer: &mut [u8]) -> Result<usize, LinkFault> {
            let _reader_guard = self.reader_lock.lock().expect("TUN reader lock poisoned");
            if self.is_closed() {
                return Err(LinkFault::Fatal);
            }
            match poll_readable(self.reader, POLL_INTERVAL_MS) {
                Ok(true) => {}
                Ok(false) => return Err(LinkFault::Again),
                Err(error) => return Err(classify(error.raw_os_error())),
            }
            // SAFETY: `reader` is a duplicated descriptor owned by `self`; `buffer` is a
            // valid writable slice for `buffer.len()` bytes and remains borrowed through
            // the synchronous syscall. The kernel does not retain its pointer.
            let read = unsafe {
                libc::read(
                    self.reader,
                    buffer.as_mut_ptr().cast::<libc::c_void>(),
                    buffer.len(),
                )
            };
            if read < 0 {
                return Err(classify(io::Error::last_os_error().raw_os_error()));
            }
            if read == 0 {
                return Err(LinkFault::Again);
            }
            Ok(read as usize)
        }

        fn send(&self, packet: &[u8]) -> Result<(), LinkFault> {
            let _writer_guard = self.writer_lock.lock().expect("TUN writer lock poisoned");
            if self.is_closed() {
                return Err(LinkFault::Fatal);
            }
            // SAFETY: `writer` is a duplicated descriptor owned by `self`; `packet`
            // points to a readable slice valid for `packet.len()` bytes through this
            // synchronous syscall, and the kernel does not retain the pointer.
            let written = unsafe {
                libc::write(
                    self.writer,
                    packet.as_ptr().cast::<libc::c_void>(),
                    packet.len(),
                )
            };
            if written < 0 {
                return Err(classify(io::Error::last_os_error().raw_os_error()));
            }
            if written as usize != packet.len() {
                return Err(LinkFault::Fatal);
            }
            Ok(())
        }

        fn mtu(&self) -> usize {
            self.mtu
        }

        fn close(&self) {
            if self.closed.swap(true, Ordering::AcqRel) {
                return;
            }
            // Publish closure before waiting, so new I/O cannot starve shutdown.
            // Each guard keeps its descriptor alive through the entire syscall sequence.
            let _reader_guard = self.reader_lock.lock().expect("TUN reader lock poisoned");
            let _writer_guard = self.writer_lock.lock().expect("TUN writer lock poisoned");
            close_fd(self.reader);
            close_fd(self.writer);
        }
    }

    fn duplicate(fd: i32) -> io::Result<RawFd> {
        // SAFETY: `dup` accepts any integer descriptor; an invalid descriptor is reported
        // as an error and does not cause memory access through a caller-provided pointer.
        let duplicate = unsafe { libc::dup(fd) };
        if duplicate < 0 {
            return Err(io::Error::last_os_error());
        }
        // SAFETY: `duplicate` is the valid descriptor returned by `dup` above and
        // `F_GETFL` takes no variadic argument or pointer; failure is reported by errno.
        let flags = unsafe { libc::fcntl(duplicate, libc::F_GETFL) };
        if flags < 0 {
            let error = io::Error::last_os_error();
            close_fd(duplicate);
            return Err(error);
        }
        // SAFETY: `duplicate` remains owned here, and `F_SETFL` receives the integer
        // flags value required by the command; it does not dereference a pointer.
        if unsafe { libc::fcntl(duplicate, libc::F_SETFL, flags | libc::O_NONBLOCK) } < 0 {
            let error = io::Error::last_os_error();
            close_fd(duplicate);
            return Err(error);
        }
        Ok(duplicate)
    }

    fn close_fd(fd: RawFd) {
        // SAFETY: Callers pass only descriptors returned by `dup` and transfer their
        // ownership here; closing an invalid/already-closed fd is reported by errno and
        // this syscall does not dereference memory.
        unsafe {
            libc::close(fd);
        }
    }

    fn poll_readable(fd: RawFd, timeout_ms: i32) -> io::Result<bool> {
        let mut descriptor = libc::pollfd {
            fd,
            events: libc::POLLIN,
            revents: 0,
        };
        // SAFETY: `descriptor` is a properly initialized, live `pollfd` for the duration
        // of the call, and the count of one matches that single-element pointer.
        let ready = unsafe { libc::poll(&mut descriptor, 1, timeout_ms) };
        if ready < 0 {
            return Err(io::Error::last_os_error());
        }
        if ready == 0 {
            return Ok(false);
        }
        Ok(true)
    }

    fn classify(errno: Option<i32>) -> LinkFault {
        match errno {
            Some(code)
                if code == libc::EAGAIN || code == libc::EWOULDBLOCK || code == libc::EINTR =>
            {
                LinkFault::Again
            }
            Some(code)
                if code == libc::ENETDOWN
                    || code == libc::EBUSY
                    || code == libc::ENOBUFS
                    || code == libc::EIO
                    || code == libc::EMSGSIZE =>
            {
                LinkFault::Backoff
            }
            _ => LinkFault::Fatal,
        }
    }

    pub fn classify_errno(errno: i32) -> LinkFault {
        classify(Some(errno))
    }

    pub fn poll_interval() -> Duration {
        Duration::from_millis(POLL_INTERVAL_MS as u64)
    }
}

#[cfg(unix)]
pub use unix::{classify_errno, poll_interval, TunFd};

#[cfg(not(unix))]
mod other {
    use std::io;

    use super::{LinkFault, PacketLink};

    pub struct TunFd;

    impl TunFd {
        pub fn open(_fd: i32, _mtu: usize) -> io::Result<Self> {
            Err(io::Error::new(
                io::ErrorKind::Unsupported,
                "a TUN descriptor needs a unix host",
            ))
        }
    }

    impl PacketLink for TunFd {
        fn recv(&self, _buffer: &mut [u8]) -> Result<usize, LinkFault> {
            Err(LinkFault::Fatal)
        }

        fn send(&self, _packet: &[u8]) -> Result<(), LinkFault> {
            Err(LinkFault::Fatal)
        }

        fn mtu(&self) -> usize {
            1400
        }

        fn close(&self) {}
    }
}

#[cfg(not(unix))]
pub use other::TunFd;

#[cfg(all(test, unix))]
mod tests {
    use super::*;
    use std::os::fd::AsRawFd;
    use std::sync::{mpsc, Arc};
    use std::time::Duration;

    fn socket_pair() -> (
        std::os::unix::net::UnixStream,
        std::os::unix::net::UnixStream,
    ) {
        std::os::unix::net::UnixStream::pair().expect("socketpair")
    }

    #[test]
    fn both_directions_are_duplicated_and_non_blocking() {
        let (left, right) = socket_pair();
        // SAFETY: `left` owns a live descriptor, and `F_GETFL` takes no pointer argument.
        let original_flags = unsafe { libc::fcntl(left.as_raw_fd(), libc::F_GETFL) };
        assert!(
            original_flags >= 0,
            "F_GETFL should succeed for a live socket"
        );
        assert_eq!(
            original_flags & libc::O_NONBLOCK,
            0,
            "socket starts blocking"
        );
        let tun = TunFd::open(left.as_raw_fd(), 1400).expect("dup");
        // SAFETY: `left` still owns its live descriptor and `F_GETFL` takes no pointer.
        let caller_flags = unsafe { libc::fcntl(left.as_raw_fd(), libc::F_GETFL) };
        assert_eq!(
            caller_flags,
            original_flags | libc::O_NONBLOCK,
            "dup shares O_NONBLOCK and preserves other status flags"
        );
        assert_ne!(tun.reader_fd(), left.as_raw_fd());
        assert_ne!(tun.writer_fd(), left.as_raw_fd());
        assert_ne!(tun.reader_fd(), tun.writer_fd());
        let mut buffer = [0u8; 64];
        assert_eq!(tun.recv(&mut buffer), Err(LinkFault::Again));
        use std::io::Write;
        (&right).write_all(&[7, 7]).expect("write");
        assert_eq!(tun.recv(&mut buffer), Ok(2));
        assert_eq!(&buffer[..2], &[7, 7]);
        assert!(tun.send(&[1, 2, 3]).is_ok());
        let mut peer = [0u8; 8];
        use std::io::Read;
        let mut reader = &right;
        reader.read_exact(&mut peer[..3]).expect("read back");
        assert_eq!(&peer[..3], &[1, 2, 3]);
    }

    #[test]
    fn closing_the_dup_wakes_the_reader() {
        let (left, _right) = socket_pair();
        let tun = TunFd::open(left.as_raw_fd(), 1400).expect("dup");
        tun.close();
        assert_eq!(tun.recv(&mut [0u8; 16]), Err(LinkFault::Fatal));
        assert_eq!(tun.send(&[1]), Err(LinkFault::Fatal));
        tun.close();
    }

    #[test]
    fn close_waits_until_both_io_guards_release_their_descriptors() {
        let (left, _right) = socket_pair();
        let tun = Arc::new(TunFd::open(left.as_raw_fd(), 1400).expect("dup"));
        let reader_guard = tun.lock_reader_for_test();
        let writer_guard = tun.lock_writer_for_test();
        let (started_tx, started_rx) = mpsc::channel();
        let (closed_tx, closed_rx) = mpsc::channel();
        let close_tun = Arc::clone(&tun);
        let closer = std::thread::spawn(move || {
            started_tx.send(()).expect("signal close attempt");
            close_tun.close();
            closed_tx.send(()).expect("signal close completion");
        });

        started_rx.recv().expect("close attempt started");
        let deadline = std::time::Instant::now() + Duration::from_secs(1);
        while !tun.is_closed_for_test() {
            assert!(
                std::time::Instant::now() < deadline,
                "close should publish closed state"
            );
            std::thread::yield_now();
        }
        // SAFETY: Both descriptors remain owned by `tun`; F_GETFD takes no pointer argument.
        assert!(unsafe { libc::fcntl(tun.reader_fd(), libc::F_GETFD) } >= 0);
        // SAFETY: Both descriptors remain owned by `tun`; F_GETFD takes no pointer argument.
        assert!(unsafe { libc::fcntl(tun.writer_fd(), libc::F_GETFD) } >= 0);
        drop(reader_guard);
        // SAFETY: The writer guard still prevents close from releasing either descriptor.
        assert!(unsafe { libc::fcntl(tun.writer_fd(), libc::F_GETFD) } >= 0);
        drop(writer_guard);
        closed_rx
            .recv_timeout(Duration::from_secs(1))
            .expect("close completes after I/O releases descriptor locks");
        closer.join().expect("close thread joins");
        assert_eq!(tun.recv(&mut [0u8; 16]), Err(LinkFault::Fatal));
        assert_eq!(tun.send(&[1]), Err(LinkFault::Fatal));
    }

    #[test]
    fn errno_classification_matches_the_documented_policy() {
        assert_eq!(classify_errno(libc::EAGAIN), LinkFault::Again);
        assert_eq!(classify_errno(libc::EWOULDBLOCK), LinkFault::Again);
        assert_eq!(classify_errno(libc::EINTR), LinkFault::Again);
        assert_eq!(classify_errno(libc::ENETDOWN), LinkFault::Backoff);
        assert_eq!(classify_errno(libc::EBUSY), LinkFault::Backoff);
        assert_eq!(classify_errno(libc::ENOBUFS), LinkFault::Backoff);
        assert_eq!(classify_errno(libc::EIO), LinkFault::Backoff);
        assert_eq!(classify_errno(libc::EMSGSIZE), LinkFault::Backoff);
        assert_eq!(classify_errno(libc::EBADF), LinkFault::Fatal);
        assert_eq!(classify_errno(libc::ENODEV), LinkFault::Fatal);
        assert_eq!(classify_errno(libc::EINVAL), LinkFault::Fatal);
        assert_eq!(classify_errno(libc::ENOMEM), LinkFault::Fatal);
    }

    #[test]
    fn a_missing_descriptor_is_reported() {
        let error = match TunFd::open(-1, 1400) {
            Ok(_) => panic!("invalid descriptor should fail to open"),
            Err(error) => error,
        };
        assert!(error.raw_os_error().is_some());
        assert_eq!(poll_interval(), std::time::Duration::from_millis(250));
    }

    #[test]
    fn the_original_descriptor_stays_usable_after_the_dups_close() {
        let (left, right) = socket_pair();
        let _dup = left.as_raw_fd();
        let tun = TunFd::open(_dup, 1400).expect("dup");
        tun.close();
        assert!(right.as_raw_fd() >= 0);
        // SAFETY: `left` still owns a live descriptor, and `F_GETFL` takes no pointer argument.
        let flags = unsafe { libc::fcntl(left.as_raw_fd(), libc::F_GETFL) };
        assert!(flags >= 0, "original descriptor should remain valid");
        drop(right);
        drop(left);
    }
}
