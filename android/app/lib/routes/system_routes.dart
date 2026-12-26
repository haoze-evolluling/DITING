import 'package:diting_android/pages/about/about_page.dart';
import 'package:diting_android/pages/appearance/appearance_launcher_page.dart';
import 'package:diting_android/pages/appearance/appearance_page.dart';
import 'package:diting_android/pages/system/ip_quality_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/navigator.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

abstract final class SystemPaths {
  static const theme = '/theme';
  static const dayNight = '/theme/day-night';
  static const colorStyle = '/theme/color';
  static const homeOpacity = '/theme/home-opacity';
  static const bottomBar = '/theme/bottom-bar';
  static const homeSentence = '/theme/home-sentence';
  static const notification = '/theme/notification';
  static const background = '/theme/background';
  static const feedbackMotion = '/theme/feedback-motion';

  static const launcherIcon = '/theme/launcher-icon';

  static const fontFamily = '/font-family';

  static const fontSize = '/font-size';

  static const foregroundBackground = '/settings/background';

  static const ipv6Mode = '/settings/ipv6';

  static const routeInclude = '/settings/route-include';

  static const routeExclude = '/settings/route-exclude';

  static const language = '/settings/language';

  static const developer = '/developer';
  static const sponsor = '/sponsor';

  static const ipQuality = '/ip-quality';

  static const credits = '/about/credits';
  static const updateSettings = '/about/update';
}

GoRoute _route(String path, Widget page) => GoRoute(
  path: path,
  parentNavigatorKey: rootNavigatorKey,
  pageBuilder: (context, state) => androidDefaultPage(state, page),
);

List<RouteBase> systemRoutes() => [
  _route(SystemPaths.theme, const AppearanceLauncherPage(initialScreen: appearanceInitialMain)),
  _route(SystemPaths.dayNight, const AppearanceLauncherPage(initialScreen: appearanceInitialDayNight)),
  _route(SystemPaths.colorStyle, const AppearanceLauncherPage(initialScreen: appearanceInitialColor)),
  _route(SystemPaths.homeOpacity, const AppearanceLauncherPage(initialScreen: appearanceInitialHomeOpacity)),
  _route(SystemPaths.bottomBar, const AppearanceLauncherPage(initialScreen: appearanceInitialBottomBar)),
  _route(SystemPaths.homeSentence, const AppearanceLauncherPage(initialScreen: appearanceInitialHomeSentence)),
  _route(SystemPaths.notification, const AppearanceLauncherPage(initialScreen: appearanceInitialNotification)),
  _route(SystemPaths.background, const AppearanceLauncherPage(initialScreen: appearanceInitialBackground)),
  _route(SystemPaths.feedbackMotion, const AppearanceLauncherPage(initialScreen: appearanceInitialFeedbackMotion)),
  _route(SystemPaths.launcherIcon, const AppearanceLauncherPage(initialScreen: appearanceInitialLauncherIcon)),
  _route(SystemPaths.fontFamily, const AppearanceLauncherPage(initialScreen: appearanceInitialFontFamily)),
  _route(SystemPaths.fontSize, const AppearanceLauncherPage(initialScreen: appearanceInitialFontSize)),
  _route(SystemPaths.sponsor, const AboutLauncherPage(initialScreen: 'sponsor')),
  _route(SystemPaths.ipQuality, const IpQualityPage()),
  _route(SystemPaths.credits, const AboutLauncherPage(initialScreen: 'credits')),
  _route(SystemPaths.updateSettings, const AboutLauncherPage(initialScreen: 'update')),
];
