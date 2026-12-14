use jni::errors::{Error, LogErrorAndDefault};
use jni::objects::{JObject, JString};
use jni::sys::jboolean;
use jni::{Env, EnvUnowned};

use crate::route::route_plan;
use crate::start::start_defaults;

fn resolve<'local, T: Default>(
    env: &mut EnvUnowned<'local>,
    run: impl FnOnce(&mut Env<'local>) -> Result<T, Error>,
) -> T {
    env.with_env(run).resolve::<LogErrorAndDefault>()
}

fn read(env: &mut Env<'_>, value: &JString<'_>) -> Option<String> {
    value.try_to_string(env).ok()
}

fn answer_string<'local>(env: &mut Env<'local>, value: String) -> JObject<'local> {
    match env.new_string(value) {
        Ok(text) => JObject::from(text),
        Err(_) => JObject::null(),
    }
}

fn split_list(value: &str) -> Vec<String> {
    value.split('\n').map(str::to_owned).collect()
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_vpn_VpnPlanNative_routePlan<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    tunnel_ipv6: jboolean,
    route_address: JString<'local>,
    route_exclude_address: JString<'local>,
    bypass_private: jboolean,
    clat: jboolean,
    excluded: JString<'local>,
    self_package: JString<'local>,
    proxy_package: JString<'local>,
    dns_only: jboolean,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let (
            Some(route_address),
            Some(route_exclude_address),
            Some(excluded),
            Some(self_package),
            Some(proxy_package),
        ) = (
            read(env, &route_address),
            read(env, &route_exclude_address),
            read(env, &excluded),
            read(env, &self_package),
            read(env, &proxy_package),
        )
        else {
            return Ok(JObject::null());
        };
        let plan = route_plan(
            tunnel_ipv6,
            &split_list(&route_address),
            &split_list(&route_exclude_address),
            bypass_private,
            clat,
            dns_only,
            &split_list(&excluded),
            &self_package,
            &proxy_package,
        );
        Ok(answer_string(env, plan.to_string()))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_vpn_VpnPlanNative_startDefaults<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        Ok(answer_string(env, start_defaults().to_string()))
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::route::route_plan;

    #[test]
    fn route_plan_returns_the_planner_output() {
        let plan = route_plan(false, &[], &[], false, false, false, &[], "a", "b");
        assert_eq!(plan["enableIpv6"], false);
    }

    #[test]
    fn defaults_have_the_restore_fields() {
        let defaults = start_defaults();
        assert_eq!(defaults["ipv6Mode"], "ipv4");
        assert!(defaults["outboundProxy"]
            .as_str()
            .unwrap()
            .contains("SOCKS5"));
    }
}

mod watchdog_jni {
    use std::panic::{catch_unwind, AssertUnwindSafe};
    use std::sync::{Mutex, OnceLock};

    use diting_ffi_core::{free_handle, with_locked_handle, HandleRegistry};
    use jni::objects::{JObject, JString};
    use jni::sys::{jboolean, jbyteArray, jint, jlong};
    use jni::EnvUnowned;

    use super::{read, resolve};
    use crate::watchdog::{reclaim_allowed, reconnect_decision, should_follow, Watchdog};

    static WATCHDOGS: OnceLock<HandleRegistry<Mutex<Watchdog>>> = OnceLock::new();

    fn watchdog_registry() -> &'static HandleRegistry<Mutex<Watchdog>> {
        WATCHDOGS.get_or_init(HandleRegistry::new)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_newHandle<'local>(
        _env: EnvUnowned<'local>,
        _this: JObject<'local>,
    ) -> jlong {
        catch_unwind(AssertUnwindSafe(|| {
            watchdog_registry().insert(Mutex::new(Watchdog::new())) as jlong
        }))
        .unwrap_or(0)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_free<'local>(
        _env: EnvUnowned<'local>,
        _this: JObject<'local>,
        handle: jlong,
    ) {
        let _ = catch_unwind(AssertUnwindSafe(|| {
            free_handle(watchdog_registry(), handle);
        }));
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_start<'local>(
        _env: EnvUnowned<'local>,
        _this: JObject<'local>,
        handle: jlong,
        now_ms: jlong,
    ) -> jlong {
        catch_unwind(AssertUnwindSafe(|| {
            with_locked_handle(watchdog_registry(), handle, |watchdog| {
                watchdog.start(now_ms)
            })
            .unwrap_or(-1)
        }))
        .unwrap_or(-1)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_evaluate<'local>(
        mut env: EnvUnowned<'local>,
        _this: JObject<'local>,
        handle: jlong,
        now_ms: jlong,
        occupied: jboolean,
    ) -> jbyteArray {
        let mut array = std::ptr::null_mut();
        resolve(&mut env, |env| {
            let step = with_locked_handle(watchdog_registry(), handle, |watchdog| {
                watchdog.evaluate(now_ms, occupied)
            });
            let Some(step) = step else {
                return Ok(());
            };
            let mut bytes = Vec::with_capacity(9);
            bytes.push(step.event as u8);
            bytes.extend_from_slice(&step.next_delay_ms.to_be_bytes());
            if let Ok(created) = env.byte_array_from_slice(&bytes) {
                array = created.into_raw();
            }
            Ok(())
        });
        array
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_stop<'local>(
        _env: EnvUnowned<'local>,
        _this: JObject<'local>,
        handle: jlong,
    ) {
        let _ = catch_unwind(AssertUnwindSafe(|| {
            let _ = with_locked_handle(watchdog_registry(), handle, |watchdog| watchdog.stop());
        }));
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_shouldFollow<'local>(
        mut env: EnvUnowned<'local>,
        _this: JObject<'local>,
        enabled: jboolean,
        current_mode: JString<'local>,
        expected_mode: JString<'local>,
        has_intent: jboolean,
    ) -> jboolean {
        resolve(&mut env, |env| {
            let (Some(current_mode), Some(expected_mode)) =
                (read(env, &current_mode), read(env, &expected_mode))
            else {
                return Ok(false);
            };
            Ok(should_follow(
                enabled,
                &current_mode,
                &expected_mode,
                has_intent,
            ))
        })
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_reclaimAllowed<
        'local,
    >(
        mut env: EnvUnowned<'local>,
        _this: JObject<'local>,
        enabled: jboolean,
        current_mode: JString<'local>,
        expected_mode: JString<'local>,
    ) -> jboolean {
        resolve(&mut env, |env| {
            let (Some(current_mode), Some(expected_mode)) =
                (read(env, &current_mode), read(env, &expected_mode))
            else {
                return Ok(false);
            };
            Ok(reclaim_allowed(enabled, &current_mode, &expected_mode))
        })
    }

    #[no_mangle]
    pub extern "system" fn Java_com_haoze_diting_watchdog_VpnWatchdogNative_reconnectDecision<
        'local,
    >(
        mut env: EnvUnowned<'local>,
        _this: JObject<'local>,
        enabled: jboolean,
        current_mode: JString<'local>,
        expected_mode: JString<'local>,
        consent_missing: jboolean,
        has_intent: jboolean,
    ) -> jint {
        resolve(&mut env, |env| {
            let (Some(current_mode), Some(expected_mode)) =
                (read(env, &current_mode), read(env, &expected_mode))
            else {
                return Ok(-1);
            };
            Ok(reconnect_decision(
                enabled,
                &current_mode,
                &expected_mode,
                consent_missing,
                has_intent,
            )
            .code())
        })
    }

    #[cfg(test)]
    mod tests {
        use super::*;
        use crate::watchdog::GRACE_MS;

        #[test]
        fn a_registered_watchdog_resolves_until_freed() {
            let handle = watchdog_registry().insert(Mutex::new(Watchdog::new())) as jlong;
            assert_ne!(handle, 0);
            assert_eq!(
                with_locked_handle(watchdog_registry(), handle, |watchdog| watchdog
                    .start(1_000)),
                Some(GRACE_MS)
            );
            free_handle(watchdog_registry(), handle);
            assert!(
                with_locked_handle(watchdog_registry(), handle, |watchdog| watchdog
                    .start(1_000))
                .is_none()
            );
            free_handle(watchdog_registry(), handle);
        }

        #[test]
        fn forged_and_reserved_handles_do_not_resolve() {
            for forged in [0, -1, i64::MIN, i64::MAX] {
                assert!(
                    with_locked_handle(watchdog_registry(), forged, |watchdog| watchdog
                        .evaluate(0, false))
                    .is_none()
                );
                free_handle(watchdog_registry(), forged);
            }
        }
    }
}
