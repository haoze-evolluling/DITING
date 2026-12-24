use jni::errors::{Error, LogErrorAndDefault};
use jni::objects::{JByteArray, JObject};
use jni::{Env, EnvUnowned};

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

/// Kotlin 侧打包好的隧道设置输入，交给本 crate 的 C ABI 构建文档并返回原始输出。
#[no_mangle]
pub extern "system" fn Java_com_haoze_diting_networkpages_DnsConfigNative_tunnel<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    request: JByteArray<'local>,
) -> JObject<'local> {
    resolve(&mut env, |env| {
        let payload = env.convert_byte_array(&request)?;
        let mut out_len: usize = 0;
        let pointer = unsafe {
            crate::ffi::diting_dns_config_core_tunnel(
                payload.as_ptr(),
                payload.len(),
                &mut out_len as *mut usize,
            )
        };
        if pointer.is_null() || out_len == 0 {
            return Ok(JObject::null());
        }
        let bytes = unsafe { std::slice::from_raw_parts(pointer, out_len) }.to_vec();
        unsafe { crate::ffi::diting_dns_config_core_free(pointer, out_len) };
        Ok(answer_bytes(env, &bytes))
    })
}
