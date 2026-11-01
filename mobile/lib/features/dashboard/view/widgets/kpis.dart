import 'package:flutter/material.dart';

import '../../domain/dashboard_summary.dart';

/// The month's headline: one number, with the change against last month as
/// plain text (more spending is not "good" or "bad" by itself, so no status color).
class HeroSpendCard extends StatelessWidget {
  const HeroSpendCard({super.key, required this.summary});

  final DashboardSummary summary;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final change = summary.changeVsPrevious;
    final onColor = theme.colorScheme.onPrimaryContainer;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
      child: Card(
        color: theme.colorScheme.primaryContainer,
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Gasto no mês', style: theme.textTheme.labelLarge?.copyWith(color: onColor)),
              const SizedBox(height: 4),
              FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: Text(
                  summary.spent.format(),
                  style: theme.textTheme.displaySmall?.copyWith(fontWeight: FontWeight.w700, color: onColor),
                ),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  if (change != null) ...[
                    Icon(
                      change > 0 ? Icons.arrow_upward : (change < 0 ? Icons.arrow_downward : Icons.remove),
                      size: 16,
                      color: onColor,
                    ),
                    const SizedBox(width: 4),
                  ],
                  Expanded(
                    child: Text(
                      change == null
                          ? 'Sem gastos no mês anterior para comparar'
                          : '${(change.abs() * 100).toStringAsFixed(0)}% '
                              '${change >= 0 ? 'acima' : 'abaixo'} de ${summary.month.previous.shortLabel()} '
                              '(${summary.previousSpent.format()})',
                      style: theme.textTheme.bodyMedium?.copyWith(color: onColor),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class KpiGrid extends StatelessWidget {
  const KpiGrid({super.key, required this.summary});

  final DashboardSummary summary;

  @override
  Widget build(BuildContext context) {
    final balance = summary.balance;
    final tiles = [
      _Kpi(icon: Icons.south_west, label: 'Receitas', value: summary.income.format(), hint: 'Sem empréstimos'),
      _Kpi(
        icon: balance.isNegative ? Icons.warning_amber_rounded : Icons.savings_outlined,
        label: 'Saldo',
        value: balance.format(),
        hint: balance.isNegative ? 'Gastou mais do que recebeu' : 'Receitas − gastos',
      ),
      _Kpi(icon: Icons.today_outlined, label: 'Média diária', value: summary.dailyAverage.format()),
      _Kpi(
        icon: Icons.receipt_outlined,
        label: 'Lançamentos',
        value: '${summary.expenseCount}',
        hint: summary.fees.isZero ? null : '${summary.fees.format()} em tarifas',
      ),
    ];
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
      child: LayoutBuilder(
        builder: (context, constraints) {
          final columns = constraints.maxWidth >= 600 ? 4 : 2;
          final width = (constraints.maxWidth - 12 * (columns - 1)) / columns;
          return Wrap(
            spacing: 12,
            runSpacing: 12,
            children: [for (final tile in tiles) SizedBox(width: width, child: tile)],
          );
        },
      ),
    );
  }
}

class _Kpi extends StatelessWidget {
  const _Kpi({required this.icon, required this.label, required this.value, this.hint});

  final IconData icon;
  final String label;
  final String value;
  final String? hint;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.colorScheme.onSurfaceVariant;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(icon, size: 16, color: muted),
                const SizedBox(width: 6),
                Flexible(
                  child: Text(label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: theme.textTheme.labelMedium?.copyWith(color: muted)),
                ),
              ],
            ),
            const SizedBox(height: 6),
            FittedBox(
              fit: BoxFit.scaleDown,
              alignment: Alignment.centerLeft,
              child: Text(value, style: theme.textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w600)),
            ),
            Text(hint ?? ' ',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: theme.textTheme.labelSmall?.copyWith(color: muted)),
          ],
        ),
      ),
    );
  }
}
