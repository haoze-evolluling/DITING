package com.haoze.diting.rule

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
