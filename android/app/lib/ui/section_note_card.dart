import 'package:diting_android/ui/card.dart';
import 'package:diting_android/ui/color.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:material_ui/material_ui.dart';

/// Tones for a card-hosted note. The tone colours the leading glyph only;
/// the text stays in the regular supporting-text colour for readability.
enum SectionNoteTone { neutral, info, success, warning, error }

/// A non-interactive card that hosts supporting text inside the card surface.
///
/// Use [compact] for one-line metadata such as counts; regular notes keep the
/// standard card tap target so they match the surrounding grouped cards.
class SectionNoteCard extends StatelessWidget {
  const SectionNoteCard({
    super.key,
    required this.text,
    this.tone = SectionNoteTone.neutral,
    this.glyph,
    this.compact = false,
    this.textAlign = TextAlign.start,
    this.margin = const EdgeInsets.fromLTRB(16, 8, 16, 0),
  });

  final String text;
  final SectionNoteTone tone;
  final IconData? glyph;
  final bool compact;
  final TextAlign textAlign;
  final EdgeInsets margin;

  @override
  Widget build(BuildContext context) {
    if (text.isEmpty) return const SizedBox.shrink();

    final accent = _accentOf(context);
    final content = Text(
      text,
      style: AppTextRole.supportingText.of(context),
      textAlign: textAlign,
    );
    final glyph = this.glyph;
    return Padding(
      padding: margin * 1.mAp(context),
      child: CommonCard(
        inert: true,
        minimum: compact ? const BoxConstraints(minHeight: 0) : null,
        tapTarget: compact ? Size.zero : null,
        padding:
            EdgeInsets.symmetric(horizontal: 16, vertical: compact ? 8 : 12) *
            1.mAp(context),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: glyph == null ? 0 : (compact ? 8 : 10) * 1.mAp(context),
          children: [
            if (glyph != null)
              Padding(
                padding: EdgeInsets.only(top: compact ? 1 : 2) * 1.mAp(context),
                child: Icon(
                  glyph,
                  size: (compact ? 16 : 18) * 1.mAp(context),
                  color: accent ?? context.colorScheme.onSurfaceVariant,
                ),
              ),
            Expanded(child: content),
          ],
        ),
      ),
    );
  }

  Color? _accentOf(BuildContext context) {
    final colorScheme = context.colorScheme;
    return switch (tone) {
      SectionNoteTone.neutral => null,
      SectionNoteTone.info => colorScheme.primary,
      SectionNoteTone.success => colorScheme.success,
      SectionNoteTone.warning => colorScheme.warning,
      SectionNoteTone.error => colorScheme.error,
    };
  }
}
