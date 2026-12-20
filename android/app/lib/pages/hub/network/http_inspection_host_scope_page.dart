import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/pages/hub/network/http_inspection_host_scope.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:material_ui/material_ui.dart';

class HttpInspectionHostScopePage extends StatelessWidget {
  const HttpInspectionHostScopePage({super.key});

  @override
  Widget build(BuildContext context) {
    return CommonScaffold(
      title: context.l10n.httpInspHostScopePageTitle,
      body: const PageBody(
        children: [
          SizedBox(height: 8),
          HttpInspectionHostScopeSection(),
          SizedBox(height: 24),
        ],
      ),
    );
  }
}
