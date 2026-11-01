import 'package:flutter/material.dart';

import '../period/year_month.dart';

class MonthSwitcher extends StatelessWidget {
  const MonthSwitcher({super.key, required this.month, required this.onChanged});

  final YearMonth month;
  final ValueChanged<YearMonth> onChanged;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final isCurrent = month == YearMonth.now();
    final label = month.label();
    return Row(
      children: [
        IconButton(
          tooltip: 'Mês anterior',
          icon: const Icon(Icons.chevron_left),
          onPressed: () => onChanged(month.previous),
        ),
        Expanded(
          child: InkWell(
            borderRadius: BorderRadius.circular(12),
            onTap: isCurrent ? null : () => onChanged(YearMonth.now()),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 8),
              child: Column(
                children: [
                  Text(
                    label[0].toUpperCase() + label.substring(1),
                    style: theme.textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w600),
                  ),
                  if (!isCurrent)
                    Text('Toque para voltar ao mês atual',
                        style: theme.textTheme.labelSmall?.copyWith(color: theme.colorScheme.onSurfaceVariant)),
                ],
              ),
            ),
          ),
        ),
        IconButton(
          tooltip: 'Próximo mês',
          icon: const Icon(Icons.chevron_right),
          onPressed: () => onChanged(month.next),
        ),
      ],
    );
  }
}
