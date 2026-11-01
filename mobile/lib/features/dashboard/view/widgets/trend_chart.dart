import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';

import '../../../../core/contract/money.dart';
import '../../../../core/ui/chart_palette.dart';
import '../../domain/dashboard_summary.dart';
import 'bar_style.dart';

/// Monthly spending, oldest to newest; the selected month is the solid bar.
class TrendChart extends StatelessWidget {
  const TrendChart({super.key, required this.trend});

  final List<MonthTotal> trend;

  @override
  Widget build(BuildContext context) {
    final color = ChartPalette.primary(context);
    final maxCents = trend.fold(0, (max, m) => m.total.cents > max ? m.total.cents : max);
    return SizedBox(
      height: 200,
      child: BarChart(
        BarChartData(
          maxY: maxCents == 0 ? 100 : maxCents * 1.15,
          gridData: BarStyle.grid(context),
          borderData: FlBorderData(show: false),
          barTouchData: BarStyle.tooltip(
            context,
            (i, value) => '${trend[i].month.label()}\n${Money(value.round()).format()}',
          ),
          titlesData: FlTitlesData(
            topTitles: BarStyle.noTitles,
            rightTitles: BarStyle.noTitles,
            leftTitles: BarStyle.moneyAxis(context),
            bottomTitles: AxisTitles(
              sideTitles: SideTitles(
                showTitles: true,
                reservedSize: 28,
                getTitlesWidget: (value, meta) => SideTitleWidget(
                  meta: meta,
                  child: Text(trend[value.toInt()].month.shortLabel(), style: BarStyle.axisLabel(context)),
                ),
              ),
            ),
          ),
          barGroups: [
            for (var i = 0; i < trend.length; i++)
              BarChartGroupData(
                x: i,
                barRods: [
                  BarChartRodData(
                    toY: trend[i].total.cents.toDouble(),
                    width: 22,
                    borderRadius: BarStyle.dataEnd,
                    color: i == trend.length - 1 ? color : color.withValues(alpha: 0.4),
                  ),
                ],
              ),
          ],
        ),
      ),
    );
  }
}
