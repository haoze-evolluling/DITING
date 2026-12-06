use std::sync::Arc;

use tokio::sync::{mpsc, watch};
use tokio::task::JoinSet;

use crate::engine::Engine;
use crate::tunnel::dnsflow::Inbound;
use crate::tunnel::gate::FlowContext;

pub(super) struct Flow {
    pub(super) tx: mpsc::Sender<Inbound>,
    pub(super) context: FlowContext,
    pub(super) cancel: Option<watch::Sender<bool>>,
}

pub(super) fn spawn_flow(
    engine: &Arc<Engine>,
    flow_tasks: &mut JoinSet<()>,
    future: impl std::future::Future<Output = ()> + Send + 'static,
) {
    flow_tasks.spawn_on(future, engine.runtime().handle());
}

pub(super) fn reap_flows(flow_tasks: &mut JoinSet<()>) {
    while flow_tasks.try_join_next().is_some() {}
}
