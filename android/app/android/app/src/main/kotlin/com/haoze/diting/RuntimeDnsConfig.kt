package com.haoze.diting

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import com.haoze.diting.dataplane.DataPlaneState
import org.json.JSONObject

/**
 * 运行中下发 DNS 配置。
 *
 * 引擎在 `:dataplane` 进程里，主进程不能直接调用；这里通过绑定查询服务下发。
 * **必须在后台线程调用**（[DataPlaneClient.call] 会等待绑定回调）。
 */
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
