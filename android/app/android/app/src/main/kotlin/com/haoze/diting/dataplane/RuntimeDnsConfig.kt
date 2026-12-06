package com.haoze.diting.dataplane

import android.content.Context
import org.json.JSONObject

object RuntimeDnsConfig {
    fun applyNormal(context: Context, dnsConfig: String): String? =
        apply(context, DataPlaneState.Mode.NORMAL, dnsConfig)

    fun applyExpress(context: Context, dnsConfig: String): String? =
        apply(context, DataPlaneState.Mode.EXPRESS, dnsConfig)

    private fun apply(context: Context, mode: DataPlaneState.Mode, dnsConfig: String): String? {
        if (dnsConfig.isBlank()) return "缺少 DNS 配置"
        val outcome = DataPlaneClient.call(
            context,
            mode,
            DataPlaneQueryService.OP_APPLY_DNS_CONFIG,
            JSONObject().put("dnsConfig", dnsConfig),
        )
        return outcome.errorOrNull() ?: outcome.textOrNull()?.takeIf { it.isNotEmpty() }
    }
}
