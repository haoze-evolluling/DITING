use diting_payload_core::{put_text_u32 as put_text, Reader};

use crate::schedule::{Event, Hedge, Launch, Outcome, PlanInput, Provider, Step, Strategy};

pub const LAYOUT_VERSION: u8 = 1;

const HEDGE_LEAVE: u8 = 0;
const HEDGE_ARM: u8 = 1;
const HEDGE_DISARM: u8 = 2;

const GRACE_NONE: u8 = 0;
const GRACE_ARM: u8 = 1;

const OUTCOME_EVENT: u8 = 0;
const OUTCOME_SILENT: u8 = 1;

pub fn decode_plan(payload: &[u8]) -> Option<PlanInput> {
    let mut reader = Reader::with_layout(payload, LAYOUT_VERSION)?;
    let strategy = Strategy::from_code(reader.u8()?)?;
    let count = reader.u32()? as usize;
    let mut providers = Vec::with_capacity(count.min(1024));
    for _ in 0..count {
        let id = reader.text_u32_lossy()?;
        let encrypted = reader.u8()? != 0;
        let allow_attempt = reader.u8()? != 0;
        let score_ns = reader.i64()?;
        let hedge_delay_ns = reader.i64()?;
        let attempt_timeout_ns = reader.i64()?;
        providers.push(Provider {
            id,
            encrypted,
            score_ns,
            hedge_delay_ns,
            attempt_timeout_ns,
            allow_attempt,
        });
    }
    let race_max_parallel = reader.u32()?;
    let query_budget_ns = reader.i64()?;
    let encrypted_window_ns = reader.i64()?;
    if !reader.at_end() {
        return None;
    }
    Some(PlanInput {
        strategy,
        providers,
        race_max_parallel,
        query_budget_ns,
        encrypted_window_ns,
    })
}

pub fn encode_step(step: &Step) -> Vec<u8> {
    let mut out = Vec::with_capacity(96);
    out.push(LAYOUT_VERSION);
    match step.hedge {
        Hedge::Leave => {
            out.push(HEDGE_LEAVE);
            out.extend_from_slice(&0i64.to_le_bytes());
        }
        Hedge::Arm(delay_ns) => {
            out.push(HEDGE_ARM);
            out.extend_from_slice(&delay_ns.to_le_bytes());
        }
        Hedge::Disarm => {
            out.push(HEDGE_DISARM);
            out.extend_from_slice(&0i64.to_le_bytes());
        }
    }
    match step.grace {
        Some(window_ns) => {
            out.push(GRACE_ARM);
            out.extend_from_slice(&window_ns.to_le_bytes());
        }
        None => {
            out.push(GRACE_NONE);
            out.extend_from_slice(&0i64.to_le_bytes());
        }
    }
    out.extend_from_slice(&(step.launches.len() as u32).to_le_bytes());
    for launch in &step.launches {
        put_launch(&mut out, launch);
    }
    match &step.outcome {
        None => out.push(0),
        Some(Outcome::Event(event)) => {
            out.push(1);
            out.push(OUTCOME_EVENT);
            put_event(&mut out, event);
        }
        Some(Outcome::Silent(message)) => {
            out.push(1);
            out.push(OUTCOME_SILENT);
            put_text(&mut out, message);
        }
    }
    out
}

fn put_launch(out: &mut Vec<u8>, launch: &Launch) {
    out.extend_from_slice(&launch.provider.to_le_bytes());
    out.extend_from_slice(&launch.timeout_ns.to_le_bytes());
}

fn put_event(out: &mut Vec<u8>, event: &Event) {
    out.push(u8::from(event.success));
    put_text(out, event.strategy);
    out.extend_from_slice(&(event.provider_count as u32).to_le_bytes());
    out.extend_from_slice(&event.elapsed_ms.to_le_bytes());
    put_text(out, &event.selected_id);
    out.extend_from_slice(&event.selected_elapsed_ms.to_le_bytes());
    put_text(out, &event.winner_id);
    out.extend_from_slice(
        &event
            .winner_index
            .map_or(-1i32, |index| index as i32)
            .to_le_bytes(),
    );
    out.extend_from_slice(&event.winner_elapsed_ms.to_le_bytes());
    out.push(u8::from(event.fallback_used));
    out.push(u8::from(event.fallback_success));
    put_text(out, &event.error_message);
}

#[cfg(test)]
mod tests;
