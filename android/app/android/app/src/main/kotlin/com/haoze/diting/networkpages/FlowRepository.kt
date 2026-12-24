package com.haoze.diting.networkpages

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import org.json.JSONObject

internal interface FlowSource {
    fun snapshot(sinceSeq: Long, limit: Int): FlowSnapshot
}

internal class DataPlaneFlowSource(context: Context) : FlowSource {
    private val appContext = context.applicationContext

    override fun snapshot(sinceSeq: Long, limit: Int): FlowSnapshot {
        val outcome = DataPlaneClient.call(
            appContext,
            DataPlaneClient.activeMode(appContext),
            DataPlaneQueryService.OP_FLOWS,
            JSONObject().put("sinceSeq", sinceSeq).put("limit", limit),
        )
        return FlowSnapshot.fromJson(outcome.textOrNull())
    }
}

/** 与 Flutter 侧 `FlowViewNotifier.refresh` 相同的增量合并规则。 */
internal fun refreshFlowState(
    source: FlowSource,
    current: FlowViewState,
    full: Boolean,
): FlowViewState {
    val since = if (full) 0L else current.nextSeq
    val snapshot = source.snapshot(since, 500)
    val map = if (full) {
        LinkedHashMap()
    } else {
        LinkedHashMap(current.rowsMap)
    }
    for (row in snapshot.rows) {
        val existing = map[row.key]
        if (existing == null || row.seq >= existing.seq) {
            map[row.key] = row
        }
    }
    return FlowViewState(
        rowsMap = map,
        nextSeq = snapshot.nextSeq,
        truncated = snapshot.truncated,
    )
}
