import 'package:diting_android/data/native/apps_bridge.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_icon_avatar.dart';
import 'package:diting_android/widgets/app_list_error_state.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class InstalledAppRow extends StatelessWidget {
  const InstalledAppRow({
    super.key,
    required this.app,
    this.trailing,
    this.onTap,
  });

  final InstalledApp app;
  final Widget? trailing;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    return ListItem(
      leading: AppIconAvatar(packageName: app.packageName),
      title: Text(app.label, maxLines: 1, overflow: TextOverflow.ellipsis),
      subtitle: Text(
        app.packageName,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
      trailing: trailing,
      onTap: onTap,
    );
  }
}

/// Slivers for an installed-app list: an optional header and search field,
/// the loading/error state, the filtered rows, and an optional footer.
List<Widget> installedAppsSlivers({
  required AsyncValue<InstalledAppsSnapshot> snapshot,
  required List<InstalledApp> apps,
  required List<InstalledApp> visible,
  required String title,
  required String emptyLabel,
  required String noMatchLabel,
  required NullableIndexedWidgetBuilder itemBuilder,
  Widget? header,
  Widget? search,
  Widget? footer,
}) {
  final error = snapshot.value?.error;
  final ready = !snapshot.isLoading && error == null;
  return [
    SliverToBoxAdapter(
      child: Column(
        children: [
          ?header,
          ?search,
          if (snapshot.isLoading)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 48),
              child: Center(child: CommonCircleLoading()),
            )
          else if (error != null)
            AppListErrorState(error: error),
        ],
      ),
    ),
    if (ready)
      ...lazySectionOrEmpty(
        title: title,
        itemCount: visible.length,
        empty: AppListEmptyState(
          label: apps.isEmpty ? emptyLabel : noMatchLabel,
          illustration: apps.isEmpty
              ? NullStatusIllustration.apps
              : NullStatusIllustration.search,
        ),
        itemBuilder: itemBuilder,
      ),
    if (footer != null)
      SliverToBoxAdapter(child: footer)
    else
      const SliverToBoxAdapter(child: SizedBox(height: 24)),
  ];
}
