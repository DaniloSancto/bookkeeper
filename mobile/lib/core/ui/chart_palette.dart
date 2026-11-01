import 'package:flutter/material.dart';

/// Categorical palette (validated for color-vision deficiency, light and dark
/// steps of the same hues). Hues are assigned in this fixed order and never
/// cycled: entities past the last slot fold into [other].
abstract final class ChartPalette {
  static const _light = [
    Color(0xFF2A78D6), // blue
    Color(0xFFEB6834), // orange
    Color(0xFF1BAF7A), // aqua
    Color(0xFFEDA100), // yellow
    Color(0xFFE87BA4), // magenta
    Color(0xFF008300), // green
    Color(0xFF6250D6), // violet
  ];

  static const _dark = [
    Color(0xFF3987E5),
    Color(0xFFD95926),
    Color(0xFF199E70),
    Color(0xFFC98500),
    Color(0xFFD55181),
    Color(0xFF008300),
    Color(0xFF9085E9),
  ];

  static const slots = 7;

  static Color other(BuildContext context) =>
      Theme.of(context).brightness == Brightness.dark ? const Color(0xFF6E6D68) : const Color(0xFFA9A8A2);

  static Color slot(BuildContext context, int index) {
    final ramp = Theme.of(context).brightness == Brightness.dark ? _dark : _light;
    return index >= 0 && index < ramp.length ? ramp[index] : other(context);
  }

  /// Single-series charts (one measure over time) use slot 1 only.
  static Color primary(BuildContext context) => slot(context, 0);

  /// Color follows the category, not its rank: the slot comes from the
  /// category's position among the user's categories ordered by id, so a
  /// filter or a different month never repaints it.
  static Color forCategory(BuildContext context, int? categoryId, Iterable<int> allCategoryIds) {
    if (categoryId == null) return other(context);
    final ordered = allCategoryIds.toList()..sort();
    return slot(context, ordered.indexOf(categoryId));
  }
}
