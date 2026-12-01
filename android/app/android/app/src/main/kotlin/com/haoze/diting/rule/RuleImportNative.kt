package com.haoze.diting.rule

/**
 * `diting-rule-import-core` 的 JNI 入口。
 *
 * 只应在 `:ruleimport` 进程里使用：主进程已有 Android 系统 SQLite，
 * 再由 Rust 自带的 bundled SQLite 直写同一个 WAL 库会在同进程内产生
 * 两套互不相识的锁表。
 */
internal class RuleImportNative private constructor() {
    external fun call(request: ByteArray): ByteArray?

    companion object {
        private val instance: RuleImportNative? = runCatching {
            System.loadLibrary("diting_native")
            RuleImportNative()
        }.getOrNull()

        fun callOrThrow(request: ByteArray): ByteArray {
            val target = instance ?: throw IllegalStateException(
                "native rule import kernel unavailable; build it with " +
                    "`python rust/build_android.py`",
            )
            return target.call(request)
                ?: throw IllegalStateException("native rule import kernel returned no answer")
        }
    }
}
