package com.haoze.diting.outboundproxy

import com.haoze.diting.proxy.ProxyConfig
import com.haoze.diting.proxy.ProxyProtocol
import com.haoze.diting.proxy.ProxyScope
import com.haoze.diting.proxy.PrefsProxyConfigStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 出站代理配置校验与规范化，对齐 Rust 核心 `diting-outbound-proxy-core` 的行为。
 */
class OutboundProxyConfigTest {
    private val self = "com.haoze.diting"
    private val installed = setOf("com.other.app")

    private fun config(
        enabled: Boolean = true,
        host: String = "127.0.0.1",
        port: Int = 7890,
        proxyAppPackage: String = "com.other.app",
        username: String = "",
        password: String = "",
        scope: ProxyScope = ProxyScope.ALL,
        targets: Set<String> = emptySet(),
    ) = ProxyConfig(
        enabled = enabled,
        host = host,
        port = port,
        proxyAppPackage = proxyAppPackage,
        username = username,
        password = password,
        scope = scope,
        targetPackages = targets,
    )

    @Test
    fun validConfigHasNoError() {
        assertNull(config().validationError(self, installed))
    }

    @Test
    fun hostOnlyAcceptsLoopbackLiterals() {
        for (host in listOf("127.0.0.1", "::1")) {
            assertNull(config(host = host).validationError(self, installed))
        }
        for (host in listOf("localhost", "0.0.0.0", "192.168.1.1", "[::1]", "")) {
            assertEquals("host", config(host = host).validationError(self, installed))
        }
    }

    @Test
    fun portBoundariesMatchCore() {
        for (port in listOf(0, 65536, -1, 100000)) {
            assertEquals("port", config(port = port).validationError(self, installed))
        }
        for (port in listOf(1, 65535)) {
            assertNull(config(port = port).validationError(self, installed))
        }
    }

    @Test
    fun proxyAppChecksFollowLegacyOrder() {
        for (value in listOf("", "   ", "\t")) {
            assertEquals("proxyAppRequired", config(proxyAppPackage = value).validationError(self, installed))
        }
        assertEquals("proxyAppSelf", config(proxyAppPackage = self).validationError(self, installed))
        assertEquals("proxyAppMissing", config(proxyAppPackage = "com.gone").validationError(self, installed))
        assertNull(config(proxyAppPackage = "com.gone").validationError(self, null))
    }

    @Test
    fun credentialsAreLimitedTo255Utf8Bytes() {
        val ok = "a".repeat(255)
        val tooLong = "a".repeat(256)
        assertNull(config(username = ok).validationError(self, installed))
        assertNull(config(password = ok).validationError(self, installed))
        assertEquals("credentials", config(username = tooLong).validationError(self, installed))
        assertEquals("credentials", config(password = tooLong).validationError(self, installed))
    }

    @Test
    fun perAppScopeRequiresOneEffectiveTarget() {
        val empty = config(scope = ProxyScope.APPS, targets = setOf("com.other.app", ""))
        assertEquals("targets", empty.validationError(self, installed))
        val ok = config(scope = ProxyScope.APPS, targets = setOf("com.other.app", "com.a"))
        assertNull(ok.validationError(self, installed))
        assertEquals(listOf("com.a"), ok.effectiveTargets())
    }

    @Test
    fun protocolAndScopeNormalizeLikeTheBridge() {
        assertEquals(ProxyProtocol.SOCKS5, ProxyProtocol.fromStorageValue(" SOCKS5 "))
        assertEquals(ProxyProtocol.HTTP, ProxyProtocol.fromStorageValue("HTTP"))
        assertEquals(ProxyProtocol.SOCKS5, ProxyProtocol.fromStorageValue("quic"))
        assertEquals(ProxyScope.APPS, ProxyScope.fromStorageValue(" APPS "))
        assertEquals(ProxyScope.ALL, ProxyScope.fromStorageValue("weird"))
    }

    @Test
    fun targetsDropBlankEntriesAndKeepOrder() {
        assertEquals(
            listOf("a", " a", "b"),
            PrefsProxyConfigStore.normalizeTargets(listOf("a", "", " a", "b", "a")),
        )
    }

    @Test
    fun uiStateMapsValidationCodesToLocalizedMessages() {
        val strings = OutboundProxyUiState.Strings()
        assertEquals(strings.errorHost, OutboundProxyUiState.default().validationMessage("host"))
        assertEquals(strings.errorTargets, OutboundProxyUiState.default().validationMessage("targets"))
        assertNull(OutboundProxyUiState.default().validationMessage(null))
    }
}
