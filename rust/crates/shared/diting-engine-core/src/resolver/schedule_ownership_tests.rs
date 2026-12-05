use super::*;
use std::collections::VecDeque;

fn plan(strategy: Strategy, scenario: usize) -> PlanInput {
    PlanInput {
        strategy,
        providers: (0..3)
            .map(|index| PlanProvider {
                id: format!("provider-{index}"),
                encrypted: scenario.is_multiple_of(2) && index == 1,
                score_ns: (index + 1) * 10_000_000,
                hedge_delay_ns: 1_000_000,
                attempt_timeout_ns: 20_000_000,
                allow_attempt: true,
            })
            .collect(),
        race_max_parallel: (scenario % 3) as u32,
        query_budget_ns: 100_000_000,
        encrypted_window_ns: 5_000_000,
    }
}

// 原路径保存成功结果时复制字节，再借用原始 Result 通知调度器。
fn original_result(
    schedule: &mut Schedule,
    attempt: &Attempt,
    since_start_ns: i64,
) -> (Step, Option<Vec<u8>>) {
    let response = attempt.result.as_ref().ok().cloned();
    let step = schedule.result(
        attempt.provider,
        attempt.result.is_ok(),
        attempt.elapsed_ns,
        since_start_ns,
        false,
        attempt.result.as_ref().err().map(String::as_str),
    );
    (step, response)
}

#[test]
fn successful_attempt_and_finish_keep_the_original_buffer() {
    for length in [0, 1, 4096, 65535] {
        let mut schedule = Schedule::new(plan(Strategy::Single, 1)).unwrap();
        let step = schedule.start();
        let provider = step.launches[0].provider;
        let mut response = Vec::with_capacity(length + 7);
        response.resize(length, 91);
        let ptr = response.as_ptr();
        let capacity = response.capacity();
        let attempt = Attempt {
            provider,
            result: Ok(response),
            elapsed_ns: 2_000_000,
        };
        let (step, response) = attempt.schedule_result(&mut schedule, 3_000_000);
        let response = response.unwrap();
        assert_eq!(response.as_ptr(), ptr, "调度完成不复制成功应答");
        assert_eq!(response.capacity(), capacity);
        let (result, race) = finish(step.outcome.unwrap(), Some(response));
        let result = result.unwrap();
        assert_eq!(result.as_ptr(), ptr, "最终返回仍转移相同缓冲");
        assert_eq!(result.capacity(), capacity);
        assert_eq!(result, vec![91; length]);
        assert!(race.unwrap().success);
    }
}

fn selected_response(outcome: &Outcome, responses: &mut HashMap<u32, Vec<u8>>) -> Option<Vec<u8>> {
    match outcome {
        Outcome::Event(event) if event.success => event
            .winner_index
            .and_then(|index| responses.remove(&index)),
        _ => None,
    }
}

#[test]
fn all_strategies_keep_original_steps_errors_and_winner_bytes() {
    for strategy in [
        Strategy::Single,
        Strategy::PrimaryBackup,
        Strategy::ParallelRace,
        Strategy::SmartPrediction,
    ] {
        for scenario in 0..64 {
            let input = plan(strategy, scenario);
            let mut actual = Schedule::new(input.clone()).unwrap();
            let mut reference = Schedule::new(input).unwrap();
            let sequential = matches!(
                actual.strategy(),
                Strategy::Single | Strategy::PrimaryBackup
            );
            let mut step = actual.start();
            assert_eq!(step, reference.start());
            let mut pending = VecDeque::new();
            let mut responses = HashMap::new();
            let mut original_responses = HashMap::new();
            let mut grace_armed = false;
            let mut now_ns = 0;
            let mut rounds = 0;
            while step.outcome.is_none() {
                rounds += 1;
                assert!(rounds < 32, "调度必须结束：{strategy:?}/{scenario}");
                while let Some(launch) = step.launches.first().copied() {
                    pending.push_back(launch.provider);
                    if sequential {
                        break;
                    }
                    step = actual.launched(launch.provider, true);
                    assert_eq!(step, reference.launched(launch.provider, true));
                }
                let provider = if scenario.is_multiple_of(2) {
                    pending.pop_front()
                } else {
                    pending.pop_back()
                };
                if let Some(provider) = provider {
                    now_ns += 1_000_000;
                    let success = scenario & (1 << provider) != 0;
                    let result = if success {
                        let length = [0, 1, 512, 4096, 65535][(scenario + provider as usize) % 5];
                        Ok(vec![provider as u8; length])
                    } else {
                        Err(match scenario % 3 {
                            0 => String::new(),
                            1 => "upstream timed out".to_string(),
                            _ => "invalid upstream answer".repeat(16),
                        })
                    };
                    let ptr = result.as_ref().ok().map(Vec::as_ptr);
                    let attempt = Attempt {
                        provider,
                        result,
                        elapsed_ns: (i64::from(provider) + 1) * 2_000_000,
                    };
                    let (expected_step, expected_response) =
                        original_result(&mut reference, &attempt, now_ns);
                    let (next, response) = attempt.schedule_result(&mut actual, now_ns);
                    assert_eq!(next, expected_step);
                    assert_eq!(response, expected_response);
                    assert_eq!(response.as_ref().map(Vec::as_ptr), ptr);
                    if let Some(response) = response {
                        responses.insert(provider, response);
                    }
                    if let Some(response) = expected_response {
                        original_responses.insert(provider, response);
                    }
                    step = next;
                    grace_armed |= step.grace.is_some();
                } else if grace_armed {
                    now_ns += 10_000_000;
                    grace_armed = false;
                    step = actual.grace(now_ns);
                    assert_eq!(step, reference.grace(now_ns));
                } else {
                    step = actual.hedge();
                    assert_eq!(step, reference.hedge());
                }
            }
            let outcome = step.outcome.unwrap();
            let response = selected_response(&outcome, &mut responses);
            let original_response = selected_response(&outcome, &mut original_responses);
            assert_eq!(
                finish(outcome.clone(), response).0,
                finish(outcome, original_response).0
            );
        }
    }
}
