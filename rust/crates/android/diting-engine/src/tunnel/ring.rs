use std::cell::UnsafeCell;
use std::mem::MaybeUninit;
use std::sync::atomic::{AtomicUsize, Ordering};

#[repr(align(64))]
struct CachePadded<T>(T);

struct Slot<T> {
    sequence: AtomicUsize,
    value: UnsafeCell<MaybeUninit<T>>,
}

pub(crate) struct BoundedRing<T> {
    slots: Box<[Slot<T>]>,
    mask: usize,
    capacity: usize,
    enqueue_pos: CachePadded<AtomicUsize>,
    dequeue_pos: CachePadded<AtomicUsize>,
    reserved: CachePadded<AtomicUsize>,
}

// SAFETY: `slots` is owned by the ring and is not moved out while shared. Each slot's
// sequence number grants exactly one producer exclusive write access or one consumer
// exclusive read access; publication/reuse is ordered by Release/Acquire operations.
// Moving the ring therefore only moves `T` values between threads, requiring `T: Send`.
unsafe impl<T: Send> Send for BoundedRing<T> {}

// SAFETY: Concurrent access is mediated by the per-slot sequence protocol and atomic
// enqueue/dequeue positions. A producer initializes a slot before publishing it, and a
// consumer reads it only after observing publication; the slot is not reused until that
// read completes and the consumer publishes the next free sequence. Thus shared access
// never aliases a live `&mut T` or reads uninitialized storage; `T: Send` is sufficient.
unsafe impl<T: Send> Sync for BoundedRing<T> {}

impl<T> BoundedRing<T> {
    pub(crate) fn new(capacity: usize) -> Self {
        if capacity == 0 {
            return Self {
                slots: Box::new([]),
                mask: 0,
                capacity: 0,
                enqueue_pos: CachePadded(AtomicUsize::new(0)),
                dequeue_pos: CachePadded(AtomicUsize::new(0)),
                reserved: CachePadded(AtomicUsize::new(0)),
            };
        }
        let ring_cap = capacity.max(2).next_power_of_two();
        let slots: Vec<Slot<T>> = (0..ring_cap)
            .map(|index| Slot {
                sequence: AtomicUsize::new(index),
                value: UnsafeCell::new(MaybeUninit::uninit()),
            })
            .collect();
        Self {
            slots: slots.into_boxed_slice(),
            mask: ring_cap - 1,
            capacity,
            enqueue_pos: CachePadded(AtomicUsize::new(0)),
            dequeue_pos: CachePadded(AtomicUsize::new(0)),
            reserved: CachePadded(AtomicUsize::new(0)),
        }
    }

    pub(crate) fn try_push(&self, value: T) -> Result<(), T> {
        if self.capacity == 0 {
            return Err(value);
        }
        let exact_cap = self.capacity < self.slots.len();
        if exact_cap {
            let mut cur = self.reserved.0.load(Ordering::Acquire);
            loop {
                if cur >= self.capacity {
                    return Err(value);
                }
                match self.reserved.0.compare_exchange_weak(
                    cur,
                    cur + 1,
                    Ordering::Acquire,
                    Ordering::Acquire,
                ) {
                    Ok(_) => break,
                    Err(next) => cur = next,
                }
            }
        }

        let mut pos = self.enqueue_pos.0.load(Ordering::Relaxed);
        loop {
            let slot = &self.slots[pos & self.mask];
            let seq = slot.sequence.load(Ordering::Acquire);
            let diff = seq.wrapping_sub(pos) as isize;
            if diff == 0 {
                match self.enqueue_pos.0.compare_exchange_weak(
                    pos,
                    pos.wrapping_add(1),
                    Ordering::Relaxed,
                    Ordering::Relaxed,
                ) {
                    Ok(_) => {
                        // SAFETY: Winning the enqueue-position CAS gives this producer the
                        // unique reservation for `slot`; its sequence matched `pos`, so it
                        // is free and no consumer can read it until the Release store below.
                        unsafe { (*slot.value.get()).write(value) };
                        slot.sequence.store(pos.wrapping_add(1), Ordering::Release);
                        return Ok(());
                    }
                    Err(next) => pos = next,
                }
            } else if diff < 0 {
                if exact_cap {
                    self.reserved.0.fetch_sub(1, Ordering::Release);
                }
                return Err(value);
            } else {
                pos = self.enqueue_pos.0.load(Ordering::Relaxed);
            }
        }
    }

    pub(crate) fn try_pop(&self) -> Option<T> {
        if self.capacity == 0 {
            return None;
        }
        let exact_cap = self.capacity < self.slots.len();
        let mut pos = self.dequeue_pos.0.load(Ordering::Relaxed);
        loop {
            let slot = &self.slots[pos & self.mask];
            let seq = slot.sequence.load(Ordering::Acquire);
            let diff = seq.wrapping_sub(pos.wrapping_add(1)) as isize;
            if diff == 0 {
                match self.dequeue_pos.0.compare_exchange_weak(
                    pos,
                    pos.wrapping_add(1),
                    Ordering::Relaxed,
                    Ordering::Relaxed,
                ) {
                    Ok(_) => {
                        // SAFETY: Winning the dequeue-position CAS gives this consumer the
                        // unique reservation for the initialized slot. Its Acquire sequence
                        // load observes the producer's publication; the slot is marked free
                        // only after this read, so no producer can overwrite it concurrently.
                        let value = unsafe { (*slot.value.get()).assume_init_read() };
                        slot.sequence
                            .store(pos.wrapping_add(self.mask + 1), Ordering::Release);
                        if exact_cap {
                            self.reserved.0.fetch_sub(1, Ordering::Release);
                        }
                        return Some(value);
                    }
                    Err(next) => pos = next,
                }
            } else if diff < 0 {
                return None;
            } else {
                pos = self.dequeue_pos.0.load(Ordering::Relaxed);
            }
        }
    }

    pub(crate) fn len(&self) -> usize {
        let tail = self.enqueue_pos.0.load(Ordering::Acquire);
        let head = self.dequeue_pos.0.load(Ordering::Acquire);
        (tail.wrapping_sub(head) as isize).max(0) as usize
    }

    pub(crate) fn is_empty(&self) -> bool {
        self.len() == 0
    }
}

impl<T> Drop for BoundedRing<T> {
    fn drop(&mut self) {
        while self.try_pop().is_some() {}
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;

    #[test]
    fn non_power_of_two_capacity_enforces_exact_bound() {
        let ring = BoundedRing::new(3);
        assert!(ring.try_push(1).is_ok());
        assert!(ring.try_push(2).is_ok());
        assert!(ring.try_push(3).is_ok());
        assert_eq!(ring.try_push(4), Err(4));
        assert_eq!(ring.len(), 3);
        assert_eq!(ring.try_pop(), Some(1));
        assert!(ring.try_push(4).is_ok());
        assert_eq!(ring.try_pop(), Some(2));
        assert_eq!(ring.try_pop(), Some(3));
        assert_eq!(ring.try_pop(), Some(4));
        assert_eq!(ring.try_pop(), None);
        assert!(ring.is_empty());
    }

    #[test]
    fn mpsc_concurrent_stress_preserves_all_items() {
        let ring = Arc::new(BoundedRing::<usize>::new(256));
        let producers = 4usize;
        let per_producer = 5_000usize;
        let mut handles = Vec::new();
        for tid in 0..producers {
            let r = Arc::clone(&ring);
            handles.push(std::thread::spawn(move || {
                for i in 0..per_producer {
                    let value = tid * per_producer + i;
                    while r.try_push(value).is_err() {
                        std::thread::yield_now();
                    }
                }
            }));
        }

        let total = producers * per_producer;
        let mut seen = vec![false; total];
        let mut popped = 0usize;
        while popped < total {
            if let Some(value) = ring.try_pop() {
                assert!(!seen[value], "duplicate value {value}");
                seen[value] = true;
                popped += 1;
            } else {
                std::thread::yield_now();
            }
        }
        for handle in handles {
            handle.join().unwrap();
        }
        assert!(ring.is_empty());
    }
}
