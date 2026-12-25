package com.haoze.diting.dnspages

import android.app.Activity
import android.content.Intent
import com.haoze.diting.MainActivity

/** 原生页内跳转到尚未迁移的 Flutter 页面：回到 MainActivity 并推入目标路由。 */
internal fun openFlutterRoute(activity: Activity, route: String) {
    activity.startActivity(
        Intent(activity, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        },
    )
    activity.finish()
}
