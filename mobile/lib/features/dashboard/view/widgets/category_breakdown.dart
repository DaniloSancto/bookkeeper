import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';

import '../../../../core/contract/money.dart';
import '../../../../core/ui/chart_palette.dart';
import '../../domain/dashboard_summary.dart';

class _Slice {
  const _Slice(this.label, this.total, this.share, this.color);

  final String label;
  final Money total;
  final double share;
  final Color color;
}

/// Donut of the month's spending by category plus a legend that doubles as the
/// table view (name, value, share). Categories past the palette fold into "Outros".
class CategoryBreakdown extends StatefulWidget {
  const CategoryBreakdown({super.key, required this.summary});

  final DashboardSummary summary;

  @override
  State<CategoryBreakdown> createState() => _CategoryBreakdownState();
}

class _CategoryBreakdownState extends State<CategoryBreakdown> {
  int? _touched;

  List<_Slice> _slices(BuildContext context) {
    final ids = widget.summary.categoryIds;
    final named = <_Slice>[];
    var rest = Money.zero;
    var restShare = 0.0;
    var restIsOnlyUncategorized = true;
    for (final slice in widget.summary.byCategory) {
      final slot = slice.categoryId == null ? -1 : ids.indexOf(slice.categoryId!);
      if (slot >= 0 && slot < ChartPalette.slots) {
        named.add(_Slice(slice.label, slice.total, slice.share, ChartPalette.slot(context, slot)));
      } else {
        rest += slice.total;
        restShare += slice.share;
        if (slice.categoryId != null) restIsOnlyUncategorized = false;
      }
    }
    return [
      ...named,
      if (!rest.isZero)
        _Slice(restIsOnlyUncategorized ? 'Sem categoria' : 'Outros', rest, restShare, ChartPalette.other(context)),
    ];
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final slices = _slices(context);
    final touched = _touched != null && _touched! < slices.length ? slices[_touched!] : null;
    return Column(
      children: [
        SizedBox(
          height: 200,
          child: Stack(
            alignment: Alignment.center,
            children: [
              PieChart(
                PieChartData(
                  sectionsSpace: 2,
                  centerSpaceRadius: 64,
                  startDegreeOffset: -90,
                  pieTouchData: PieTouchData(
                    touchCallback: (event, response) {
                      final index = response?.touchedSection?.touchedSectionIndex;
                      if (!event.isInterestedForInteractions) return;
                      setState(() => _touched = index == null || index < 0 ? null : index);
                    },
                  ),
                  sections: [
                    for (var i = 0; i < slices.length; i++)
                      PieChartSectionData(
                        value: slices[i].total.cents.toDouble(),
                        color: slices[i].color,
                        radius: i == _touched ? 34 : 28,
                        showTitle: false,
                        borderSide: BorderSide(color: theme.colorScheme.surfaceContainerLow, width: 2),
                      ),
                  ],
                ),
              ),
              IgnorePointer(
                child: SizedBox(
                  width: 112,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        touched?.label ?? 'Total',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: theme.textTheme.labelMedium?.copyWith(color: theme.colorScheme.onSurfaceVariant),
                      ),
                      FittedBox(
                        child: Text(
                          (touched?.total ?? widget.summary.spent).format(),
                          style: theme.textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700),
                        ),
                      ),
                      if (touched != null)
                        Text('${(touched.share * 100).toStringAsFixed(1)}%', style: theme.textTheme.labelSmall),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        for (var i = 0; i < slices.length; i++)
          InkWell(
            borderRadius: BorderRadius.circular(8),
            onTap: () => setState(() => _touched = _touched == i ? null : i),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 6, horizontal: 4),
              child: Row(
                children: [
                  Container(
                    width: 12,
                    height: 12,
                    decoration: BoxDecoration(color: slices[i].color, borderRadius: BorderRadius.circular(3)),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(slices[i].label,
                        style: theme.textTheme.bodyMedium
                            ?.copyWith(fontWeight: i == _touched ? FontWeight.w700 : FontWeight.normal)),
                  ),
                  Text(slices[i].total.format(), style: theme.textTheme.bodyMedium),
                  SizedBox(
                    width: 52,
                    child: Text(
                      '${(slices[i].share * 100).toStringAsFixed(0)}%',
                      textAlign: TextAlign.end,
                      style: theme.textTheme.bodySmall?.copyWith(color: theme.colorScheme.onSurfaceVariant),
                    ),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}
