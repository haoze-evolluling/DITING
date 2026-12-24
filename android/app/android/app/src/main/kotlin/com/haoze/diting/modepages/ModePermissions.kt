package com.haoze.diting.modepages

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.haoze.diting.platform.BatteryOptimizationProbe

internal enum class ModePermission {
    VPN,
    NOTIFICATION,
    APP_LIST,
    BATTERY,
}

internal object ModePermissions {
    private const val GET_INSTALLED_APPS = "com.android.permission.GET_INSTALLED_APPS"

    fun readStates(context: Context): Map<ModePermission, Boolean> = mapOf(
        ModePermission.VPN to isVpnGranted(context),
        ModePermission.NOTIFICATION to isNotificationGranted(context),
        ModePermission.APP_LIST to isAppListGranted(context),
        ModePermission.BATTERY to BatteryOptimizationProbe.isIgnoring(context),
    )

    fun isVpnGranted(context: Context): Boolean = runCatching {
        android.net.VpnService.prepare(context) == null
    }.getOrDefault(false)

    fun isNotificationGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(NotificationManager::class.java)
            return manager?.areNotificationsEnabled() ?: true
        }
        return hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    }

    fun isAppListGranted(context: Context): Boolean {
        if (hasPermission(context, GET_INSTALLED_APPS)) return true
        return runCatching {
            context.packageManager.getInstalledApplications(0).any {
                it.packageName != context.packageName
            }
        }.getOrDefault(false)
    }

    fun notificationSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:${context.packageName}"))
        }

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))

    fun batteryRequestIntent(context: Context): Intent =
        BatteryOptimizationProbe.requestIntent(context)

    fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED

    const val PERMISSION_POST_NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS
    const val PERMISSION_GET_INSTALLED_APPS = GET_INSTALLED_APPS
}
