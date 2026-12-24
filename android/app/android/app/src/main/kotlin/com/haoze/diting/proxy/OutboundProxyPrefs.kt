package com.haoze.diting.proxy

import android.content.Context
import java.util.Locale

/** 出站代理协议，与 Flutter 侧 `OutboundProxyProtocol` 对齐。 */
internal enum class ProxyProtocol(val storageValue: String, val label: String) {
    SOCKS5("socks5", "SOCKS5"),
    HTTP("http", "HTTP CONNECT");

    companion object {
        fun fromStorageValue(value: String?): ProxyProtocol =
            entries.firstOrNull { it.storageValue == normalizeProtocol(value) } ?: SOCKS5

        fun normalizeProtocol(value: String?): String {
            val normalized = value.orEmpty().trim().lowercase(Locale.ROOT)
            return if (normalized == HTTP.storageValue) HTTP.storageValue else SOCKS5.storageValue
        }
    }
}

/** 出站代理范围，与 Flutter 侧 `OutboundProxyScope` 对齐。 */
internal enum class ProxyScope(val storageValue: String) {
    ALL("all"),
    APPS("apps");

    companion object {
        fun fromStorageValue(value: String?): ProxyScope =
            if (normalizeScope(value) == APPS.storageValue) APPS else ALL

        fun normalizeScope(value: String?): String {
            val normalized = value.orEmpty().trim().lowercase(Locale.ROOT)
            return if (normalized == APPS.storageValue) APPS.storageValue else ALL.storageValue
        }
    }
}

/** 出站代理配置，与 Flutter 侧 `OutboundProxyConfig` 字段一一对应。 */
internal data class ProxyConfig(
    val enabled: Boolean = false,
    val protocol: ProxyProtocol = ProxyProtocol.SOCKS5,
    val host: String = DEFAULT_HOST,
    val port: Int = DEFAULT_PORT,
    val username: String = "",
    val password: String = "",
    val proxyAppPackage: String = "",
    val scope: ProxyScope = ProxyScope.ALL,
    val targetPackages: Set<String> = emptySet(),
    val status: String = DEFAULT_STATUS,
    val statusMessage: String = "",
) {
    /** `effectiveTargets`：去重、丢弃空包名与代理应用自身并按包名排序。 */
    fun effectiveTargets(): List<String> = targetPackages
        .asSequence()
        .filter { it.isNotEmpty() && it != proxyAppPackage }
        .distinct()
        .sorted()
        .toList()

    /**
     * 与 Rust 核心 `validation_error` 相同的校验顺序与判据。
     * [installedPackages] 为 null 时跳过「未安装」判据。
     */
    fun validationError(
        selfPackage: String,
        installedPackages: Set<String>?,
    ): String? {
        if (host != "127.0.0.1" && host != "::1") return "host"
        if (port !in 1..65535) return "port"
        if (proxyAppPackage.trim().isEmpty()) return "proxyAppRequired"
        if (proxyAppPackage == selfPackage) return "proxyAppSelf"
        if (installedPackages != null && proxyAppPackage !in installedPackages) return "proxyAppMissing"
        if (username.toByteArray(Charsets.UTF_8).size > 255 ||
            password.toByteArray(Charsets.UTF_8).size > 255
        ) {
            return "credentials"
        }
        if (scope == ProxyScope.APPS && effectiveTargets().isEmpty()) return "targets"
        return null
    }

    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 7890
        const val DEFAULT_STATUS = "disabled"
    }
}

/** 原生侧的出站代理存储接口，便于测试替换。 */
internal interface ProxyConfigStore {
    fun read(): ProxyConfig
    fun write(config: ProxyConfig)
    fun reset()
    fun setStatus(state: String, message: String)
}

/** 直接读写 Flutter 侧同名 SharedPreferences 的实现。 */
internal class PrefsProxyConfigStore(context: Context) : ProxyConfigStore {
    private val appContext = context.applicationContext

    private fun prefs() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): ProxyConfig {
        val preferences = prefs()
        val status = preferences.getString(KEY_STATUS, ProxyConfig.DEFAULT_STATUS)
            ?.takeIf { it.isNotEmpty() } ?: ProxyConfig.DEFAULT_STATUS
        return ProxyConfig(
            enabled = preferences.getBoolean(KEY_ENABLED, false),
            protocol = ProxyProtocol.fromStorageValue(preferences.getString(KEY_PROTOCOL, null)),
            host = preferences.getString(KEY_HOST, ProxyConfig.DEFAULT_HOST) ?: ProxyConfig.DEFAULT_HOST,
            port = preferences.getInt(KEY_PORT, ProxyConfig.DEFAULT_PORT),
            username = ProxySecretCodec.decrypt(preferences.getString(KEY_USERNAME, null)),
            password = ProxySecretCodec.decrypt(preferences.getString(KEY_PASSWORD, null)),
            proxyAppPackage = preferences.getString(KEY_APP, "").orEmpty(),
            scope = ProxyScope.fromStorageValue(preferences.getString(KEY_SCOPE, null)),
            targetPackages = preferences.getStringSet(KEY_TARGET_APPS, null).orEmpty().toSet(),
            status = status,
            statusMessage = preferences.getString(KEY_STATUS_MESSAGE, "") ?: "",
        )
    }

    override fun write(config: ProxyConfig) {
        prefs().edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_PROTOCOL, config.protocol.storageValue)
            .putString(KEY_HOST, config.host)
            .putInt(KEY_PORT, config.port)
            .putString(KEY_USERNAME, ProxySecretCodec.encrypt(config.username))
            .putString(KEY_PASSWORD, ProxySecretCodec.encrypt(config.password))
            .putString(KEY_APP, config.proxyAppPackage)
            .putString(KEY_SCOPE, config.scope.storageValue)
            .putStringSet(KEY_TARGET_APPS, normalizeTargets(config.targetPackages).toSet())
            .apply()
    }

    override fun reset() {
        prefs().edit()
            .remove(KEY_ENABLED)
            .remove(KEY_PROTOCOL)
            .remove(KEY_HOST)
            .remove(KEY_PORT)
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .remove(KEY_APP)
            .remove(KEY_SCOPE)
            .remove(KEY_TARGET_APPS)
            .remove(KEY_STATUS)
            .remove(KEY_STATUS_MESSAGE)
            .apply()
    }

    override fun setStatus(state: String, message: String) {
        publishStatus(appContext, state, message)
    }

    companion object {
        const val PREFS_NAME = "dns_vpn_prefs"

        const val KEY_ENABLED = "outbound_proxy_enabled"
        const val KEY_PROTOCOL = "outbound_proxy_protocol"
        const val KEY_HOST = "outbound_proxy_host"
        const val KEY_PORT = "outbound_proxy_port"
        const val KEY_USERNAME = "outbound_proxy_username"
        const val KEY_PASSWORD = "outbound_proxy_password"
        const val KEY_APP = "outbound_proxy_app"
        const val KEY_SCOPE = "outbound_proxy_scope"
        const val KEY_TARGET_APPS = "outbound_proxy_target_apps"
        const val KEY_STATUS = "outbound_proxy_status"
        const val KEY_STATUS_MESSAGE = "outbound_proxy_status_message"

        fun publishStatus(context: Context, state: String, message: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_STATUS, state.ifEmpty { ProxyConfig.DEFAULT_STATUS })
                .putString(KEY_STATUS_MESSAGE, message)
                .apply()
        }

        /** 与 Rust `filter_targets` 一致：丢弃空白项并去重，保留输入顺序。 */
        fun normalizeTargets(values: Collection<String>): List<String> {
            val output = ArrayList<String>(values.size)
            for (value in values) {
                if (value.trim().isEmpty() || output.contains(value)) continue
                output.add(value)
            }
            return output
        }
    }
}
