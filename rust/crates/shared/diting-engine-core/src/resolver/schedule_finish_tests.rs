use super::*;

fn event(success: bool, error: &str) -> Event {
    Event {
        success,
        strategy: "smart_prediction",
        provider_count: 3,
        elapsed_ms: 17,
        selected_id: "选择的上游".repeat(8),
        selected_elapsed_ms: 13,
        winner_id: "winner-provider".repeat(8),
        winner_index: Some(2),
        winner_elapsed_ms: 11,
        fallback_used: true,
        fallback_success: success,
        error_message: error.to_string(),
    }
}

// 上一轮的映射与结束处理，保留所有字符串复制及错误返回行为。
fn original_finish(
    outcome: Outcome,
    winner: Option<Vec<u8>>,
) -> (Result<Vec<u8>, String>, Option<RaceEvent>) {
    match outcome {
        Outcome::Silent(message) => (Err(message), None),
        Outcome::Event(event) => {
            let race = RaceEvent {
                query_name: String::new(),
                query_type: 0,
                strategy: event.strategy.to_string(),
                provider_count: event.provider_count as i64,
                success: event.success,
                elapsed_ms: event.elapsed_ms,
                selected_provider_id: event.selected_id.clone(),
                selected_elapsed_ms: event.selected_elapsed_ms,
                winner_provider_id: event.winner_id.clone(),
                winner_elapsed_ms: event.winner_elapsed_ms,
                fallback_used: event.fallback_used,
                fallback_success: event.fallback_success,
                error_message: event.error_message.clone(),
            };
            if event.success {
                return match winner {
                    Some(response) => (Ok(response), Some(race)),
                    None => (Err("resolver winner has no answer".to_string()), Some(race)),
                };
            }
            if event.error_message.is_empty() {
                return (Ok(Vec::new()), Some(race));
            }
            (Err(event.error_message), Some(race))
        }
    }
}

#[test]
fn finishing_results_and_every_log_field_match_the_original() {
    for strategy in ["single", "primary_backup", "race", "smart_prediction"] {
        for success in [false, true] {
            for error in ["", "timed out", "上游拒绝查询"] {
                for winner in [None, Some(Vec::new()), Some(vec![0, 255, 17])] {
                    for winner_index in [None, Some(0), Some(2)] {
                        let mut event = event(success, error);
                        event.strategy = strategy;
                        event.winner_index = winner_index;
                        let outcome = Outcome::Event(event);
                        assert_eq!(
                            finish(outcome.clone(), winner.clone()),
                            original_finish(outcome, winner.clone())
                        );
                    }
                }
            }
        }
    }
    for error in [
        "",
        "no usable DNS provider",
        "resolver attempts ended without an answer",
    ] {
        let outcome = Outcome::Silent(error.to_string());
        assert_eq!(
            finish(outcome.clone(), None),
            original_finish(outcome, None)
        );
    }
}

#[test]
fn taking_outcome_moves_strings_into_the_final_log() {
    for success in [false, true] {
        let event = event(success, "upstream timed out");
        let selected = event.selected_id.as_ptr();
        let winner = event.winner_id.as_ptr();
        let error = event.error_message.as_ptr();
        let mut step = Step {
            launches: Vec::new(),
            hedge: Hedge::Disarm,
            grace: None,
            outcome: Some(Outcome::Event(event)),
        };
        let outcome = step.outcome.take().unwrap();
        assert!(step.outcome.is_none());
        let (result, race) = finish(outcome, Some(vec![1, 2, 3]));
        let mut race = race.unwrap();
        assert_eq!(race.selected_provider_id.as_ptr(), selected);
        assert_eq!(race.winner_provider_id.as_ptr(), winner);
        assert_eq!(race.error_message.as_ptr(), error);
        if success {
            assert_eq!(result.unwrap(), vec![1, 2, 3]);
        } else {
            let returned_error = result.unwrap_err();
            assert_eq!(returned_error, race.error_message);
            assert_ne!(returned_error.as_ptr(), race.error_message.as_ptr());
            race.error_message.clear();
            assert_eq!(returned_error, "upstream timed out", "错误与日志仍独立持有");
        }
    }
}

#[test]
fn a_silent_outcome_transfers_its_error_without_a_log() {
    let error = "no usable DNS provider".repeat(16);
    let ptr = error.as_ptr();
    let (result, race) = finish(Outcome::Silent(error), Some(vec![7, 8]));
    let returned_error = result.unwrap_err();
    assert_eq!(returned_error.as_ptr(), ptr);
    assert!(race.is_none());
}
