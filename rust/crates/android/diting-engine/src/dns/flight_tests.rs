use super::*;
use std::future::Future;
use std::pin::Pin;
use std::task::{Context, Poll, Waker};

fn poll<F: Future>(future: Pin<&mut F>) -> Poll<F::Output> {
    future.poll(&mut Context::from_waker(Waker::noop()))
}

#[test]
fn clones_share_one_state_and_each_waiter_keeps_owned_result_bytes() {
    let flight = Flight::new();
    let followers: Vec<_> = (0..8).map(|_| flight.clone()).collect();
    assert_eq!(Arc::strong_count(&flight.state), 9);
    assert_eq!(
        std::mem::size_of::<Flight>(),
        std::mem::size_of::<Arc<FlightState>>()
    );
    for follower in &followers {
        assert!(Arc::ptr_eq(&flight.state, &follower.state));
    }
    let mut waiting: Vec<_> = followers
        .iter()
        .map(|follower| Box::pin(follower.wait()))
        .collect();
    for waiter in &mut waiting {
        assert!(poll(waiter.as_mut()).is_pending());
    }
    flight.finish(Ok((vec![0, 1, 255], "provider-a".to_string())));
    for waiter in &mut waiting {
        let Poll::Ready(Ok((mut bytes, provider))) = poll(waiter.as_mut()) else {
            panic!("every registered follower must finish");
        };
        assert_eq!(bytes, [0, 1, 255]);
        assert_eq!(provider, "provider-a");
        bytes[0] = 42;
    }
    let mut late = Box::pin(flight.wait());
    assert_eq!(
        poll(late.as_mut()),
        Poll::Ready(Ok((vec![0, 1, 255], "provider-a".to_string())))
    );
}

#[test]
fn an_early_notification_does_not_lose_a_later_error() {
    let flight = Flight::new();
    let mut waiter = Box::pin(flight.wait());
    assert!(poll(waiter.as_mut()).is_pending());
    flight.state.notify.notify_waiters();
    assert!(poll(waiter.as_mut()).is_pending());
    flight.finish(Err("upstream failed".to_string()));
    assert_eq!(
        poll(waiter.as_mut()),
        Poll::Ready(Err("upstream failed".to_string()))
    );
    let mut late = Box::pin(flight.wait());
    assert_eq!(
        poll(late.as_mut()),
        Poll::Ready(Err("upstream failed".to_string()))
    );
}

#[test]
fn cancelled_guard_moves_key_borrows_engine_and_cleans_the_flight() {
    let engine = Arc::new(Engine::new());
    let key = vec![1, 2, 3];
    let key_ptr = key.as_ptr();
    let (flight, leader) = engine.flight(&key);
    assert!(leader);
    let (follower, leader) = engine.flight(&key);
    assert!(!leader);
    let guard = LeaderGuard {
        flight,
        engine: &engine,
        key,
        finished: false,
    };
    assert_eq!(guard.key.as_ptr(), key_ptr);
    assert_eq!(Arc::strong_count(&engine), 1, "guard 不增加引擎引用计数");
    let mut waiter = Box::pin(follower.wait());
    assert!(poll(waiter.as_mut()).is_pending());
    drop(guard);
    assert_eq!(
        poll(waiter.as_mut()),
        Poll::Ready(Err("resolution cancelled".to_string()))
    );
    assert!(engine.flights().lock().unwrap().is_empty());
    let (replacement, leader) = engine.flight(&[1, 2, 3]);
    assert!(leader);
    assert!(!Arc::ptr_eq(&replacement.state, &follower.state));
    engine.finish_flight(&[1, 2, 3]);
}

#[test]
fn completed_guard_does_not_cancel_or_remove_a_replacement() {
    let engine = Engine::new();
    let key = vec![1, 2, 3];
    let (flight, leader) = engine.flight(&key);
    assert!(leader);
    let (follower, _) = engine.flight(&key);
    let mut guard = LeaderGuard {
        flight,
        engine: &engine,
        key,
        finished: false,
    };
    guard.flight.finish(Ok((vec![7], "p1".to_string())));
    engine.finish_flight(&guard.key);
    guard.finished = true;
    let (replacement, leader) = engine.flight(&guard.key);
    assert!(leader);
    drop(guard);
    let (still_present, leader) = engine.flight(&[1, 2, 3]);
    assert!(!leader);
    assert!(Arc::ptr_eq(&still_present.state, &replacement.state));
    let mut waiter = Box::pin(follower.wait());
    assert_eq!(
        poll(waiter.as_mut()),
        Poll::Ready(Ok((vec![7], "p1".to_string())))
    );
    engine.finish_flight(&[1, 2, 3]);
}
