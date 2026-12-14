use std::collections::HashMap;
use std::sync::{Arc, Mutex};

use diting_dns_wire::question_key;
use tokio::sync::Notify;

use crate::engine::Engine;

type FlightResult = Option<Result<(Vec<u8>, String), String>>;

struct FlightState {
    result: Mutex<FlightResult>,
    notify: Notify,
}

#[derive(Clone)]
pub struct Flight {
    state: Arc<FlightState>,
}

#[cfg(test)]
#[path = "flight_tests.rs"]
mod tests;

impl Flight {
    fn new() -> Self {
        Self {
            state: Arc::new(FlightState {
                result: Mutex::new(None),
                notify: Notify::new(),
            }),
        }
    }

    fn finish(&self, result: Result<(Vec<u8>, String), String>) {
        if let Ok(mut slot) = self.state.result.lock() {
            *slot = Some(result);
        }
        self.state.notify.notify_waiters();
    }

    async fn wait(&self) -> Result<(Vec<u8>, String), String> {
        loop {
            let notified = self.state.notify.notified();
            tokio::pin!(notified);
            notified.as_mut().enable();
            if let Ok(slot) = self.state.result.lock() {
                if let Some(result) = slot.as_ref() {
                    return result.clone();
                }
            }
            notified.await;
        }
    }
}

pub async fn resolve(
    engine: &Arc<Engine>,
    query: &[u8],
) -> Result<(Vec<u8>, bool, String), String> {
    let Some(key) = question_key(query).map(|key| key.key) else {
        return run_resolver(engine, query)
            .await
            .map(|(response, provider)| (response, false, provider));
    };

    let (flight, leader) = engine.flight(&key);

    if !leader {
        let result = flight.wait().await;
        return result.map(|(response, provider)| (response, true, provider));
    }

    let mut leader = LeaderGuard {
        flight,
        engine,
        key,
        finished: false,
    };
    let result = run_resolver(engine, query).await;
    if let Ok((response, _)) = &result {
        engine.cache().put(query, response);
    }
    leader.flight.finish(result.clone());
    engine.finish_flight(&leader.key);
    leader.finished = true;
    result.map(|(response, provider)| (response, false, provider))
}

struct LeaderGuard<'a> {
    flight: Flight,
    engine: &'a Engine,
    key: Vec<u8>,
    finished: bool,
}

impl Drop for LeaderGuard<'_> {
    fn drop(&mut self) {
        if self.finished {
            return;
        }
        self.flight.finish(Err("resolution cancelled".to_string()));
        self.engine.finish_flight(&self.key);
    }
}

async fn run_resolver(engine: &Arc<Engine>, query: &[u8]) -> Result<(Vec<u8>, String), String> {
    let resolver = engine.resolver();
    let (result, race) = resolver.resolve(query).await;
    let provider = race
        .as_ref()
        .map(|event| {
            if event.selected_provider_id.is_empty() {
                event.winner_provider_id.clone()
            } else {
                event.selected_provider_id.clone()
            }
        })
        .unwrap_or_default();
    if let Some(mut event) = race {
        let info = diting_dns_core::message::query_info(query);
        event.query_name = info.name;
        event.query_type = info.qtype;
        engine.logs().race(event);
    }
    result.map(|response| (response, provider))
}

impl Engine {
    pub(crate) fn flight(&self, key: &[u8]) -> (Flight, bool) {
        let mut flights: std::sync::MutexGuard<'_, HashMap<Vec<u8>, Flight>> = self
            .flights()
            .lock()
            .unwrap_or_else(|error| error.into_inner());
        match flights.get(key) {
            Some(flight) => (flight.clone(), false),
            None => {
                let flight = Flight::new();
                flights.insert(key.to_vec(), flight.clone());
                (flight, true)
            }
        }
    }

    pub(crate) fn finish_flight(&self, key: &[u8]) {
        let mut flights = self
            .flights()
            .lock()
            .unwrap_or_else(|error| error.into_inner());
        flights.remove(key);
    }
}
