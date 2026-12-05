mod support;

use std::future::Future;
use std::net::UdpSocket;
use std::pin::Pin;
use std::sync::Arc;
use std::task::{Context, Waker};
use std::time::Duration;

use diting_engine::dns::flight;
use diting_engine::Engine;

fn configured_engine(socket: &UdpSocket) -> Arc<Engine> {
    let engine = Arc::new(Engine::new());
    let config = support::config_json(
        "single",
        &[support::provider_json(
            "p1",
            "PLAIN",
            &socket.local_addr().unwrap().to_string(),
            "",
        )],
        None,
    );
    engine.apply_dns_config(&config).unwrap();
    engine
}

fn assert_pending<F: Future>(future: Pin<&mut F>) {
    assert!(future
        .poll(&mut Context::from_waker(Waker::noop()))
        .is_pending());
}

#[test]
fn concurrent_requests_share_one_upstream_response_and_provider() {
    let socket = UdpSocket::bind("127.0.0.1:0").unwrap();
    socket.set_nonblocking(true).unwrap();
    // 引擎的 runtime 必须在异步上下文之外构建及销毁。
    let engine = configured_engine(&socket);
    let runtime = tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .unwrap();
    runtime.block_on(async {
        let server = tokio::net::UdpSocket::from_std(socket).unwrap();
        let query = support::query_wire("coalesced.test", 42);
        let mut leader = Box::pin(flight::resolve(&engine, &query));
        let mut buffer = [0u8; 4096];
        let (read, peer) = tokio::time::timeout(Duration::from_secs(2), async {
            tokio::select! {
                result = &mut leader => panic!("held upstream cannot finish: {result:?}"),
                received = server.recv_from(&mut buffer) => received.unwrap(),
            }
        }).await.unwrap();
        let mut followers: Vec<_> = (0..8).map(|_| Box::pin(flight::resolve(&engine, &query))).collect();
        for follower in &mut followers {
            assert_pending(follower.as_mut());
        }
        let response = support::answer_wire(&buffer[..read], [1, 2, 3, 4], 60);
        server.send_to(&response, peer).await.unwrap();
        let (bytes, shared, provider) = tokio::time::timeout(Duration::from_secs(2), leader).await.unwrap().unwrap();
        assert_eq!(bytes, support::answer_wire(&query, [1, 2, 3, 4], 60));
        assert!(!shared);
        for follower in followers {
            let result = tokio::time::timeout(Duration::from_secs(2), follower).await.unwrap().unwrap();
            assert_eq!(result, (bytes.clone(), true, provider.clone()));
        }
        assert!(matches!(server.try_recv_from(&mut buffer), Err(error) if error.kind() == std::io::ErrorKind::WouldBlock));
    });
}

#[test]
fn cancelling_a_polled_leader_releases_followers_and_allows_a_retry() {
    let socket = UdpSocket::bind("127.0.0.1:0").unwrap();
    socket.set_nonblocking(true).unwrap();
    let engine = configured_engine(&socket);
    let runtime = tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .unwrap();
    runtime.block_on(async {
        let server = tokio::net::UdpSocket::from_std(socket).unwrap();
        let query = support::query_wire("cancelled.test", 7);
        let mut leader = Box::pin(flight::resolve(&engine, &query));
        let mut buffer = [0u8; 4096];
        tokio::time::timeout(Duration::from_secs(2), async {
            tokio::select! {
                result = &mut leader => panic!("held upstream cannot finish: {result:?}"),
                received = server.recv_from(&mut buffer) => { received.unwrap(); },
            }
        })
        .await
        .unwrap();
        let mut followers: Vec<_> = (0..8)
            .map(|_| Box::pin(flight::resolve(&engine, &query)))
            .collect();
        for follower in &mut followers {
            assert_pending(follower.as_mut());
        }
        drop(leader);
        for follower in followers {
            let result = tokio::time::timeout(Duration::from_secs(2), follower)
                .await
                .unwrap();
            assert_eq!(result, Err("resolution cancelled".to_string()));
        }
        let mut retry = Box::pin(flight::resolve(&engine, &query));
        let (read, peer) = tokio::time::timeout(Duration::from_secs(2), async {
            tokio::select! {
                result = &mut retry => panic!("retry must reach upstream: {result:?}"),
                received = server.recv_from(&mut buffer) => received.unwrap(),
            }
        })
        .await
        .unwrap();
        let response = support::answer_wire(&buffer[..read], [5, 6, 7, 8], 60);
        server.send_to(&response, peer).await.unwrap();
        let (bytes, shared, _) = tokio::time::timeout(Duration::from_secs(2), retry)
            .await
            .unwrap()
            .unwrap();
        assert_eq!(bytes, support::answer_wire(&query, [5, 6, 7, 8], 60));
        assert!(!shared, "重试请求必须成为新的 leader");
    });
}
