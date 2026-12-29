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
        noBinder = "Data plane query service returned no binder",
        disconnected = "Data plane process disconnected",
        died = "Data plane process exited",
        nullBinding = "Data plane query service unavailable",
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
        val errorCode: String? = null,
        val inactive: Boolean = false,
    ) {
        fun textOrNull(): String? = if (ok) text else null
        fun errorOrNull(): String? = if (ok) null else (error ?: "Data plane unavailable")
        fun errorCodeOrNull(): String? = if (ok) null else (errorCode ?: "dataPlaneUnavailable")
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
            return Outcome(
                false,
                null,
                "Data plane query cannot block the main thread",
                errorCode = "dataPlaneMainThread",
            )
        }
        if (!DataPlaneState.isRunning(app, mode)) {
            return Outcome(
                false,
                null,
                "Data plane is not running",
                errorCode = "dataPlaneInactive",
                inactive = true,
            )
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
            ServiceReply.NotBound -> Outcome(
                false,
                null,
                "Could not connect to the data plane process",
                errorCode = "dataPlaneNotBound",
                inactive = true,
            )
            ServiceReply.Timeout -> Outcome(
                false,
                null,
                "Data plane response timed out",
                errorCode = "dataPlaneTimeout",
            )
            is ServiceReply.Data -> {
                val data = reply.bundle
                Outcome(
                    ok = data.getBoolean(DataPlaneQueryService.KEY_OK, false),
                    text = data.getString(DataPlaneQueryService.KEY_RESULT),
                    error = data.getString(DataPlaneQueryService.KEY_ERROR),
                    errorCode = data.getString(DataPlaneQueryService.KEY_ERROR_CODE),
                )
            }
        }
    }

    private fun errorBundle(message: String): Bundle =
        Bundle().apply {
            putBoolean(DataPlaneQueryService.KEY_OK, false)
            putString(DataPlaneQueryService.KEY_ERROR, message)
            putString(DataPlaneQueryService.KEY_ERROR_CODE, bindErrorCode(message))
        }

    private fun bindErrorCode(message: String): String = when (message) {
        BIND_ERRORS.noBinder -> "dataPlaneBindNoBinder"
        BIND_ERRORS.disconnected -> "dataPlaneBindDisconnected"
        BIND_ERRORS.died -> "dataPlaneBindDied"
        BIND_ERRORS.nullBinding -> "dataPlaneBindNull"
        else -> "dataPlaneUnavailable"
    }
}
