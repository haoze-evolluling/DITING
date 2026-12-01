package com.haoze.diting

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.platform.reason
import com.haoze.diting.platform.singleThreadExecutor
import com.haoze.diting.vpn.TunnelStartArgs
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnPlanNative
import com.haoze.diting.vpn.VpnServiceApi
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * 普通/简洁两种模式桥接的公共实现，差异由 [profile] 和 [applyDnsConfig] 决定。
 */
internal abstract class VpnBridgeBase(
    protected val activity: Activity,
    messenger: BinaryMessenger,
    channelName: String,
    private val prepareRequestCode: Int,
    protected val profile: VpnModeProfile,
) : MethodChannel.MethodCallHandler {
    private val channel = MethodChannel(messenger, channelName)

    private val workers = singleThreadExecutor("${profile.workMode}-vpn-bridge")

    init {
        channel.setMethodCallHandler(this)
    }

    /** 把 DNS 配置热应用到当前模式的数据面；返回错误文案或 null。 */
    protected abstract fun applyDnsConfig(config: String): String?

    protected open fun handleUpdateIpv6Mode(call: MethodCall, result: MethodChannel.Result) {
        result.notImplemented()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "prepare" -> result.success(prepare())
            "start" -> result.success(start(call))
            "stop" -> {
                stop()
                result.success(true)
            }
            "status" -> result.success(DataPlaneState.detail(activity, profile.runtime.mode))
            "trafficRates" -> result.success(DataPlaneState.rates(activity, profile.runtime.mode))
            "applyDnsConfig" -> {
                val config = call.argument<String>("dnsConfig").orEmpty()
                workers.execute { result.success(applyDnsConfig(config)) }
            }
            "reloadRules" -> {
                VpnServiceApi.requestReload(activity, profile)
                result.success(true)
            }
            "updateIpv6Mode" -> handleUpdateIpv6Mode(call, result)
            else -> result.notImplemented()
        }
    }

    private fun prepare(): Boolean {
        val intent = VpnService.prepare(activity)
        if (intent == null) return true
        activity.startActivityForResult(intent, prepareRequestCode)
        return false
    }

    private fun start(call: MethodCall): Map<String, Any?> {
        val dnsConfig = call.argument<String>("dnsConfig").orEmpty()
        if (dnsConfig.isBlank()) {
            return mapOf("started" to false, "needsPermission" to false, "error" to "缺少 DNS 配置")
        }
        val args = TunnelStartArgs(
            dnsConfig = dnsConfig,
            proxyJson = call.argument<String>("outboundProxy").orEmpty(),
            proxyAppPackage = call.argument<String>("proxyAppPackage").orEmpty(),
            bypassLan = call.argument<Boolean>("bypassLan") ?: true,
            ipv6Mode = call.argument<String>("ipv6Mode") ?: VpnPlanNative.startDefaults.ipv6Mode,
            routeAddress = call.argument<List<String>>("routeAddress").orEmpty().toSet(),
            routeExcludeAddress = call.argument<List<String>>("routeExcludeAddress").orEmpty().toSet(),
            excludedPackages = call.argument<List<String>>("excludedPackages").orEmpty().toSet(),
            blockedPackages = call.argument<List<String>>("blockedPackages").orEmpty().toSet(),
            inspectionPackages = call.argument<List<String>>("inspectionPackages").orEmpty().toSet(),
            inspectionEnabled = call.argument<Boolean>("inspectionEnabled") ?: false,
        )
        return try {
            ContextCompat.startForegroundService(
                activity,
                VpnServiceApi.startIntent(activity, profile, args),
            )
            mapOf("started" to true, "needsPermission" to false, "error" to null)
        } catch (t: Throwable) {
            mapOf("started" to false, "needsPermission" to false, "error" to t.reason())
        }
    }

    private fun stop() {
        // 服务在 :dataplane 进程；运行标记由服务自己落盘。
        if (DataPlaneState.isRunning(activity, profile.runtime.mode)) {
            val sent = runCatching {
                activity.startService(VpnServiceApi.stopIntent(activity, profile))
            }.isSuccess
            if (sent) return
        }
        // 后台启动限制会让 startService 抛异常；直接 stopService 仍会走 onDestroy 的清理。
        runCatching { activity.stopService(Intent(activity, profile.serviceClass)) }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != prepareRequestCode) return false
        channel.invokeMethod("onPrepareResult", resultCode == Activity.RESULT_OK)
        return true
    }
}
