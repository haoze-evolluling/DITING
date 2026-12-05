use super::*;
use std::sync::mpsc::{self, Receiver, RecvTimeoutError};
use std::thread::{self, JoinHandle};
use std::time::Instant;

struct Consumer {
    queue: Arc<Egress>,
    received: Receiver<Option<Vec<u8>>>,
    thread: Option<JoinHandle<()>>,
}

impl Consumer {
    fn new(queue: &Arc<Egress>, count: usize) -> Self {
        let (tx, received) = mpsc::channel();
        let waiting = Arc::clone(queue);
        let thread = thread::spawn(move || {
            for _ in 0..count {
                let packet = waiting.wait();
                let closed = packet.is_none();
                if tx.send(packet).is_err() || closed {
                    return;
                }
            }
        });
        Self {
            queue: Arc::clone(queue),
            received,
            thread: Some(thread),
        }
    }

    fn sleeping(&self) {
        let deadline = Instant::now() + Duration::from_secs(2);
        while !self.queue.sleeping.load(Ordering::Acquire) {
            assert!(
                Instant::now() < deadline,
                "consumer must enter event-driven wait"
            );
            thread::yield_now();
        }
    }

    fn receive(&self) -> Option<Vec<u8>> {
        self.received
            .recv_timeout(Duration::from_secs(2))
            .expect("packet/close must wake consumer")
    }
}

impl Drop for Consumer {
    fn drop(&mut self) {
        // 断言失败时也关闭并回收线程，避免失败测试留下永久等待者。
        self.queue.close();
        if let Some(thread) = self.thread.take() {
            if !std::thread::panicking() {
                thread.join().unwrap();
            } else {
                let _ = thread.join();
            }
        }
    }
}

#[test]
fn an_idle_wait_does_not_return_on_the_old_periodic_timeout() {
    let queue = Arc::new(Egress::new(2));
    let consumer = Consumer::new(&queue, 1);
    consumer.sleeping();
    assert_eq!(
        consumer.received.recv_timeout(Duration::from_millis(450)),
        Err(RecvTimeoutError::Timeout)
    );
    queue.push(vec![7, 8, 9]);
    assert_eq!(consumer.receive(), Some(vec![7, 8, 9]));
    assert_eq!(queue.dropped(), 0);
}

#[test]
fn closing_wakes_an_event_driven_consumer() {
    let queue = Arc::new(Egress::new(2));
    let consumer = Consumer::new(&queue, 1);
    consumer.sleeping();
    queue.close();
    assert_eq!(consumer.receive(), None);
    assert!(!queue.sleeping.load(Ordering::Acquire));
}

#[test]
fn closed_queues_keep_buffered_fifo_packets_then_return_none() {
    let queue = Egress::new(2);
    queue.push(vec![1]);
    queue.push(vec![2]);
    queue.close();
    assert_eq!(queue.wait(), Some(vec![1]));
    assert_eq!(queue.wait(), Some(vec![2]));
    assert_eq!(queue.wait(), None);
    assert!(queue.is_empty());
    assert_eq!(queue.dropped(), 0);
}

#[test]
fn a_notification_without_a_packet_keeps_waiting() {
    let queue = Arc::new(Egress::new(2));
    let consumer = Consumer::new(&queue, 1);
    consumer.sleeping();
    {
        let _guard = queue.wait_lock.lock().unwrap();
        queue.wait_cv.notify_one();
    }
    assert_eq!(
        consumer.received.recv_timeout(Duration::from_millis(20)),
        Err(RecvTimeoutError::Timeout)
    );
    consumer.sleeping();
    queue.push(vec![42]);
    assert_eq!(consumer.receive(), Some(vec![42]));
}

#[test]
fn repeated_handoffs_do_not_miss_packet_or_close_wakeups() {
    let queue = Arc::new(Egress::new(1));
    let total = 200u32;
    let consumer = Consumer::new(&queue, total as usize + 1);
    consumer.sleeping();
    for number in 0..total {
        queue.push(number.to_le_bytes().to_vec());
        assert_eq!(consumer.receive(), Some(number.to_le_bytes().to_vec()));
    }
    queue.close();
    assert_eq!(consumer.receive(), None);
    assert!(queue.is_empty());
    assert_eq!(queue.dropped(), 0);
}
