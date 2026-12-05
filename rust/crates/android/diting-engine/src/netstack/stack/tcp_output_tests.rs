use super::*;
use crate::netstack::{FlowOutput, Limits};

fn key(port: u16) -> TcpKey {
    TcpKey::new(
        "8.8.8.8:443".parse().unwrap(),
        format!("10.0.0.2:{port}").parse().unwrap(),
    )
}

fn net_with_flows(count: u16) -> Netstack {
    let mut net = Netstack::new(Limits::default());
    for port in 1..=count {
        net.open_tcp(key(port), Instant::ZERO);
    }
    net
}

// 优化前的实现：逐轮比较数据、流顺序及一次性 EOF/关闭标记。
fn original_take(net: &mut Netstack) -> Vec<FlowOutput> {
    let mut output = Vec::new();
    for flow in net.tcp.values_mut() {
        let data = flow.take_data();
        let eof = flow.recv_closed && !flow.eof_reported;
        if eof {
            flow.eof_reported = true;
        }
        if data.is_empty() && !eof && !flow.closed {
            continue;
        }
        output.push(FlowOutput {
            key: flow.key,
            data,
            eof,
            closed: flow.closed,
        });
    }
    output
}

fn assert_outputs(actual: &[FlowOutput], expected: &[FlowOutput]) {
    assert_eq!(actual.len(), expected.len());
    for (actual, expected) in actual.iter().zip(expected) {
        assert_eq!(actual.key, expected.key);
        assert_eq!(actual.data, expected.data);
        assert_eq!(actual.eof, expected.eof);
        assert_eq!(actual.closed, expected.closed);
    }
}

#[test]
fn reused_batches_match_original_data_order_and_lifecycle() {
    let mut actual = net_with_flows(8);
    let mut reference = net_with_flows(8);
    let mut output = Vec::new();
    for round in 0..16u8 {
        for net in [&mut actual, &mut reference] {
            for (index, flow) in net.tcp.values_mut().enumerate() {
                if (index + round as usize).is_multiple_of(3) {
                    flow.push_chunk(vec![round, index as u8]);
                    flow.push_chunk(vec![0, 255]);
                }
                flow.recv_closed = round >= index as u8;
                flow.closed = round >= index as u8 + 8;
            }
        }
        actual.collect_tcp_output_into(&mut output);
        assert_outputs(&output, &original_take(&mut reference));
        for (actual, reference) in actual.tcp.values().zip(reference.tcp.values()) {
            assert_eq!(actual.buffered(), reference.buffered());
            assert_eq!(actual.eof_reported, reference.eof_reported);
        }
        // 和栈线程一样逐个移动块，然后保留容器分配。
        for item in output.drain(..) {
            drop(item);
        }
    }
    assert_outputs(&actual.take_tcp_output(), &original_take(&mut reference));
}

#[test]
fn drained_batch_reuses_capacity_and_payload_ownership() {
    let mut net = net_with_flows(8);
    let mut output = Vec::new();
    let mut batch_ptr = None;
    for round in 0..32u8 {
        let mut payload_ptrs = Vec::new();
        for flow in net.tcp.values_mut() {
            let chunk = vec![round; 128];
            payload_ptrs.push(chunk.as_ptr());
            flow.push_chunk(chunk);
        }
        net.collect_tcp_output_into(&mut output);
        if let Some(ptr) = batch_ptr {
            assert_eq!(output.as_ptr(), ptr, "批次不能重新分配");
        } else {
            batch_ptr = Some(output.as_ptr());
        }
        assert_eq!(output.len(), 8);
        for (item, ptr) in output.drain(..).zip(payload_ptrs) {
            assert_eq!(item.data.as_ptr(), ptr, "单块数据不能复制");
            assert_eq!(item.data, vec![round; 128]);
        }
        assert!(output.is_empty());
    }
    let capacity = output.capacity();
    net.collect_tcp_output_into(&mut output);
    assert!(output.is_empty());
    assert_eq!(output.capacity(), capacity, "空闲轮次也保留批次容量");
}

#[test]
fn requeued_data_preserves_order_and_retries_eof_once() {
    let mut net = net_with_flows(1);
    let flow = net.tcp.get_mut(&key(1)).unwrap();
    flow.push_chunk(b"first".to_vec());
    flow.recv_closed = true;
    let mut output = Vec::new();
    net.collect_tcp_output_into(&mut output);
    let item = output.pop().unwrap();
    assert!(item.eof);
    let ptr = item.data.as_ptr();
    net.tcp_requeue(&item.key, item.data, item.eof);
    net.collect_tcp_output_into(&mut output);
    assert_eq!(output[0].data.as_ptr(), ptr);
    let item = output.pop().unwrap();
    net.tcp_requeue(&item.key, item.data, item.eof);
    net.tcp
        .get_mut(&key(1))
        .unwrap()
        .push_chunk(b"second".to_vec());
    net.collect_tcp_output_into(&mut output);
    assert_eq!(output[0].data, b"firstsecond");
    assert!(output[0].eof);
    output.clear();
    net.collect_tcp_output_into(&mut output);
    assert!(output.is_empty(), "成功投递后 EOF 不能重复");
}
