use std::future::Future;
use std::sync::Arc;
use std::time::{Duration, Instant};

use diting_desktop_app::AppRuntime;
use diting_desktop_platform::traits::{AdapterScanner, DnsManager};

/// 开机时网络可能晚于服务就绪，给常见 DHCP/Wi-Fi 建链留出足够的恢复时间。
const AUTO_TAKEOVER_MAX_WAIT: Duration = Duration::from_secs(5 * 60);
const AUTO_TAKEOVER_INITIAL_DELAY: Duration = Duration::from_secs(1);
const AUTO_TAKEOVER_MAX_DELAY: Duration = Duration::from_secs(15);

#[derive(Clone, Copy, Debug)]
struct RetryPolicy {
    max_wait: Duration,
    initial_delay: Duration,
    max_delay: Duration,
}

impl Default for RetryPolicy {
    fn default() -> Self {
        Self {
            max_wait: AUTO_TAKEOVER_MAX_WAIT,
            initial_delay: AUTO_TAKEOVER_INITIAL_DELAY,
            max_delay: AUTO_TAKEOVER_MAX_DELAY,
        }
    }
}

enum Attempt<T> {
    Ready(T),
    Retry(String),
    Stop(String),
}

async fn with_backoff<F, Fut, T>(policy: RetryPolicy, mut attempt: F) -> Option<T>
where
    F: FnMut(usize) -> Fut,
    Fut: Future<Output = Attempt<T>>,
{
    let started = Instant::now();
    let deadline = started + policy.max_wait;
    let mut delay = policy.initial_delay.min(policy.max_delay);
    let mut number = 0usize;

    loop {
        number += 1;
        match attempt(number).await {
            Attempt::Ready(value) => return Some(value),
            Attempt::Stop(reason) => {
                if !reason.is_empty() {
                    eprintln!("[接管] 已停止等待自动接管: {reason}");
                }
                return None;
            }
            Attempt::Retry(reason) => {
                let remaining = deadline.saturating_duration_since(Instant::now());
                if remaining.is_zero() {
                    eprintln!(
                        "[接管] 自动接管在 {} 秒内未完成，已停止重试（最后一次: {reason}）。\
                         网络恢复后可在管理页手动接管。",
                        policy.max_wait.as_secs()
                    );
                    return None;
                }
                let wait = delay.min(remaining);
                eprintln!(
                    "[接管] 第 {number} 次自动接管未完成: {reason}；{} 毫秒后重试",
                    wait.as_millis()
                );
                tokio::time::sleep(wait).await;
                delay = delay.saturating_mul(2).min(policy.max_delay);
            }
        }
    }
}

/// 开机等待网络就绪并完成自动接管。
///
/// 首次立即尝试，之后在 `AUTO_TAKEOVER_MAX_WAIT` 内退避重试。每次尝试都会
/// 重新确认自动接管仍启用且 DNS 正在运行，避免用户关闭接管或停止解析后又被
/// 后台流程重新写入系统 DNS。
pub(crate) async fn run(
    runtime: Arc<AppRuntime>,
    scanner: Arc<dyn AdapterScanner>,
    manager: Arc<dyn DnsManager>,
) -> Option<usize> {
    with_backoff(RetryPolicy::default(), |_| {
        let runtime = Arc::clone(&runtime);
        let scanner = Arc::clone(&scanner);
        let manager = Arc::clone(&manager);
        async move {
            let auto_enabled = runtime.with_config(|config| config.takeover.auto_takeover_on_start);
            if !auto_enabled {
                return Attempt::Stop("用户已关闭开机自动接管".to_string());
            }
            if !runtime.is_dns_running() {
                return Attempt::Stop("本机解析服务未运行".to_string());
            }
            if manager.is_takeover_active() {
                return Attempt::Ready(manager.taken_over_adapters().len());
            }

            let adapters = match scanner.active_physical_adapters().await {
                Ok(adapters) => adapters,
                Err(error) => {
                    return Attempt::Retry(format!("枚举网卡失败: {error}"));
                }
            };
            if adapters.is_empty() {
                return Attempt::Retry("未检测到有效活动物理网卡".to_string());
            }

            match manager.takeover(&adapters).await {
                Ok(()) => {
                    println!("[接管] 已自动接管 {} 个网卡", adapters.len());
                    Attempt::Ready(adapters.len())
                }
                Err(error) => Attempt::Retry(format!("接管网卡失败: {error}")),
            }
        }
    })
    .await
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicUsize, Ordering};

    fn fast_policy() -> RetryPolicy {
        RetryPolicy {
            max_wait: Duration::from_secs(1),
            initial_delay: Duration::from_millis(1),
            max_delay: Duration::from_millis(2),
        }
    }

    #[tokio::test]
    async fn transient_failures_are_retried_until_ready() {
        let attempts = AtomicUsize::new(0);
        let result = with_backoff(fast_policy(), |_| {
            let attempt = attempts.fetch_add(1, Ordering::SeqCst) + 1;
            async move {
                if attempt < 3 {
                    Attempt::Retry(format!("第 {attempt} 次未就绪"))
                } else {
                    Attempt::Ready(attempt)
                }
            }
        })
        .await;

        assert_eq!(result, Some(3));
        assert_eq!(attempts.load(Ordering::SeqCst), 3);
    }

    #[tokio::test]
    async fn retry_stops_at_the_deadline() {
        let attempts = AtomicUsize::new(0);
        let policy = RetryPolicy {
            max_wait: Duration::from_millis(10),
            initial_delay: Duration::from_millis(1),
            max_delay: Duration::from_millis(2),
        };
        let result: Option<()> = with_backoff(policy, |_| {
            attempts.fetch_add(1, Ordering::SeqCst);
            async { Attempt::Retry("始终未就绪".to_string()) }
        })
        .await;

        assert!(result.is_none());
        assert!(attempts.load(Ordering::SeqCst) >= 2);
    }

    #[tokio::test]
    async fn stop_does_not_wait_for_another_attempt() {
        let attempts = AtomicUsize::new(0);
        let result: Option<()> = with_backoff(fast_policy(), |_| {
            attempts.fetch_add(1, Ordering::SeqCst);
            async { Attempt::Stop(String::new()) }
        })
        .await;

        assert!(result.is_none());
        assert_eq!(attempts.load(Ordering::SeqCst), 1);
    }
}
