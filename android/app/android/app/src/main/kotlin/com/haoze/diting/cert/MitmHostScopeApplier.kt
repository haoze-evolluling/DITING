package com.haoze.diting.cert

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import org.json.JSONObject

/** 把有序主机范围下发给运行中的数据面进程；响应原文与 Flutter 通道保持一致。 */
internal object MitmHostScopeApplier {
    fun apply(context: Context, content: String): String {
        val outcome = DataPlaneClient.call(
            context.applicationContext,
            DataPlaneClient.activeMode(context),
            DataPlaneQueryService.OP_SET_MITM_HOST_SCOPE,
            JSONObject().put("content", content),
        )
        outcome.textOrNull()?.let { return it }
        if (outcome.inactive) return DataPlaneQueryService.INACTIVE_HOST_LIST
        throw IllegalStateException(outcome.errorOrNull())
    }
}
