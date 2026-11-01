import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';

import '../../../../core/contract/money.dart';
import '../../../../core/ui/chart_palette.dart';
import '../../domain/dashboard_summary.dart';
import 'bar_style.dart';

/// Spending per day of the month, with the daily average as a reference line.
class DailyChart extends StatelessWidget {
  const DailyChart({super.key, required this.summary});

  final DashboardSummary summary;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = ChartPalette.primary(context);
    final daily = summary.daily;
    final maxCents = daily.fold(0, (max, m) => m.cents > max ? m.cents : max);
    final average = summary.dailyAverage.cents.toDouble();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SizedBox(
          height: 180,
          child: BarChart(
            BarChartData(
              maxY: maxCents == 0 ? 100 : maxCents * 1.15,
              alignment: BarChartAlignment.spaceBetween,
              gridData: BarStyle.grid(context),
              borderData: FlBorderData(show: false),
              extraLinesData: ExtraLinesData(horizontalLines: [
                if (average > 0)
                  HorizontalLine(
                    y: average,
                    color: theme.colorScheme.onSurfaceVariant,
                    strokeWidth: 1,
                    dashArray: [4, 4],
                  ),
              ]),
              barTouchData: BarStyle.tooltip(
                context,
                (i, value) => 'Dia ${i + 1}\n${Money(value.round()).format()}',
              ),
              titlesData: FlTitlesData(
                topTitles: BarStyle.noTitles,
                rightTitles: BarStyle.noTitles,
                leftTitles: BarStyle.moneyAxis(context),
                bottomTitles: AxisTitles(
                  sideTitles: SideTitles(
                    showTitles: true,
                    reservedSize: 24,
                    getTitlesWidget: (value, meta) {
                      final day = value.toInt() + 1;
                      return day == 1 || day % 5 == 0
                          ? SideTitleWidget(meta: meta, child: Text('$day', style: BarStyle.axisLabel(context)))
                          : const SizedBox.shrink();
                    },
                  ),
                ),
              ),
              barGroups: [
                for (var i = 0; i < daily.length; i++)
                  BarChartGroupData(
                    x: i,
                    barRods: [
                      BarChartRodData(
                        toY: daily[i].cents.toDouble(),
                        width: 6,
                        borderRadius: BarStyle.dataEnd,
                        color: color,
                      ),
                    ],
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            SizedBox(
              width: 18,
              child: Divider(color: theme.colorScheme.onSurfaceVariant, thickness: 1),
            ),
            const SizedBox(width: 6),
            Flexible(
              child: Text('Média diária: ${summary.dailyAverage.format()}',
                  overflow: TextOverflow.ellipsis,
                  style: theme.textTheme.bodySmall?.copyWith(color: theme.colorScheme.onSurfaceVariant)),
            ),
          ],
        ),
      ],
    );
  }
}
