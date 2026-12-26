package com.haoze.diting

import android.content.Intent
import android.os.Bundle
import com.haoze.diting.about.AboutBridge
import com.haoze.diting.apprules.AppRulesBridge
import com.haoze.diting.appearance.AppearanceBridge
import com.haoze.diting.apps.AppsBridge
import com.haoze.diting.automation.AutomationBridge
import com.haoze.diting.automation.AutomationPagesBridge
import com.haoze.diting.cert.CaInspectionBridge
import com.haoze.diting.configtransfer.ConfigTransferBridge
import com.haoze.diting.control.BlockPauseBridge
import com.haoze.diting.dataplane.FlowViewBridge
import com.haoze.diting.deeplink.DeepLinkBridge
import com.haoze.diting.dnspages.DnsPagesBridge
import com.haoze.diting.logmode.LogModeBridge
import com.haoze.diting.logpages.LogPagesBridge
import com.haoze.diting.datacleanup.DataCleanupBridge
import com.haoze.diting.rootpages.RootPagesBridge
import com.haoze.diting.rulespages.RulesPagesBridge
import com.haoze.diting.tabpages.TabPagesBridge
import com.haoze.diting.troubleshooting.TroubleshootingBridge
import com.haoze.diting.express.ExpressVpnBridge
import com.haoze.diting.foregroundbackground.ForegroundBackgroundBridge
import com.haoze.diting.net.DiagnosticsBridge
import com.haoze.diting.log.AutoCleanupBridge
import com.haoze.diting.net.DnsLatencyBridge
import com.haoze.diting.net.NetworkProfileBridge
import com.haoze.diting.developersettings.DeveloperSettingsBridge
import com.haoze.diting.hiddenfeatures.HiddenFeaturesBridge
import com.haoze.diting.httpsinspection.HttpsInspectionBridge
import com.haoze.diting.languagesettings.LanguageSettingsBridge
import com.haoze.diting.modepages.ModePagesBridge
import com.haoze.diting.networkpages.NetworkPagesBridge
import com.haoze.diting.othersettings.OtherSettingsBridge
import com.haoze.diting.overlay.FloatingLogOverlay
import com.haoze.diting.platform.AutoBackupBridge
import com.haoze.diting.platform.BackgroundBridge
import com.haoze.diting.platform.CrashGuard
import com.haoze.diting.platform.DbHealthBridge
import com.haoze.diting.platform.LauncherIconBridge
import com.haoze.diting.platform.LegacyPrefsBridge
import com.haoze.diting.platform.NotificationBridge
import com.haoze.diting.platform.PermissionsBridge
import com.haoze.diting.platform.PlatformBridge
import com.haoze.diting.platform.RecognitionAvatarBridge
import com.haoze.diting.platform.RuleImportBridge
import com.haoze.diting.platform.RuntimeLogBridge
import com.haoze.diting.platform.ThemeColorBridge
import com.haoze.diting.platform.TroubleshootingLogBridge
import com.haoze.diting.platform.UpdateBridge
import com.haoze.diting.proxy.OutboundProxyBridge
import com.haoze.diting.rule.RuleIndexBridge
import com.haoze.diting.rule.RuleTestBridge
import com.haoze.diting.server.ServerBridge
import com.haoze.diting.tile.TileBridge
import com.haoze.diting.vpn.VpnBridge
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    companion object {
        const val EXTRA_AUTO_START_VPN = "auto_start_vpn"
        const val EXTRA_OPEN_ROUTE = "open_route"
    }

    private var aboutBridge: AboutBridge? = null
    private var appearanceBridge: AppearanceBridge? = null
    private var configTransferBridge: ConfigTransferBridge? = null
    private var vpnBridge: VpnBridge? = null
    private var expressVpnBridge: ExpressVpnBridge? = null
    private var platformBridge: PlatformBridge? = null
    private var backgroundBridge: BackgroundBridge? = null
    private var permissionsBridge: PermissionsBridge? = null
    private var deepLinkBridge: DeepLinkBridge? = null
    private var otherSettingsBridge: OtherSettingsBridge? = null
    private var networkPagesBridge: NetworkPagesBridge? = null
    private var hiddenFeaturesBridge: HiddenFeaturesBridge? = null
    private var modePagesBridge: ModePagesBridge? = null
    private var languageSettingsBridge: LanguageSettingsBridge? = null
    private var developerSettingsBridge: DeveloperSettingsBridge? = null
    private var httpsInspectionBridge: HttpsInspectionBridge? = null
    private var foregroundBackgroundBridge: ForegroundBackgroundBridge? = null
    private var appRulesBridge: AppRulesBridge? = null
    private var dnsPagesBridge: DnsPagesBridge? = null
    private var logModeBridge: LogModeBridge? = null
    private var logPagesBridge: LogPagesBridge? = null
    private var dataCleanupBridge: DataCleanupBridge? = null
    private var troubleshootingBridge: TroubleshootingBridge? = null
    private var tabPagesBridge: TabPagesBridge? = null
    private var rootPagesBridge: RootPagesBridge? = null
    private var automationPagesBridge: AutomationPagesBridge? = null
    private var rulesPagesBridge: RulesPagesBridge? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val attempts = CrashGuard.recordLaunch(applicationContext)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            // 「其他设置」Activity 的子入口会把目标路由带回来，由 Dart 侧启动后取走。
            intent?.getStringExtra(EXTRA_OPEN_ROUTE)?.let { route ->
                otherSettingsBridge?.setPendingRoute(route)
                intent?.removeExtra(EXTRA_OPEN_ROUTE)
            }
        }
        if (attempts > 3) {
            Thread(
                { CrashGuard.exportOnLaunchIfNeeded(applicationContext, attempts) },
                "diting-crash-recovery",
            ).apply { isDaemon = true }.start()
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        aboutBridge = AboutBridge(this).also { it.register(messenger) }
        appearanceBridge = AppearanceBridge(this).also { it.register(messenger) }
        configTransferBridge = ConfigTransferBridge(this).also { it.register(messenger) }
        otherSettingsBridge = OtherSettingsBridge(this).also { it.register(messenger) }
        networkPagesBridge = NetworkPagesBridge(this).also { it.register(messenger) }
        hiddenFeaturesBridge = HiddenFeaturesBridge(this).also { it.register(messenger) }
        modePagesBridge = ModePagesBridge(this).also { it.register(messenger) }
        languageSettingsBridge = LanguageSettingsBridge(this).also { it.register(messenger) }
        developerSettingsBridge = DeveloperSettingsBridge(this).also { it.register(messenger) }
        httpsInspectionBridge = HttpsInspectionBridge(this).also { it.register(messenger) }
        foregroundBackgroundBridge = ForegroundBackgroundBridge(this).also { it.register(messenger) }
        appRulesBridge = AppRulesBridge(this).also { it.register(messenger) }
        dnsPagesBridge = DnsPagesBridge(this).also { it.register(messenger) }
        logModeBridge = LogModeBridge(this).also { it.register(messenger) }
        logPagesBridge = LogPagesBridge(this).also { it.register(messenger) }
        dataCleanupBridge = DataCleanupBridge(this).also { it.register(messenger) }
        troubleshootingBridge = TroubleshootingBridge(this).also { it.register(messenger) }
        tabPagesBridge = TabPagesBridge(this).also { it.register(messenger) }
        rootPagesBridge = RootPagesBridge(this).also { it.register(messenger) }
        LegacyPrefsBridge(applicationContext).register(messenger)
        vpnBridge = VpnBridge(this, messenger)
        expressVpnBridge = ExpressVpnBridge(this, messenger)
        ServerBridge(applicationContext, messenger).register()
        RuleIndexBridge(applicationContext, messenger)
        RuleTestBridge(applicationContext, messenger)
        RuleImportBridge(applicationContext).register(messenger)
        BlockPauseBridge(applicationContext, messenger)
        AutomationBridge(applicationContext, messenger)
        automationPagesBridge = AutomationPagesBridge(this).also { it.register(messenger) }
        rulesPagesBridge = RulesPagesBridge(this).also { it.register(messenger) }
        FlowViewBridge(applicationContext, messenger)
        NetworkProfileBridge(applicationContext, messenger)

        AppsBridge(applicationContext).register(messenger)
        CaInspectionBridge(applicationContext).register(messenger)
        OutboundProxyBridge(this).register(messenger)
        DiagnosticsBridge(applicationContext).register(messenger)

        DnsLatencyBridge(applicationContext).register(messenger)
        platformBridge = PlatformBridge(this).also { it.register(messenger) }
        UpdateBridge(this).register(messenger)
        backgroundBridge = BackgroundBridge(this).also { it.register(messenger) }
        permissionsBridge = PermissionsBridge(this).also { it.register(messenger) }
        TileBridge(this).register(messenger)
        deepLinkBridge = DeepLinkBridge(this).also { it.register(messenger) }
        LauncherIconBridge(this).register(messenger)
        ThemeColorBridge(applicationContext).register(messenger)
        RecognitionAvatarBridge(applicationContext).register(messenger)
        RuntimeLogBridge(applicationContext).register(messenger)
        RuntimeLogBridge.restore(applicationContext)
        AutoCleanupBridge(applicationContext).register(messenger)
        TroubleshootingLogBridge(applicationContext).register(messenger)
        AutoBackupBridge(applicationContext).register(messenger)
        NotificationBridge(applicationContext).register(messenger)
        DbHealthBridge(applicationContext).register(messenger)
    }

    override fun onStart() {
        super.onStart()
        FloatingLogOverlay.setAppForeground(this, true)
    }

    override fun onStop() {
        FloatingLogOverlay.setAppForeground(this, false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        platformBridge?.reapplyRecentsPrivacy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkBridge?.handleNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_ROUTE)?.let { route ->
            otherSettingsBridge?.deliverRoute(route)
            intent.removeExtra(EXTRA_OPEN_ROUTE)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (vpnBridge?.onActivityResult(requestCode, resultCode) == true) return
        if (platformBridge?.onActivityResult(requestCode, resultCode, data) == true) return
        if (backgroundBridge?.onActivityResult(requestCode, resultCode, data) == true) return
        if (permissionsBridge?.onActivityResult(requestCode, resultCode) == true) return
        expressVpnBridge?.onActivityResult(requestCode, resultCode)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        permissionsBridge?.onRequestPermissionsResult(requestCode)
    }
}
