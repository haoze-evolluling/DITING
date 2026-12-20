package com.haoze.diting.dataplane

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.util.Log
import com.haoze.diting.control.DataPlaneControl
import com.haoze.diting.platform.ServiceBindErrors
import com.haoze.diting.platform.ServiceReply
import com.haoze.diting.platform.queryService
import org.json.JSONObject

object DataPlaneClient {
    private const val TAG = "DataPlaneClient"
    private const val DEFAULT_TIMEOUT_MS = 5_000L

    private val BIND_ERRORS = ServiceBindErrors(
        noBinder = "数据面查询服务未返回 Binder",
        disconnected = "数据面进程已断开",
        died = "数据面进程已退出",
        nullBinding = "数据面查询服务不可用",
    )

    /**
     * [inactive] marks the ordinary "nothing is running" answer, so a caller
     * can stay quiet for a stopped data plane and still surface a genuine
     * transport failure (timeout, process death, broken binding) as an error.
     */
    data class Outcome(
        val ok: Boolean,
        val text: String?,
        val error: String?,
        val inactive: Boolean = false,
    ) {
        fun textOrNull(): String? = if (ok) text else null
        fun errorOrNull(): String? = if (ok) null else (error ?: "数据面不可用")
    }

    fun activeMode(context: Context): DataPlaneState.Mode = when (DataPlaneControl.workMode(context)) {
        DataPlaneControl.WORK_MODE_SERVER -> DataPlaneState.Mode.SERVER
        DataPlaneControl.WORK_MODE_EXPRESS -> DataPlaneState.Mode.EXPRESS
        else -> DataPlaneState.Mode.NORMAL
    }

    fun call(
        context: Context,
        mode: DataPlaneState.Mode,
        op: String,
        args: JSONObject = JSONObject(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): Outcome {
        val app = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Log.w(TAG, "query '$op' refused on the main thread")
            return Outcome(false, null, "数据面查询不能阻塞主线程")
        }
        if (!DataPlaneState.isRunning(app, mode)) {
            return Outcome(false, null, "数据面未运行", inactive = true)
        }
        val payload = Bundle().apply {
            putString(DataPlaneQueryService.KEY_OP, op)
            putString(DataPlaneQueryService.KEY_MODE, mode.wire)
            putString(DataPlaneQueryService.KEY_ARGS, args.toString())
        }
        return when (
            val reply = queryService(
                context = app,
                service = DataPlaneQueryService::class.java,
                what = DataPlaneQueryService.MSG_QUERY,
                payload = payload,
                timeoutMs = timeoutMs,
                errors = BIND_ERRORS,
                onError = ::errorBundle,
            )
        ) {
            ServiceReply.NotBound -> Outcome(false, null, "无法连接数据面进程", inactive = true)
            ServiceReply.Timeout -> Outcome(false, null, "数据面响应超时")
            is ServiceReply.Data -> {
                val data = reply.bundle
                Outcome(
                    ok = data.getBoolean(DataPlaneQueryService.KEY_OK, false),
                    text = data.getString(DataPlaneQueryService.KEY_RESULT),
                    error = data.getString(DataPlaneQueryService.KEY_ERROR),
                )
            }
        }
    }

    private fun errorBundle(message: String): Bundle =
        Bundle().apply {
            putBoolean(DataPlaneQueryService.KEY_OK, false)
            putString(DataPlaneQueryService.KEY_ERROR, message)
        }
}
