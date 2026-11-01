import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';

import '../../../../core/contract/money.dart';

/// Shared anatomy for the dashboard's single-series bar charts: rounded data
/// end (4px) anchored on the baseline, recessive horizontal grid, compact money
/// axis, and a tooltip in text colors on the inverse surface.
abstract final class BarStyle {
  static BorderRadius get dataEnd => const BorderRadius.vertical(top: Radius.circular(4));

  static FlGridData grid(BuildContext context) => FlGridData(
        drawVerticalLine: false,
        getDrawingHorizontalLine: (_) =>
            FlLine(color: Theme.of(context).colorScheme.outlineVariant.withValues(alpha: 0.5), strokeWidth: 1),
      );

  static AxisTitles moneyAxis(BuildContext context) => AxisTitles(
        sideTitles: SideTitles(
          showTitles: true,
          reservedSize: 52,
          getTitlesWidget: (value, meta) => value == meta.max || value == meta.min
              ? const SizedBox.shrink()
              : SideTitleWidget(
                  meta: meta,
                  child: Text(Money(value.round()).formatCompact(), style: axisLabel(context)),
                ),
        ),
      );

  static TextStyle? axisLabel(BuildContext context) => Theme.of(context)
      .textTheme
      .labelSmall
      ?.copyWith(color: Theme.of(context).colorScheme.onSurfaceVariant);

  static BarTouchData tooltip(BuildContext context, String Function(int groupIndex, double value) text) {
    final scheme = Theme.of(context).colorScheme;
    return BarTouchData(
      touchTooltipData: BarTouchTooltipData(
        getTooltipColor: (_) => scheme.inverseSurface,
        tooltipBorderRadius: BorderRadius.circular(8),
        fitInsideHorizontally: true,
        fitInsideVertically: true,
        getTooltipItem: (group, groupIndex, rod, rodIndex) => BarTooltipItem(
          text(groupIndex, rod.toY),
          TextStyle(color: scheme.onInverseSurface, fontWeight: FontWeight.w600, fontSize: 12),
        ),
      ),
    );
  }

  static const noTitles = AxisTitles();
}
