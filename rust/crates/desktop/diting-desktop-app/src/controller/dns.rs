use diting_desktop_api::platform_types::PortCheckResult;

use crate::controller::{effective_listen_addresses, ControllerError};
use crate::AppRuntime;

fn needs_port53(udp: &[String], tcp: &[String]) -> bool {
    udp.iter()
        .chain(tcp.iter())
        .any(|address| address.ends_with(":53"))
}

fn fallback_conflict(message: impl Into<String>) -> ControllerError {
    ControllerError::conflict(PortCheckResult {
        available: false,
        diagnostic: message.into(),
        ..PortCheckResult::default()
    })
}

impl AppRuntime {
    /// 记录「服务重启后是否自动恢复解析」，供开机自启时还原上次状态。
    /// 配置写入失败不影响已经完成的启停操作。
    pub(crate) fn persist_auto_start(&self, enabled: bool) {
        if self.config().dns.auto_start != enabled {
            if let Err(error) = self.update_config(|config| config.dns.auto_start = enabled) {
                eprintln!("[配置] 保存解析自动恢复状态失败: {error}");
            }
        }
    }

    /// 记录「服务重启后是否自动接管系统 DNS」。
    pub(crate) fn persist_auto_takeover(&self, enabled: bool) {
        if self.config().takeover.auto_takeover_on_start != enabled {
            if let Err(error) =
                self.update_config(|config| config.takeover.auto_takeover_on_start = enabled)
            {
                eprintln!("[配置] 保存系统 DNS 接管自动恢复状态失败: {error}");
            }
        }
    }

    pub async fn start_dns_checked(&self) -> Result<(), ControllerError> {
        if self.is_openwrt_platform() {
            return self.start_openwrt_dns_and_takeover().await;
        }
        if self.is_dns_running() {
            self.persist_auto_start(true);
            return Ok(());
        }
        let config = self.config();
        let (udp, tcp) = effective_listen_addresses(&config.dns);
        let checker = self
            .platform()
            .and_then(|platform| platform.port_checker.clone());

        if needs_port53(&udp, &tcp) {
            if let Some(checker) = checker.clone() {
                match checker.check_port53_for_addresses(&udp, &tcp).await {
                    Ok(result) if !result.available => {
                        return Err(ControllerError::conflict(result));
                    }
                    Ok(_) => {}
                    Err(error) => {
                        return Err(fallback_conflict(format!("端口检测失败: {error}")));
                    }
                }
            }
        }

        if let Err(error) = self.start_dns().await {
            if let Some(checker) = checker {
                if let Ok(result) = checker.check_port53_for_addresses(&udp, &tcp).await {
                    return Err(ControllerError::conflict(result));
                }
            }
            return Err(ControllerError::new(format!(
                "启动 DNS 监听器失败: {error}"
            )));
        }
        self.persist_auto_start(true);
        Ok(())
    }

    pub async fn stop_dns_checked(&self) -> Result<(), ControllerError> {
        if self.is_openwrt_platform() {
            return self.stop_openwrt_dns_and_takeover(true).await;
        }
        if let Some(platform) = self.platform() {
            if let Some(manager) = platform.dns_manager.clone() {
                if manager.is_takeover_active() {
                    let _ = manager.restore().await;
                }
            }
        }
        self.stop_dns().await;
        self.persist_auto_start(false);
        self.persist_auto_takeover(false);
        Ok(())
    }
}
