package com.haoze.diting.vpn

import android.content.Intent

internal object TunnelStartArgsReader {
    fun read(intent: Intent, dnsConfig: String): TunnelStartArgs {
        val defaults = VpnPlanNative.startDefaults
        return TunnelStartArgs(
            dnsConfig = dnsConfig,
            proxyJson = intent.getStringExtra(VpnServiceApi.EXTRA_OUTBOUND_PROXY).orEmpty(),
            proxyAppPackage = intent.getStringExtra(VpnServiceApi.EXTRA_PROXY_APP).orEmpty(),
            bypassLan = intent.getBooleanExtra(VpnServiceApi.EXTRA_BYPASS_LAN, defaults.bypassLan),
            ipv6Mode = Ipv6Mode.fromWire(
                intent.getStringExtra(VpnServiceApi.EXTRA_IPV6_MODE) ?: defaults.ipv6Mode,
            ).wire,
            routeAddress = intent
                .getStringArrayListExtra(VpnServiceApi.EXTRA_ROUTE_ADDRESS)
                .orEmpty()
                .toSet(),
            routeExcludeAddress = intent
                .getStringArrayListExtra(VpnServiceApi.EXTRA_ROUTE_EXCLUDE_ADDRESS)
                .orEmpty()
                .toSet(),
            excludedPackages = intent
                .getStringArrayListExtra(VpnServiceApi.EXTRA_EXCLUDED_PACKAGES)
                .orEmpty()
                .toSet(),
            blockedPackages = intent
                .getStringArrayListExtra(VpnServiceApi.EXTRA_BLOCKED_PACKAGES)
                .orEmpty()
                .toSet(),
            inspectionPackages = intent
                .getStringArrayListExtra(VpnServiceApi.EXTRA_INSPECTION_PACKAGES)
                .orEmpty()
                .toSet(),
            inspectionEnabled = intent.getBooleanExtra(
                VpnServiceApi.EXTRA_INSPECTION_ENABLED,
                defaults.inspectionEnabled,
            ),
        )
    }
}
