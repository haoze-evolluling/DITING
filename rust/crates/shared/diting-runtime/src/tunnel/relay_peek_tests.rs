use super::*;
use std::future::Future;
use std::task::{Context, Poll, Waker};

async fn original_peek(
    inbound: &mut mpsc::Receiver<Inbound>,
    timeout: Duration,
) -> (Vec<u8>, bool) {
    let mut peeked = Vec::new();
    match tokio::time::timeout(timeout, inbound.recv()).await {
        Ok(Some(Inbound::Data(data))) => peeked.extend_from_slice(&data),
        Ok(Some(Inbound::Eof)) | Ok(None) => return (peeked, true),
        Err(_) => return (peeked, false),
    }
    while peeked.len() < HOST_PEEK_SIZE {
        match inbound.try_recv() {
            Ok(Inbound::Data(data)) => peeked.extend_from_slice(&data),
            Ok(Inbound::Eof) => return (peeked, true),
            Err(_) => break,
        }
    }
    (peeked, false)
}

fn remaining(inbound: &mut mpsc::Receiver<Inbound>) -> Vec<Option<Vec<u8>>> {
    let mut rest = Vec::new();
    while let Ok(item) = inbound.try_recv() {
        rest.push(match item {
            Inbound::Data(data) => Some(data),
            Inbound::Eof => None,
        });
    }
    rest
}

#[tokio::test]
async fn first_chunk_keeps_its_buffer_instead_of_copying() {
    for length in [1, 4095, 4096, 4097, 8192] {
        let (sender, mut inbound) = mpsc::channel(4);
        let data = vec![17; length];
        let ptr = data.as_ptr();
        let capacity = data.capacity();
        sender.try_send(Inbound::Data(data)).unwrap();
        let (peeked, eof) = peek_client(&mut inbound, Duration::from_secs(1)).await;
        assert_eq!(peeked.as_ptr(), ptr);
        assert_eq!(peeked.capacity(), capacity);
        assert_eq!(peeked, vec![17; length]);
        assert!(!eof);
        assert!(remaining(&mut inbound).is_empty());
    }
}

#[tokio::test]
async fn chunk_boundaries_eof_and_remaining_input_match_the_original() {
    for first in [0, 1, 4095, 4096, 4097] {
        for second in [0, 1, 4096] {
            for eof in [false, true] {
                for closed in [false, true] {
                    let (sender, mut actual) = mpsc::channel(8);
                    let (reference_sender, mut reference) = mpsc::channel(8);
                    for (index, length) in [first, second, 3].into_iter().enumerate() {
                        sender
                            .try_send(Inbound::Data(vec![index as u8; length]))
                            .unwrap();
                        reference_sender
                            .try_send(Inbound::Data(vec![index as u8; length]))
                            .unwrap();
                    }
                    if eof {
                        sender.try_send(Inbound::Eof).unwrap();
                        reference_sender.try_send(Inbound::Eof).unwrap();
                    }
                    let senders = (sender, reference_sender);
                    let _open_senders = if closed {
                        drop(senders);
                        None
                    } else {
                        Some(senders)
                    };
                    assert_eq!(
                        peek_client(&mut actual, Duration::from_secs(1)).await,
                        original_peek(&mut reference, Duration::from_secs(1)).await
                    );
                    assert_eq!(remaining(&mut actual), remaining(&mut reference));
                }
            }
        }
    }
}

#[tokio::test]
async fn pending_timeout_and_initial_eof_keep_the_original_results() {
    let (sender, mut actual) = mpsc::channel(4);
    let (reference_sender, mut reference) = mpsc::channel(4);
    assert_eq!(
        peek_client(&mut actual, Duration::ZERO).await,
        original_peek(&mut reference, Duration::ZERO).await
    );
    assert_eq!(remaining(&mut actual), remaining(&mut reference));

    let mut pending = Box::pin(peek_client(&mut actual, Duration::from_secs(1)));
    assert!(matches!(
        pending
            .as_mut()
            .poll(&mut Context::from_waker(Waker::noop())),
        Poll::Pending
    ));
    let request = b"GET / HTTP/1.1\r\nHost: EXAMPLE.TEST\r\n\r\n".to_vec();
    sender.try_send(Inbound::Data(request.clone())).unwrap();
    reference_sender.try_send(Inbound::Data(request)).unwrap();
    let result = pending.await;
    assert_eq!(
        result,
        original_peek(&mut reference, Duration::from_secs(1)).await
    );
    assert_eq!(sniff_host(&result.0).as_deref(), Some("example.test"));

    sender.try_send(Inbound::Eof).unwrap();
    reference_sender.try_send(Inbound::Eof).unwrap();
    assert_eq!(
        peek_client(&mut actual, Duration::from_secs(1)).await,
        (Vec::new(), true)
    );
    assert_eq!(
        original_peek(&mut reference, Duration::from_secs(1)).await,
        (Vec::new(), true)
    );
    drop(sender);
    drop(reference_sender);
    assert_eq!(
        peek_client(&mut actual, Duration::from_secs(1)).await,
        (Vec::new(), true)
    );
    assert_eq!(
        original_peek(&mut reference, Duration::from_secs(1)).await,
        (Vec::new(), true)
    );
}
