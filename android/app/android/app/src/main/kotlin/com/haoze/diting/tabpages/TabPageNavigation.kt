package com.haoze.diting.tabpages

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val navigationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/**
 * 点击底部 dock 的某个目的地：
 *
 * - 目标是已迁移的 tab 页面：向 Dart 取最新快照后启动对应 Activity 并结束当前页面；
 * - 目标仍由 Flutter 承载：把路由交回 Flutter（`onRoute`），由 Dart 侧切分支或打开页面；
 * - 目标是当前页：无动作。
 */
internal fun openDockDestination(activity: Activity, currentKey: String, key: String) {
    if (key.isEmpty() || key == currentKey) return
    navigationScope.launch {
        if (TabPageIntents.isMigrated(key)) {
            val payload = TabPageChannel.snapshot(key)
            if (payload != null && payload.isNotEmpty()) {
                val intent = TabPageIntents.intent(activity, key, payload)
                if (intent != null) {
                    activity.startActivity(intent)
                    activity.overridePendingTransition(0, 0)
                    activity.finish()
                    return@launch
                }
            }
        }
        if (TabPageChannel.route(TabPageIntents.routeOf(key))) {
            activity.finish()
        }
    }
}
