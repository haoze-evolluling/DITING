package com.haoze.diting.vpn

import android.net.IpPrefix
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.RouteInfo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 32, 33], manifest = Config.NONE)
class Ipv6PolicyTest {
    private fun link(address: String = "2001:db8::2", prefix: String, type: Int = RouteInfo.RTN_UNICAST) =
        LinkProperties().apply {
            interfaceName = "test0"
            val linkAddress = ReflectionHelpers.callConstructor<LinkAddress>(
                LinkAddress::class.java,
                ClassParameter.from(InetAddress::class.java, InetAddress.getByName(address)),
                ClassParameter.from(Int::class.javaPrimitiveType, 64),
            )
            ReflectionHelpers.callInstanceMethod<Boolean>(
                this, "addLinkAddress", ClassParameter.from(LinkAddress::class.java, linkAddress),
            )
            val route = ReflectionHelpers.callConstructor<RouteInfo>(
                RouteInfo::class.java,
                ClassParameter.from(IpPrefix::class.java, IpPrefix(
                    InetAddress.getByName(prefix.substringBefore('/')), prefix.substringAfter('/').toInt(),
                )),
                ClassParameter.from(InetAddress::class.java, InetAddress.getByName(
                    if (prefix.contains(':')) "fe80::1" else "192.0.2.1",
                )),
                ClassParameter.from(String::class.java, "test0"),
                ClassParameter.from(Int::class.javaPrimitiveType, type),
            )
            ReflectionHelpers.callInstanceMethod<Boolean>(
                this, "addRoute", ClassParameter.from(RouteInfo::class.java, route),
            )
        }

    @Test fun connectedSubnetDoesNotEnableIpv6Internet() {
        val properties = link(prefix = "2001:db8::/64")
        assertTrue(NetworkTopology.hasGlobalIpv6(properties))
        assertFalse(NetworkTopology.hasRoutableIpv6(properties))
        for (mode in Ipv6Mode.entries) {
            val plan = Ipv6Policy.resolve(mode, NetworkTopology.hasRoutableIpv6(properties), false)
            assertFalse(plan.tunnelIpv6)
            assertTrue(plan.blockIpv6)
            assertFalse(plan.preferIpv6)
        }
    }

    @Test fun onlyUnicastIpv6DefaultRouteEnablesIpv6Internet() {
        assertTrue(NetworkTopology.hasRoutableIpv6(link(prefix = "::/0")))
        assertFalse(NetworkTopology.hasRoutableIpv6(link(prefix = "0.0.0.0/0")))
        assertFalse(NetworkTopology.hasRoutableIpv6(link(prefix = "::/0", type = RouteInfo.RTN_UNREACHABLE)))
        assertFalse(NetworkTopology.hasRoutableIpv6(link(address = "fe80::2", prefix = "::/0")))
    }

    @Test fun dualStackModesAndClatKeepExistingPolicy() {
        assertEquals(Ipv6Plan(false, true, false), Ipv6Policy.resolve(Ipv6Mode.IPV4, true, false))
        assertEquals(Ipv6Plan(true, false, false), Ipv6Policy.resolve(Ipv6Mode.AUTO, true, false))
        assertEquals(Ipv6Plan(true, false, true), Ipv6Policy.resolve(Ipv6Mode.IPV6, true, false))
        assertEquals(Ipv6Plan(true, false, false), Ipv6Policy.resolve(Ipv6Mode.IPV4, false, true))
    }
}
