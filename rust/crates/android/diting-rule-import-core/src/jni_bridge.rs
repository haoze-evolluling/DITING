//! Android 独立进程的 JNI 入口。
//!
//! 主进程的 Dart 把导入请求写到缓存文件，`:ruleimport` 进程的 Kotlin 服务
//! 通过这里调用 [`crate::import::run_request`]。原文与结果都走文件，
//! JNI 只返回一段很短的确认 JSON，避免几 MB 的正文穿过 Binder。
//!
//! 导入必须放在独立进程：Rust 使用自带的 bundled SQLite，而主进程同时有
//! Android 系统 SQLite（sqflite 与引擎）打开同一个 WAL 规则库。两套 SQLite
//! 在同一进程内不共享锁表，只有跨进程的文件锁才能让它们正确协调。

use jni::errors::{Error, LogErrorAndDefault};
use jni::objects::{JByteArray, JObject};
use jni::{Env, EnvUnowned};
use serde_json::json;

fn resolve<'local, T: Default>(
    env: &mut EnvUnowned<'local>,
    run: impl FnOnce(&mut Env<'local>) -> Result<T, Error>,
) -> T {
    env.with_env(run).resolve::<LogErrorAndDefault>()
}

fn answer_bytes<'local>(env: &mut Env<'local>, bytes: &[u8]) -> JObject<'local> {
    match env.byte_array_from_slice(bytes) {
        Ok(array) => JObject::from(array),
        Err(_) => JObject::null(),
    }
}

/// Kotlin 契约：`RuleImportNative.call(request: ByteArray): ByteArray?`。
///
/// 请求字段与原 FFI 的 JSON 相同，额外支持 `documentPath`（从文件读原文）
/// 与 `resultPath`（把完整结果写到文件，只返回短确认）。
#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_rule_RuleImportNative_call<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    request: JByteArray<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let payload = env.convert_byte_array(&request)?;
        let answer = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            crate::import::run_request(&payload)
        }))
        .unwrap_or_else(|_| json!({"ok": false, "error": "rule import panicked"}));
        let bytes = serde_json::to_vec(&answer)
            .unwrap_or_else(|_| b"{\"ok\":false,\"error\":\"encode answer failed\"}".to_vec());
        Ok(answer_bytes(env, &bytes))
    })
}
