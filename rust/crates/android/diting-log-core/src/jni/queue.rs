use jni::objects::{JByteArray, JObject};
use jni::sys::{jboolean, jint, jlong};
use jni::EnvUnowned;

use super::{
    answer_bytes, free_handle, guarded, guarded_void, new_handle, queue_registry, resolve,
    with_bytes, with_handle,
};
use crate::api;
use crate::queue::Queue;

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueNew(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    settings_tag: jint,
) -> jlong {
    let settings = u8::try_from(settings_tag)
        .ok()
        .and_then(api::queue_settings);
    settings.map_or(0, |settings| {
        new_handle(queue_registry(), || Queue::new(settings))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueFree(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
) {
    free_handle(queue_registry(), handle);
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueSubmit<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    handle: jlong,
    packed: JByteArray<'local>,
    now_ms: jlong,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let answer = guarded(|| {
            with_bytes(env, &packed, |payload| {
                with_handle(queue_registry(), handle, |queue: &Queue| {
                    api::queue_submit(queue, payload, now_ms)
                })
            })?
        });
        Ok(answer_bytes(env, answer))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueSubmitMany<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    handle: jlong,
    packed: JByteArray<'local>,
    now_ms: jlong,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let answer = guarded(|| {
            with_bytes(env, &packed, |payload| {
                with_handle(queue_registry(), handle, |queue: &Queue| {
                    api::queue_submit_many(queue, payload, now_ms)
                })
            })?
        });
        Ok(answer_bytes(env, answer))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueTake<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    handle: jlong,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let answer = guarded(|| {
            with_handle(queue_registry(), handle, |queue: &Queue| {
                api::queue_take(queue)
            })
        });
        Ok(answer_bytes(env, answer))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueRequeue<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    handle: jlong,
    packed: JByteArray<'local>,
) -> jint {
    resolve(&mut env, |env| {
        let answer = guarded(|| {
            with_bytes(env, &packed, |payload| {
                with_handle(queue_registry(), handle, |queue: &Queue| {
                    api::queue_requeue(queue, payload)
                })
            })?
        });
        Ok(answer.map(|overflow| overflow as jint).unwrap_or(-1))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueBackoff(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
    now_ms: jlong,
) -> jlong {
    guarded(|| {
        with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.backoff(now_ms)
        })
    })
    .unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueResetBackoff(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
) {
    guarded_void(|| {
        let _ = with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.reset_backoff()
        });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueRetryWait(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
    now_ms: jlong,
) -> jlong {
    guarded(|| {
        with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.retry_wait_ms(now_ms)
        })
    })
    .unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueInBackoff(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
    now_ms: jlong,
) -> jboolean {
    matches!(
        guarded(|| {
            with_handle(queue_registry(), handle, |queue: &Queue| {
                queue.in_backoff(now_ms)
            })
        }),
        Some(true)
    )
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueMissingLatched(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
    now_ms: jlong,
) -> jboolean {
    matches!(
        guarded(|| {
            with_handle(queue_registry(), handle, |queue: &Queue| {
                queue.missing_latched(now_ms)
            })
        }),
        Some(true)
    )
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueLatchMissing(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
    now_ms: jlong,
) {
    guarded_void(|| {
        let _ = with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.latch_missing(now_ms)
        });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueMarkClosed(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
) {
    guarded_void(|| {
        let _ = with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.mark_closed()
        });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueIsClosed(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
) -> jboolean {
    matches!(
        guarded(|| with_handle(queue_registry(), handle, |queue: &Queue| queue.is_closed())),
        Some(true)
    )
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queueClose(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
) -> jint {
    guarded(|| {
        with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.close() as jint
        })
    })
    .unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_log_LogNative_queuePendingLen(
    _env: EnvUnowned<'_>,
    _this: JObject<'_>,
    handle: jlong,
) -> jint {
    guarded(|| {
        with_handle(queue_registry(), handle, |queue: &Queue| {
            queue.pending_len() as jint
        })
    })
    .unwrap_or(0)
}
