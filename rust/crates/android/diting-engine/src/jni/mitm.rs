use std::collections::BTreeMap;

use jni::objects::{JObject, JString};
use jni::sys::{jboolean, jlong};
use jni::EnvUnowned;
use serde_json::json;

use super::{answer, resolve, text, with_engine};
use crate::jni::adapters::JniHttpLog;
use crate::mitm::limits::MemoryPressure;

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeStartStackMitm<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    cert_dir: JString<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let cert_dir = text(env, &cert_dir);
        let pem = with_engine(env, handle, String::new(), |engine| {
            let (pem, messages) = engine
                .mitm_state()
                .start(&cert_dir, &engine.upstream_trust());
            for message in messages {
                engine.log_error(&message);
            }
            pem
        });
        Ok(answer(env, Some(pem)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeStopStackMitm<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
) {
    resolve(&mut env, |env| {
        with_engine(env, handle, (), |engine| engine.mitm_state().stop());
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeIsMitmActive<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
) -> jboolean {
    resolve(&mut env, |env| {
        Ok(with_engine(env, handle, false, |engine| {
            engine.mitm_state().active()
        }))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeGetMitmCaCert<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    cert_dir: JString<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let cert_dir = text(env, &cert_dir);
        let pem = with_engine(env, handle, String::new(), |engine| {
            match engine.mitm_state().session() {
                Some(mitm) => mitm.ca_pem(),
                None => crate::mitm::ca_pem_from(&cert_dir),
            }
        });
        Ok(answer(env, Some(pem)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetMitmAllowedUids<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    csv: JString<'local>,
) {
    resolve(&mut env, |env| {
        let csv = text(env, &csv);
        with_engine(env, handle, (), |engine| {
            let Some(mitm) = engine.mitm_state().session() else {
                engine.log_error("MITM: SetAllowedUIDs called but stack MITM is not active");
                return;
            };
            let count = mitm.filter().set_allowed_uids_csv(&csv);
            engine.log_error(&format!("MITM Filter: updated allowed UIDs ({count} apps)"));
        });
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetHttpsBypassRules<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    content: JString<'local>,
) {
    resolve(&mut env, |env| {
        let content = text(env, &content);
        with_engine(env, handle, (), |engine| {
            let Some(mitm) = engine.mitm_state().session() else {
                engine.log_error("SetHttpsBypassRules: stack MITM not active");
                return;
            };
            let count = mitm.filter().set_bypass_rules(&content);
            engine.log_error(&format!("MITM Filter: loaded {count} HTTPS bypass rules"));
        });
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetExtraPassthroughSuffixes<
    'local,
>(
    env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    content: JString<'local>,
) {
    Java_com_haoze_diting_engine_Engine_nativeSetHttpsBypassRules(env, _class, handle, content);
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeClearMitmBlacklist<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
) {
    resolve(&mut env, |env| {
        with_engine(env, handle, (), |engine| {
            if let Some(mitm) = engine.mitm_state().session() {
                mitm.filter().clear_blacklist();
                engine.log_error("MITM Filter: cleared auto-blacklist");
            }
        });
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetCosmeticRules<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    payload: JString<'local>,
) {
    resolve(&mut env, |env| {
        let payload = text(env, &payload);
        with_engine(env, handle, (), |engine| {
            let bytes = payload.len();
            engine.mitm_state().settings().set_cosmetic_rules(&payload);
            engine.log_error(&format!("Cosmetic rules updated: {bytes} bytes"));
        });
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetRequestRules<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    payload: JString<'local>,
) {
    resolve(&mut env, |env| {
        let payload = text(env, &payload);
        with_engine(env, handle, (), |engine| {
            if let Err(error) = engine.mitm_state().settings().set_request_rules(&payload) {
                engine.log_error(&error);
            }
        });
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetScriptletRules<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    payload: JString<'local>,
) {
    resolve(&mut env, |env| {
        let payload = text(env, &payload);
        with_engine(env, handle, (), |engine| {
            if let Err(error) = engine.mitm_state().settings().set_scriptlet_rules(&payload) {
                engine.log_error(&error);
            }
        });
        Ok(())
    });
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetRemoveParamRules<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    payload: JString<'local>,
) {
    resolve(&mut env, |env| {
        let payload = text(env, &payload);
        with_engine(env, handle, (), |engine| {
            if let Err(error) = engine
                .mitm_state()
                .settings()
                .set_remove_param_rules(&payload)
            {
                engine.log_error(&error);
            }
        });
        Ok(())
    });
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetIpRules<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    payload: JString<'local>,
) {
    resolve(&mut env, |env| {
        let payload = text(env, &payload);
        with_engine(env, handle, (), |engine| {
            if let Err(error) = engine.set_ip_rules(&payload) {
                engine.log_error(&error);
            }
        });
        Ok(())
    });
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetHttpLogCallback<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    callback: JObject<'local>,
) {
    resolve(&mut env, |env| {
        let Some(instance) = super::lookup_checked(env, handle) else {
            return Ok(());
        };
        if callback.is_null() {
            instance.engine.mitm_state().settings().set_http_log(None);
            return Ok(());
        }
        match JniHttpLog::new(env, &callback) {
            Ok(sink) => instance
                .engine
                .mitm_state()
                .settings()
                .set_http_log(Some(std::sync::Arc::new(sink))),
            Err(_) => {
                let _ = env.throw_new(
                    jni::jni_str!("java/lang/IllegalStateException"),
                    jni::jni_str!("setHttpLogCallback: the callback could not be captured"),
                );
            }
        }
        Ok(())
    })
}

fn host_list_json(accepted: usize, errors: &[String], error: Option<&str>) -> String {
    json!({
        "accepted": accepted,
        "errors": errors,
        "error": error,
    })
    .to_string()
}

struct DiagnosticsSnapshot {
    stats: [u64; 5],
    failure_reasons: BTreeMap<String, u64>,
    blacklist_reasons: BTreeMap<String, u64>,
    outcomes: BTreeMap<String, u64>,
    active_sessions: usize,
    blacklist_count: usize,
}

fn diagnostics_json(snapshot: Option<DiagnosticsSnapshot>) -> String {
    let Some(snapshot) = snapshot else {
        return json!({ "active": false }).to_string();
    };
    json!({
        "active": true,
        "stats": {
            "interceptionChecks": snapshot.stats[0],
            "intercepted": snapshot.stats[1],
            "bypassed": snapshot.stats[2],
            "blacklistHits": snapshot.stats[3],
            "failures": snapshot.stats[4],
        },
        "failureReasons": snapshot.failure_reasons,
        "blacklistReasons": snapshot.blacklist_reasons,
        "outcomes": snapshot.outcomes,
        "activeSessions": snapshot.active_sessions,
        "blacklistCount": snapshot.blacklist_count,
    })
    .to_string()
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetMitmHostList<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    content: JString<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let content = text(env, &content);
        let default = host_list_json(0, &[], Some("engine released"));
        let document = with_engine(env, handle, default, |engine| {
            match engine.mitm_state().set_host_list_detailed(&content) {
                Ok(update) => {
                    if !update.errors.is_empty() {
                        engine.log_error(&format!(
                            "MITM Filter: host scope rejected {} entries: {}",
                            update.errors.len(),
                            update.errors.join("; ")
                        ));
                    }
                    engine.log_error(&format!(
                        "MITM Filter: loaded {} host scope rules",
                        update.accepted
                    ));
                    host_list_json(update.accepted, &update.errors, None)
                }
                Err(error) => {
                    engine.log_error(&format!("SetMitmHostList: {error}"));
                    host_list_json(0, &[], Some(&error))
                }
            }
        });
        Ok(answer(env, Some(document)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetMitmLimits<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    payload: JString<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let payload = text(env, &payload);
        let error =
            with_engine(
                env,
                handle,
                Some("engine released".to_string()),
                |engine| match engine.mitm_state().set_limits_json(&payload) {
                    Ok(()) => {
                        engine.log_error("MITM Limits: updated");
                        Some(String::new())
                    }
                    Err(error) => {
                        engine.log_error(&format!("SetMitmLimits: {error}"));
                        Some(error)
                    }
                },
            );
        Ok(answer(env, Some(error.unwrap_or_default())))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeSetMitmMemoryPressure<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
    pressure: JString<'local>,
) {
    resolve(&mut env, |env| {
        let pressure = text(env, &pressure);
        with_engine(env, handle, (), |engine| {
            match MemoryPressure::parse(&pressure) {
                Ok(level) => {
                    engine.mitm_state().set_memory_pressure(level);
                    engine.log_error(&format!("MITM: memory pressure set to {}", level.name()));
                }
                Err(error) => {
                    engine.log_error(&format!("SetMitmMemoryPressure: {error}"));
                }
            }
        });
        Ok(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeGetMitmDiagnostics<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let default = diagnostics_json(None);
        let document = with_engine(env, handle, default, |engine| {
            let snapshot = engine.mitm_state().session().map(|mitm| {
                let diagnostics = mitm.diagnostics();
                let stats = diagnostics.stats;
                DiagnosticsSnapshot {
                    stats: [
                        stats.interception_checks,
                        stats.intercepted,
                        stats.bypassed,
                        stats.blacklist_hits,
                        stats.failures,
                    ],
                    failure_reasons: diagnostics.failure_reasons,
                    blacklist_reasons: diagnostics.blacklist_reasons,
                    outcomes: diagnostics.outcomes,
                    active_sessions: mitm.active_sessions(),
                    blacklist_count: mitm.filter().blacklist_count(crate::mitm::now_ms()),
                }
            });
            diagnostics_json(snapshot)
        });
        Ok(answer(env, Some(document)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_engine_Engine_nativeMitmBlacklistCount<'local>(
    mut env: EnvUnowned<'local>,
    _class: JObject<'local>,
    handle: jlong,
) -> jlong {
    resolve(&mut env, |env| {
        Ok(with_engine(env, handle, 0, |engine| {
            match engine.mitm_state().session() {
                Some(mitm) => mitm.filter().blacklist_count(crate::mitm::now_ms()) as i64,
                None => 0,
            }
        }))
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::Value;

    fn parsed(document: &str) -> Value {
        serde_json::from_str(document).expect("valid JSON document")
    }

    #[test]
    fn host_list_json_carries_accepted_errors_and_error() {
        let errors = vec!["bad host.test".to_string()];
        let document = parsed(&host_list_json(2, &errors, None));
        assert_eq!(document["accepted"], 2);
        assert_eq!(document["errors"][0], "bad host.test");
        assert!(document["error"].is_null());

        let failed = parsed(&host_list_json(0, &[], Some("MITM session is not active")));
        assert_eq!(failed["accepted"], 0);
        assert_eq!(failed["errors"].as_array().map(Vec::len), Some(0));
        assert_eq!(failed["error"], "MITM session is not active");
    }

    #[test]
    fn diagnostics_json_reports_inactive_without_session() {
        assert_eq!(parsed(&diagnostics_json(None)), json!({ "active": false }));
    }

    #[test]
    fn diagnostics_json_encodes_stats_reasons_and_counts() {
        let mut failure_reasons = BTreeMap::new();
        failure_reasons.insert("client_tls".to_string(), 2);
        let mut blacklist_reasons = BTreeMap::new();
        blacklist_reasons.insert("mtls".to_string(), 1);
        let mut outcomes = BTreeMap::new();
        outcomes.insert("allowed".to_string(), 3);
        let document = parsed(&diagnostics_json(Some(DiagnosticsSnapshot {
            stats: [7, 5, 1, 1, 2],
            failure_reasons,
            blacklist_reasons,
            outcomes,
            active_sessions: 2,
            blacklist_count: 4,
        })));
        assert_eq!(document["active"], true);
        assert_eq!(document["stats"]["interceptionChecks"], 7);
        assert_eq!(document["stats"]["intercepted"], 5);
        assert_eq!(document["stats"]["bypassed"], 1);
        assert_eq!(document["stats"]["blacklistHits"], 1);
        assert_eq!(document["stats"]["failures"], 2);
        assert_eq!(document["failureReasons"]["client_tls"], 2);
        assert_eq!(document["blacklistReasons"]["mtls"], 1);
        assert_eq!(document["outcomes"]["allowed"], 3);
        assert_eq!(document["activeSessions"], 2);
        assert_eq!(document["blacklistCount"], 4);
    }

    #[test]
    fn memory_pressure_parses_known_levels_and_rejects_unknown() {
        assert_eq!(MemoryPressure::parse("normal"), Ok(MemoryPressure::Normal));
        assert_eq!(
            MemoryPressure::parse("Elevated"),
            Ok(MemoryPressure::Elevated)
        );
        assert_eq!(MemoryPressure::parse(" high "), Ok(MemoryPressure::High));
        assert!(MemoryPressure::parse("panic").is_err());
    }
}
