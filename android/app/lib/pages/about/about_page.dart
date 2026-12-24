library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/mock/mock_system.dart';
import 'package:diting_android/data/native/about_bridge.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/system/app_info.dart';
import 'package:diting_android/state/config_providers_resources.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「关于」页及其全部子页面已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/about/`。
///
/// Flutter 侧只负责把主题快照、本地化文案、免责声明条款与当前更新状态下发给原生；
/// 更新检查、下载与安装仍复用 Flutter 侧既有实现，并由原生侧发起调用。
Map<String, Object?> aboutPayload(
  BuildContext context,
  ProviderContainer container, {
  String initialScreen = 'main',
}) {
  final l10n = context.l10n;
  final terms = <Map<String, Object?>>[
    for (final term in mockDisclaimerTerms(l10n))
      <String, Object?>{'title': term.title, 'content': term.content},
  ];
  final update = container.read(updateProvider);
  final zh = Localizations.maybeLocaleOf(context)?.languageCode == 'zh';
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...updateStatePayload(update),
    'initialScreen': initialScreen,
    'version': container.read(appVersionProvider).name,
    'userAgent': container.read(requestUserAgentProvider),
    'projectRepositoryUrl': projectRepositoryUrl,
    'qqGroupUri': qqGroupUri,
    'sponsorReadmeUrl': sponsorReadmeUrl,
    'flClashRepositoryUrl': flClashRepositoryUrl,
    'blockAdsRepositoryUrl': blockAdsRepositoryUrl,
    'bettboxRepositoryUrl': bettboxRepositoryUrl,
    'disclaimerTermsJson': jsonEncode(terms),
    'titleAbout': l10n.aboutTitle,
    'titleSponsor': l10n.aboutSponsor,
    'titleCredits': l10n.aboutCredits,
    'titleUpdateSettings': l10n.aboutUpdateSettings,
    'titleDisclaimer': l10n.disclaimerTitle,
    'titleSponsorList': l10n.recognitionSponsorTitle,
    'appName': l10n.aboutAppName,
    'tagline': l10n.aboutTagline,
    'aboutMore': l10n.aboutMore,
    'aboutProject': l10n.aboutProject,
    'aboutJoinQq': l10n.aboutJoinQq,
    'qqGroupLabel': l10n.aboutQqGroup(qqGroupNumber),
    'aboutSupport': l10n.aboutSupport,
    'hubSponsor': l10n.hubSponsor,
    'aboutSponsorList': l10n.aboutSponsorList,
    'aboutCreditsSection': l10n.aboutCreditsSection,
    'aboutCreditsEntry': l10n.aboutCreditsEntry,
    'aboutLegal': l10n.aboutLegal,
    'aboutDisclaimerEntry': l10n.aboutDisclaimerEntry,
    'aboutCreditsProjects': l10n.aboutCreditsProjects,
    'aboutCreditsUi': l10n.aboutCreditsUi,
    'aboutCreditsCore': l10n.aboutCreditsCore,
    'aboutCreditsBettbox': l10n.aboutCreditsBettbox,
    'aboutUpdateSection': l10n.aboutUpdateSection,
    'aboutAutoUpdate': l10n.aboutAutoUpdate,
    'aboutAutoUpdateOn': l10n.aboutAutoUpdateOn,
    'aboutAutoUpdateOff': l10n.aboutAutoUpdateOff,
    'aboutChecking': l10n.aboutChecking,
    'aboutCheckUpdate': l10n.aboutCheckUpdate,
    'aboutDownloading': l10n.aboutDownloading,
    'aboutInstall': l10n.aboutInstall,
    'aboutDownload': l10n.aboutDownload,
    'aboutCheckingRelease': l10n.aboutCheckingRelease,
    'aboutUpToDateTemplate': l10n.aboutUpToDate('{version}'),
    'versionSuffixTemplate': l10n.aboutVersionSuffix('{version}'),
    'foundVersionTemplate': l10n.aboutFoundVersion('{version}'),
    'currentSuffixTemplate': l10n.aboutCurrentSuffix('{version}'),
    'aboutNew': l10n.aboutNew,
    'aboutNewVersion': l10n.aboutNewVersion,
    'updatePackageTemplate': l10n.aboutUpdatePackage('{version}'),
    'linkCopyFallbackTemplate': l10n.aboutLinkCopyFallback('{url}'),
    'aboutInstallerFailed': l10n.aboutInstallerFailed,
    'genericRetry': zh ? '操作失败，请稍后重试' : 'Operation failed, please try again later',
    'sponsorGithub': l10n.sponsorGithub,
    'sponsorReadme': l10n.sponsorReadme,
    'sponsorReadmeCopied': l10n.sponsorReadmeCopied,
    'sponsorUsage': l10n.sponsorUsage,
    'sponsorUsageNewFeatures': l10n.sponsorUsageNewFeatures,
    'sponsorUsageBugs': l10n.sponsorUsageBugs,
    'sponsorUsageTokens': l10n.sponsorUsageTokens,
    'sponsorFreeWays': l10n.sponsorFreeWays,
    'sponsorFreeStar': l10n.sponsorFreeStar,
    'sponsorFreeIssue': l10n.sponsorFreeIssue,
    'sponsorFreePr': l10n.sponsorFreePr,
    'sponsorFreeShare': l10n.sponsorFreeShare,
    'sponsorBuyDrink': l10n.sponsorBuyDrink,
    'sponsorSupportKicker': l10n.sponsorSupportKicker,
    'sponsorNote': l10n.sponsorNote,
    'sponsorAlipay': l10n.sponsorAlipay,
    'sponsorWechat': l10n.sponsorWechat,
    'sponsorNickname': l10n.sponsorNickname,
    'sponsorScan': l10n.sponsorScan,
    'sponsorQrCodeTemplate': l10n.sponsorQrCode('{label}'),
    'sponsorClose': l10n.sponsorClose,
    'sponsorNoteShort': l10n.sponsorNoteShort,
    'disclaimerTerms': l10n.disclaimerTerms,
    'disclaimerSource': l10n.disclaimerSource,
    'disclaimerReadFirst': l10n.disclaimerReadFirst,
    'disclaimerIntro': l10n.disclaimerIntro,
    'disclaimerLawful': l10n.disclaimerLawful,
    'disclaimerFirstRun': l10n.disclaimerFirstRun,
    'disclaimerImmutable': l10n.disclaimerImmutable,
    'agreementMessage': l10n.agreementMessage,
    'recognitionSponsorSection': l10n.recognitionSponsorSection,
    'recognitionUpdated': l10n.recognitionUpdated,
    'recognitionRefresh': l10n.recognitionRefresh,
    'recognitionSortAsc': l10n.recognitionSortAsc,
    'recognitionSortDesc': l10n.recognitionSortDesc,
    'recognitionEmpty': l10n.recognitionEmpty,
    'recognitionLoadFailed': l10n.recognitionLoadFailed,
    'recognitionEmptyBody': l10n.recognitionEmptyBody,
    'recognitionLoad': l10n.recognitionLoad,
    'recognitionRetry': l10n.recognitionRetry,
    'recognitionNoMembers': l10n.recognitionNoMembers,
    'recognitionNoMembersBody': l10n.recognitionNoMembersBody,
    'recognitionRefreshShort': l10n.recognitionRefreshShort,
    'recognitionCached': l10n.recognitionCached,
    'recognitionLastUpdateTemplate': l10n.recognitionLastUpdate('{time}'),
    'recognitionCloudNote': l10n.recognitionCloudNote,
    'recognitionGithubInterrupted': l10n.recognitionGithubInterrupted,
    'recognitionGithubTimeout': l10n.recognitionGithubTimeout,
    'recognitionNetworkUnavailable': l10n.recognitionNetworkUnavailable,
    'recognitionInvalidConfigKeptTemplate': l10n.recognitionInvalidConfigKept(
      '{detail}',
    ),
    'recognitionAvatarTooLarge': l10n.recognitionAvatarTooLarge,
    'recognitionConfigTooLarge': l10n.recognitionConfigTooLarge,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

/// 启动「关于」Activity。
Future<void> openAboutPage(
  BuildContext context, {
  String initialScreen = 'main',
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(aboutBridgeProvider)
      .open(aboutPayload(context, container, initialScreen: initialScreen));
}

/// 通过路由进入关于页时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class AboutLauncherPage extends ConsumerStatefulWidget {
  const AboutLauncherPage({super.key, this.initialScreen = 'main'});

  final String initialScreen;

  @override
  ConsumerState<AboutLauncherPage> createState() => _AboutLauncherPageState();
}

class _AboutLauncherPageState extends ConsumerState<AboutLauncherPage> {
  bool _dispatched = false;
  bool _opened = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatched || !mounted) return;
    _dispatched = true;
    try {
      _opened = true;
      await openAboutPage(context, initialScreen: widget.initialScreen);
    } finally {
      _dispatched = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(nativePrefsSyncProvider, (_, _) {
      if (!mounted || !_opened) return;
      _opened = false;
      if (context.canPop()) {
        context.pop();
      } else {
        context.go('/');
      }
    });
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}
