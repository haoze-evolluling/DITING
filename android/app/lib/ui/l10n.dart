// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:flutter/widgets.dart';

abstract class UiLocalizations {
  static UiLocalizations of(BuildContext context) {
    final localizations = Localizations.of<UiLocalizations>(
      context,
      UiLocalizations,
    );
    assert(
      localizations != null,
      'No UiLocalizations found. Add the app delegate to localizationsDelegates.',
    );
    return localizations!;
  }

  String get back;

  String get cancel;

  String get clearSearch;

  String get close;

  String get hidePassword;

  String get more;

  String get noSearchResults;

  String get reset;

  String get search;

  String get select;

  String get showLess;

  String get showMore;

  String get showPassword;

  String get sort;

  String get submit;
}
