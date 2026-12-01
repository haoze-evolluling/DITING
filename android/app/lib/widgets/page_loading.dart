import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// Centered loading state for a page: spinner plus a short label.
class PageLoading extends StatelessWidget {
  const PageLoading({super.key, required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        spacing: 12,
        children: [
          const CommonCircleLoading.page(),
          Text(
            label,
            style: AppTextRole.body
                .of(context)
                .copyWith(color: context.colorScheme.onSurfaceVariant),
          ),
        ],
      ),
    );
  }
}
