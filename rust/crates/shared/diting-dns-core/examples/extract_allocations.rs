//! Host-only allocation microbenchmark. Not a device power/temperature measurement.
//! Run: cargo run --release -p diting-dns-core --example extract_allocations
use std::alloc::{GlobalAlloc, Layout, System};
use std::hint::black_box;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::time::Instant;

use diting_dns_core::message;

struct CountingAllocator;
static ALLOCATIONS: AtomicUsize = AtomicUsize::new(0);
static BYTES: AtomicUsize = AtomicUsize::new(0);

unsafe impl GlobalAlloc for CountingAllocator {
    unsafe fn alloc(&self, layout: Layout) -> *mut u8 {
        ALLOCATIONS.fetch_add(1, Ordering::Relaxed);
        BYTES.fetch_add(layout.size(), Ordering::Relaxed);
        System.alloc(layout)
    }
    unsafe fn dealloc(&self, pointer: *mut u8, layout: Layout) {
        System.dealloc(pointer, layout);
    }
    unsafe fn realloc(&self, pointer: *mut u8, layout: Layout, size: usize) -> *mut u8 {
        ALLOCATIONS.fetch_add(1, Ordering::Relaxed);
        BYTES.fetch_add(size, Ordering::Relaxed);
        System.realloc(pointer, layout, size)
    }
}

#[global_allocator]
static ALLOCATOR: CountingAllocator = CountingAllocator;

fn response() -> Vec<u8> {
    // Eight address records (four A, four AAAA), no compression or question.
    let mut wire = vec![0x12, 0x34, 0x81, 0x80, 0, 0, 0, 8, 0, 0, 0, 0];
    for index in 1..=8u8 {
        let (rrtype, address) = if index <= 4 {
            (1u16, vec![1, 2, 3, index])
        } else {
            let mut address = vec![0u8; 16];
            address[..4].copy_from_slice(&[0x20, 1, 0x0d, 0xb8]);
            address[15] = index;
            (28u16, address)
        };
        wire.push(0);
        wire.extend(rrtype.to_be_bytes());
        wire.extend(1u16.to_be_bytes());
        wire.extend(300u32.to_be_bytes());
        wire.extend((address.len() as u16).to_be_bytes());
        wire.extend(address);
    }
    wire
}

fn main() {
    let wire = response();
    let parsed = message::extract(&wire).expect("valid fixture");
    assert_eq!(parsed.addresses.len(), 8);
    assert_eq!(parsed.ips.len(), 8);
    drop(parsed);
    const RUNS: usize = 100_000;
    ALLOCATIONS.store(0, Ordering::Relaxed);
    BYTES.store(0, Ordering::Relaxed);
    let start = Instant::now();
    for _ in 0..RUNS {
        black_box(message::extract(black_box(&wire)).expect("valid fixture"));
    }
    let elapsed = start.elapsed();
    let allocations = ALLOCATIONS.load(Ordering::Relaxed);
    let bytes = BYTES.load(Ordering::Relaxed);
    println!("records=8 runs={RUNS} allocations_per_extract={} allocated_bytes_per_extract={} elapsed_ms={}",
        allocations / RUNS, bytes / RUNS, elapsed.as_millis());
}
