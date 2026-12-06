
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
