use std::sync::Arc;

use async_trait::async_trait;

use crate::context::DnsContext;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum StageResult {
    Continue,
    Stop,
    Fail(String),
}

#[async_trait]
pub trait Stage: Send + Sync {
    fn name(&self) -> &'static str;
    async fn before(&self, ctx: &mut DnsContext) -> StageResult;
    async fn after(&self, _ctx: &mut DnsContext) {}
}

pub struct Pipeline {
    stages: Vec<Arc<dyn Stage>>,
}

impl Pipeline {
    pub fn new(stages: Vec<Arc<dyn Stage>>) -> Self {
        Self { stages }
    }

    pub fn stage_names(&self) -> Vec<&'static str> {
        self.stages.iter().map(|stage| stage.name()).collect()
    }

    pub async fn execute(&self, ctx: &mut DnsContext) {
        // Entered stages are always a prefix of this immutable list. Keep only its length:
        // the borrowed pipeline already keeps every stage alive across the async calls.
        let mut entered = 0;
        for stage in &self.stages {
            entered += 1;
            match stage.before(ctx).await {
                StageResult::Continue => continue,
                StageResult::Stop => break,
                StageResult::Fail(error) => {
                    ctx.error = Some(error);
                    break;
                }
            }
        }
        for stage in self.stages[..entered].iter().rev() {
            stage.after(ctx).await;
        }
        if ctx.response.is_none() {
            ctx.fail_servfail();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Mutex;

    struct Recorder {
        name: &'static str,
        log: Arc<Mutex<Vec<String>>>,
        result: StageResult,
    }

    #[async_trait]
    impl Stage for Recorder {
        fn name(&self) -> &'static str {
            self.name
        }

        async fn before(&self, _ctx: &mut DnsContext) -> StageResult {
            self.log
                .lock()
                .unwrap()
                .push(format!("{}:before", self.name));
            self.result.clone()
        }

        async fn after(&self, _ctx: &mut DnsContext) {
            self.log
                .lock()
                .unwrap()
                .push(format!("{}:after", self.name));
        }
    }

    fn context() -> DnsContext {
        let query = diting_dns_wire::build::MessageBuilder::query("example.com", 1, 1)
            .finish()
            .unwrap();
        DnsContext::new(query, None, crate::context::Transport::Udp).unwrap()
    }

    #[tokio::test]
    async fn postludes_run_in_reverse_and_stopping_stage_gets_one() {
        let log = Arc::new(Mutex::new(Vec::new()));
        let pipeline = Pipeline::new(vec![
            Arc::new(Recorder {
                name: "a",
                log: log.clone(),
                result: StageResult::Continue,
            }),
            Arc::new(Recorder {
                name: "b",
                log: log.clone(),
                result: StageResult::Stop,
            }),
            Arc::new(Recorder {
                name: "c",
                log: log.clone(),
                result: StageResult::Continue,
            }),
        ]);
        let mut ctx = context();
        pipeline.execute(&mut ctx).await;
        assert_eq!(
            *log.lock().unwrap(),
            vec!["a:before", "b:before", "b:after", "a:after"]
        );
        assert!(ctx.response.is_some());
    }

    #[tokio::test]
    async fn continuing_stages_all_receive_reverse_postludes() {
        let log = Arc::new(Mutex::new(Vec::new()));
        let pipeline = Pipeline::new(
            ["a", "b", "c"]
                .into_iter()
                .map(|name| {
                    Arc::new(Recorder {
                        name,
                        log: log.clone(),
                        result: StageResult::Continue,
                    }) as Arc<dyn Stage>
                })
                .collect(),
        );
        let mut ctx = context();
        pipeline.execute(&mut ctx).await;
        assert_eq!(
            *log.lock().unwrap(),
            ["a:before", "b:before", "c:before", "c:after", "b:after", "a:after",]
        );
        assert!(ctx.error.is_none());
        assert_eq!(
            diting_dns_wire::parse_header(ctx.response.as_ref().unwrap())
                .unwrap()
                .flags
                & 15,
            2
        );
    }

    #[tokio::test]
    async fn a_failed_stage_gets_its_postlude_and_preserves_the_error() {
        let log = Arc::new(Mutex::new(Vec::new()));
        let pipeline = Pipeline::new(vec![
            Arc::new(Recorder {
                name: "a",
                log: log.clone(),
                result: StageResult::Continue,
            }),
            Arc::new(Recorder {
                name: "b",
                log: log.clone(),
                result: StageResult::Fail("upstream failed".into()),
            }),
            Arc::new(Recorder {
                name: "c",
                log: log.clone(),
                result: StageResult::Continue,
            }),
        ]);
        let mut ctx = context();
        pipeline.execute(&mut ctx).await;
        assert_eq!(
            *log.lock().unwrap(),
            ["a:before", "b:before", "b:after", "a:after"]
        );
        assert_eq!(ctx.error.as_deref(), Some("upstream failed"));
        assert!(ctx.response.is_some());
    }

    #[tokio::test]
    async fn an_empty_pipeline_still_produces_servfail() {
        let mut ctx = context();
        Pipeline::new(Vec::new()).execute(&mut ctx).await;
        assert_eq!(
            diting_dns_wire::parse_header(ctx.response.as_ref().unwrap())
                .unwrap()
                .flags
                & 15,
            2
        );
    }

    struct OwnershipProbe {
        own: std::sync::Weak<Self>,
    }

    #[async_trait]
    impl Stage for OwnershipProbe {
        fn name(&self) -> &'static str {
            "ownership-probe"
        }

        async fn before(&self, _ctx: &mut DnsContext) -> StageResult {
            tokio::task::yield_now().await;
            assert_eq!(
                self.own.strong_count(),
                2,
                "execution must not clone stage Arcs"
            );
            StageResult::Continue
        }

        async fn after(&self, ctx: &mut DnsContext) {
            tokio::task::yield_now().await;
            assert_eq!(self.own.strong_count(), 2);
            ctx.reply_with_rcode(0);
        }
    }

    #[tokio::test]
    async fn concurrent_execution_borrows_stages_and_keeps_postlude_responses() {
        let probe = Arc::new_cyclic(|own| OwnershipProbe { own: own.clone() });
        let pipeline = Arc::new(Pipeline::new(vec![probe.clone()]));
        let mut tasks = Vec::new();
        for _ in 0..8 {
            let pipeline = pipeline.clone();
            tasks.push(tokio::spawn(async move {
                let mut ctx = context();
                pipeline.execute(&mut ctx).await;
                assert_eq!(
                    diting_dns_wire::parse_header(ctx.response.as_ref().unwrap())
                        .unwrap()
                        .flags
                        & 15,
                    0
                );
            }));
        }
        for task in tasks {
            task.await.unwrap();
        }
    }
}
