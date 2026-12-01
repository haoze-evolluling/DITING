use std::sync::atomic::Ordering;
use std::sync::Arc;

use crate::error::EngineResult;
use crate::logs::EventSink;

use super::Engine;

impl Engine {
    pub fn set_event_sink(&self, sink: Option<Arc<dyn EventSink>>) {
        self.logs.set_sink(sink);
    }

    pub fn start_standalone(self: &Arc<Self>, port: u16) -> EngineResult<()> {
        self.start_standalone_with_local(port, 0)
    }

    /// 同时启动局域网监听与（可选的）仅回环本机监听。
    ///
    /// 本机接管走 `nat OUTPUT` 的 REDIRECT，Linux 会把它改成发往
    /// `127.0.0.1:<local_port>`；应答源地址必须同样是 `127.0.0.1`，conntrack
    /// 才能还原回原始 DNS 服务器，所以本机监听必须单独绑定回环地址。
    pub fn start_standalone_with_local(
        self: &Arc<Self>,
        port: u16,
        local_port: u16,
    ) -> EngineResult<()> {
        let mut server = self
            .server
            .lock()
            .unwrap_or_else(|error| error.into_inner());
        let mut local = self
            .local_server
            .lock()
            .unwrap_or_else(|error| error.into_inner());
        if let Some(existing) = server.take() {
            existing.stop();
        }
        if let Some(existing) = local.take() {
            existing.stop();
        }
        let started = crate::standalone::start(Arc::clone(self), port)?;
        let started_local = if local_port > 0 {
            match crate::standalone::start_local(Arc::clone(self), local_port) {
                Ok(listener) => Some(listener),
                Err(error) => {
                    started.stop();
                    return Err(error);
                }
            }
        } else {
            None
        };
        *server = Some(started);
        *local = started_local;
        self.running.store(true, Ordering::Release);
        Ok(())
    }

    pub fn stop_standalone(&self) {
        {
            let mut server = self
                .server
                .lock()
                .unwrap_or_else(|error| error.into_inner());
            if let Some(started) = server.take() {
                started.stop();
            }
        }
        {
            let mut local = self
                .local_server
                .lock()
                .unwrap_or_else(|error| error.into_inner());
            if let Some(started) = local.take() {
                started.stop();
            }
        }
        self.running.store(false, Ordering::Release);
    }

    pub fn stop(&self) {
        self.stop_standalone();
        self.stop_full();
        self.cache.clear();
    }

    pub fn is_running(&self) -> bool {
        self.running.load(Ordering::Acquire) || self.is_full_running()
    }

    pub fn started_at_ms(&self) -> i64 {
        self.started_at_ms
    }

    pub fn standalone_port(&self) -> Option<u16> {
        self.server
            .lock()
            .unwrap_or_else(|error| error.into_inner())
            .as_ref()
            .map(|server| server.port())
    }

    /// 本机接管监听端口；未开启时为 `None`。
    pub fn standalone_local_port(&self) -> Option<u16> {
        self.local_server
            .lock()
            .unwrap_or_else(|error| error.into_inner())
            .as_ref()
            .map(|server| server.port())
    }
}
