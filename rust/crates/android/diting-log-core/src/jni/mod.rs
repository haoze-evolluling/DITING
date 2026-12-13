use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Mutex, OnceLock, PoisonError};

use diting_ffi_core::HandleRegistry;
use jni::errors::{Error, LogErrorAndDefault};
use jni::objects::{JByteArray, JObject, JString};
use jni::sys::{jint, jlong};
use jni::{Env, EnvUnowned};

use crate::attr::Attr;
use crate::capture::Session;
use crate::health::Health;
use crate::queue::Queue;
use crate::row::LogMode;
use crate::runtime_event::Gate;
use crate::stats::Stats;
use crate::traffic::Traffic;

pub mod queue;
pub mod rows;
pub mod runtime;
pub mod state;

static QUEUES: OnceLock<HandleRegistry<Queue>> = OnceLock::new();
static STATS: OnceLock<HandleRegistry<Stats>> = OnceLock::new();
static TRAFFIC: OnceLock<HandleRegistry<Traffic>> = OnceLock::new();
static HEALTH: OnceLock<HandleRegistry<Health>> = OnceLock::new();
static ATTRS: OnceLock<HandleRegistry<Attr>> = OnceLock::new();
static SESSIONS: OnceLock<HandleRegistry<Session>> = OnceLock::new();
static GATES: OnceLock<HandleRegistry<Mutex<Gate>>> = OnceLock::new();

pub(super) fn queue_registry() -> &'static HandleRegistry<Queue> {
    QUEUES.get_or_init(HandleRegistry::new)
}

pub(super) fn stats_registry() -> &'static HandleRegistry<Stats> {
    STATS.get_or_init(HandleRegistry::new)
}

pub(super) fn traffic_registry() -> &'static HandleRegistry<Traffic> {
    TRAFFIC.get_or_init(HandleRegistry::new)
}

pub(super) fn health_registry() -> &'static HandleRegistry<Health> {
    HEALTH.get_or_init(HandleRegistry::new)
}

pub(super) fn attr_registry() -> &'static HandleRegistry<Attr> {
    ATTRS.get_or_init(HandleRegistry::new)
}

pub(super) fn session_registry() -> &'static HandleRegistry<Session> {
    SESSIONS.get_or_init(HandleRegistry::new)
}

pub(super) fn gate_registry() -> &'static HandleRegistry<Mutex<Gate>> {
    GATES.get_or_init(HandleRegistry::new)
}

pub(super) fn new_handle<T>(registry: &HandleRegistry<T>, create: impl FnOnce() -> T) -> jlong {
    guarded(|| Some(registry.insert(create()) as jlong)).unwrap_or(0)
}

pub(super) fn with_handle<T, R>(
    registry: &HandleRegistry<T>,
    handle: jlong,
    run: impl FnOnce(&T) -> R,
) -> Option<R> {
    let object = registry.get(u64::try_from(handle).ok()?)?;
    Some(run(&object))
}

pub(super) fn with_locked_handle<T, R>(
    registry: &HandleRegistry<Mutex<T>>,
    handle: jlong,
    run: impl FnOnce(&mut T) -> R,
) -> Option<R> {
    let object = registry.get(u64::try_from(handle).ok()?)?;
    let mut object = object.lock().unwrap_or_else(PoisonError::into_inner);
    Some(run(&mut object))
}

pub(super) fn free_handle<T>(registry: &HandleRegistry<T>, handle: jlong) {
    let Some(handle) = u64::try_from(handle).ok() else {
        return;
    };
    guarded_void(|| drop(registry.remove(handle)));
}

pub(super) fn resolve<'local, T: Default>(
    env: &mut EnvUnowned<'local>,
    run: impl FnOnce(&mut Env<'local>) -> Result<T, Error>,
) -> T {
    env.with_env(run).resolve::<LogErrorAndDefault>()
}

pub(super) fn with_bytes<R>(
    env: &Env<'_>,
    packed: &JByteArray<'_>,
    run: impl FnOnce(&[u8]) -> Option<R>,
) -> Option<R> {
    let payload = env.convert_byte_array(packed).ok()?;
    run(&payload)
}

pub(super) fn answer_bytes<'local>(
    env: &mut Env<'local>,
    value: Option<Vec<u8>>,
) -> JObject<'local> {
    match value.and_then(|bytes| env.byte_array_from_slice(&bytes).ok()) {
        Some(array) => JObject::from(array),
        None => JObject::null(),
    }
}

pub(super) fn mode_from_tag(tag: jint) -> Option<LogMode> {
    LogMode::from_tag(u8::try_from(tag).ok()?)
}

pub(super) fn read_text(env: &mut Env<'_>, value: &JString<'_>) -> Option<String> {
    value.try_to_string(env).ok()
}

pub(super) fn guarded<T>(value: impl FnOnce() -> Option<T>) -> Option<T> {
    catch_unwind(AssertUnwindSafe(value)).ok().flatten()
}

pub(super) fn guarded_void(run: impl FnOnce()) {
    let _ = catch_unwind(AssertUnwindSafe(run));
}

#[cfg(test)]
mod tests {
    use std::sync::Mutex;

    use super::{
        free_handle, gate_registry, new_handle, queue_registry, with_handle, with_locked_handle,
    };
    use crate::api::queue_settings;
    use crate::queue::Queue;
    use crate::runtime_event::{Gate, Level};

    fn queue() -> Queue {
        Queue::new(queue_settings(0).expect("log-table settings exist"))
    }

    fn pending(handle: i64) -> Option<u32> {
        with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.pending_len()
        })
    }

    #[test]
    fn a_registered_handle_resolves_the_object() {
        let handle = new_handle(queue_registry(), queue);
        assert_ne!(handle, 0);
        assert_eq!(pending(handle), Some(0));
        free_handle(queue_registry(), handle);
    }

    #[test]
    fn freed_forged_and_reserved_handles_do_not_resolve() {
        let handle = new_handle(queue_registry(), queue);
        free_handle(queue_registry(), handle);
        assert!(pending(handle).is_none());
        free_handle(queue_registry(), handle);
        for forged in [0, -1, i64::MIN, i64::MAX] {
            assert!(pending(forged).is_none());
        }
    }

    #[test]
    fn a_locked_handle_mutates_the_registered_gate() {
        let handle = new_handle(gate_registry(), || Mutex::new(Gate::new(Level::Error, 0)));
        with_locked_handle(gate_registry(), handle, |gate: &mut Gate| {
            gate.set_min_level(Level::Debug);
        });
        assert_eq!(
            with_locked_handle(gate_registry(), handle, |gate: &mut Gate| gate.min_level()),
            Some(Level::Debug)
        );
        free_handle(gate_registry(), handle);
        assert!(
            with_locked_handle(gate_registry(), handle, |gate: &mut Gate| gate.min_level())
                .is_none()
        );
    }
}
