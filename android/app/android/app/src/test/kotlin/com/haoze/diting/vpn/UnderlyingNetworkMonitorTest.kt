package com.haoze.diting.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class UnderlyingNetworkMonitorTest {
    class RecordingVpnService : VpnService() {
        val underlying = mutableListOf<List<Network>?>()
        var acceptUnderlying = true
        override fun setUnderlyingNetworks(networks: Array<Network>?): Boolean {
            underlying.add(networks?.toList())
            return acceptUnderlying
        }
    }

    private lateinit var manager: ConnectivityManager
    private lateinit var service: RecordingVpnService
    private lateinit var monitor: UnderlyingNetworkMonitor
    private lateinit var callback: ConnectivityManager.NetworkCallback
    private val changes = mutableListOf<Pair<UnderlyingNetworkMonitor.State, Boolean>>()
    private val cellular = ShadowNetwork.newInstance(101)
    private val wifi = ShadowNetwork.newInstance(102)

    @Before fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(manager).clearAllNetworks()
        shadowOf(manager).setActiveNetworkInfo(null)
        // 单元测试会加载真实 Application（Robolectric includeAndroidResources），
        // 其启动流程已注册过网络回调，这里清空以隔离被测监听器。
        shadowOf(manager).networkCallbacks.clear()
        service = RecordingVpnService()
        monitor = UnderlyingNetworkMonitor(context, service) { state, changed ->
            changes.add(state to changed)
        }
        monitor.start()
        callback = shadowOf(manager).networkCallbacks.single()
    }

    @After fun tearDown() = monitor.stop()

    private fun caps(transport: Int, validated: Boolean = true) = NetworkCapabilities().apply {
        shadowOf(this).addTransportType(transport)
        shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (validated) shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun link(dns: String = "1.1.1.1", address: String = "192.168.1.2/24") =
        LinkProperties().apply {
            interfaceName = "test0"
            setDnsServers(listOf(InetAddress.getByName(dns)))
            val linkAddress = ReflectionHelpers.callConstructor<LinkAddress>(
                LinkAddress::class.java,
                ClassParameter.from(InetAddress::class.java, InetAddress.getByName(address.substringBefore('/'))),
                ClassParameter.from(Int::class.javaPrimitiveType, address.substringAfter('/').toInt()),
            )
            ReflectionHelpers.callInstanceMethod<Boolean>(
                this, "addLinkAddress", ClassParameter.from(LinkAddress::class.java, linkAddress),
            )
        }

    private fun available(
        network: Network,
        transport: Int,
        validated: Boolean = true,
        properties: LinkProperties = link(),
    ) {
        callback.onAvailable(network)
        callback.onCapabilitiesChanged(network, caps(transport, validated))
        callback.onLinkPropertiesChanged(network, properties)
    }

    @Test fun validatedWifiReplacesCellularRegardlessOfEnumerationOrder() {
        available(cellular, NetworkCapabilities.TRANSPORT_CELLULAR)
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        assertEquals(wifi.networkHandle, changes.last().first.networkKey)
        assertTrue(changes.last().second)
        assertEquals(listOf(wifi), service.underlying.last())
        val count = changes.size
        callback.onCapabilitiesChanged(cellular, caps(NetworkCapabilities.TRANSPORT_CELLULAR))
        assertEquals(count, changes.size)
    }

    @Test fun losingWifiFallsBackToCellularWithIdenticalDns() {
        available(cellular, NetworkCapabilities.TRANSPORT_CELLULAR)
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        callback.onLost(wifi)
        assertEquals(cellular.networkHandle, changes.last().first.networkKey)
        assertTrue(changes.last().second)
        assertEquals(listOf(cellular), service.underlying.last())
    }

    @Test fun captiveWifiDoesNotReplaceValidatedCellularUntilValidationSucceeds() {
        available(cellular, NetworkCapabilities.TRANSPORT_CELLULAR)
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI, validated = false)
        assertEquals(cellular.networkHandle, changes.last().first.networkKey)
        callback.onCapabilitiesChanged(wifi, caps(NetworkCapabilities.TRANSPORT_WIFI))
        assertEquals(wifi.networkHandle, changes.last().first.networkKey)
        assertTrue(changes.last().second)
    }

    @Test fun sameNetworkRecoversAfterOutageWithoutChangedDns() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        callback.onLost(wifi)
        assertNull(service.underlying.last())
        assertNull(monitor.currentState)
        assertEquals(0L, changes.last().first.networkKey)
        assertTrue(changes.last().first.dnsServers.isEmpty())
        assertTrue(changes.last().second)
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        assertEquals(wifi.networkHandle, changes.last().first.networkKey)
        assertTrue(changes.last().second)
        assertEquals(listOf(wifi), service.underlying.last())
    }

    @Test fun sameNetworkValidationRecoveryResetsConnections() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        callback.onCapabilitiesChanged(wifi, caps(NetworkCapabilities.TRANSPORT_WIFI, false))
        val count = changes.size
        callback.onCapabilitiesChanged(wifi, caps(NetworkCapabilities.TRANSPORT_WIFI))
        assertEquals(count + 1, changes.size)
        assertTrue(changes.last().second)
    }

    @Test fun newAddressOnSameNetworkResetsConnections() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        val count = changes.size
        callback.onLinkPropertiesChanged(wifi, link(address = "192.168.2.2/24"))
        assertEquals(count + 1, changes.size)
        assertTrue(changes.last().second)
    }

    @Test fun dnsChangeRefreshesResolverWithoutAbortingDataConnections() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        callback.onLinkPropertiesChanged(wifi, link(dns = "8.8.8.8"))
        assertEquals(listOf("8.8.8.8"), changes.last().first.dnsServers)
        assertFalse(changes.last().second)
    }

    @Test fun repeatedCallbacksDoNotResetConnections() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        val count = changes.size
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        assertEquals(count, changes.size)
    }

    @Test fun failedUnderlyingUpdateIsRetriedOnNextCallback() {
        service.acceptUnderlying = false
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        val count = service.underlying.size
        service.acceptUnderlying = true
        callback.onLinkPropertiesChanged(wifi, link())
        assertEquals(count + 1, service.underlying.size)
        assertEquals(listOf(wifi), service.underlying.last())
    }

    @Test fun tunnelReplacementRebindsUnderlyingWithoutResettingConnectionsAgain() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        val count = changes.size
        val bindings = service.underlying.size
        monitor.rebind()
        assertEquals(bindings + 1, service.underlying.size)
        assertEquals(listOf(wifi), service.underlying.last())
        assertEquals(count, changes.size)
    }

    @Test fun newNetworkWaitsForLinkPropertiesInsteadOfReadingStaleManagerState() {
        available(cellular, NetworkCapabilities.TRANSPORT_CELLULAR)
        callback.onAvailable(wifi)
        callback.onCapabilitiesChanged(wifi, caps(NetworkCapabilities.TRANSPORT_WIFI))
        assertEquals(cellular.networkHandle, changes.last().first.networkKey)
        callback.onLinkPropertiesChanged(wifi, link())
        assertEquals(wifi.networkHandle, changes.last().first.networkKey)
    }

    @Test fun callbacksQueuedBeforeStopCannotTouchReleasedEngine() {
        available(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        monitor.stop()
        val count = changes.size
        callback.onLost(wifi)
        available(cellular, NetworkCapabilities.TRANSPORT_CELLULAR)
        assertEquals(count, changes.size)
    }

    @Test fun physicalDefaultNetworkTakesPrecedenceOverTransportPreference() {
        val cell = PhysicalNetwork(cellular, caps(NetworkCapabilities.TRANSPORT_CELLULAR), link())
        val wireless = PhysicalNetwork(wifi, caps(NetworkCapabilities.TRANSPORT_WIFI), link())
        assertEquals(cell, PhysicalNetworkSelection.select(listOf(wireless, cell), cellular))
    }

    @Test fun vpnIsExcludedFromPhysicalSelection() {
        val vpn = PhysicalNetwork(wifi, caps(NetworkCapabilities.TRANSPORT_VPN), link())
        val cell = PhysicalNetwork(cellular, caps(NetworkCapabilities.TRANSPORT_CELLULAR), link())
        assertEquals(cell, PhysicalNetworkSelection.select(listOf(vpn, cell), wifi))
    }
}
