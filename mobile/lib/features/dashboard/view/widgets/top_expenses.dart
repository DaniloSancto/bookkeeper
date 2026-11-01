import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../../expense/data/dto/expense_dto.dart';
import '../../../expense/view/expense_tile.dart';

class TopExpenses extends StatelessWidget {
  const TopExpenses({super.key, required this.expenses});

  final List<ExpenseResponse> expenses;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      children: [
        for (final (index, expense) in expenses.indexed)
          ListTile(
            contentPadding: EdgeInsets.zero,
            dense: true,
            leading: CircleAvatar(
              radius: 14,
              backgroundColor: theme.colorScheme.surfaceContainerHighest,
              child: Text('${index + 1}', style: theme.textTheme.labelMedium),
            ),
            title: Text(expense.description ?? expense.location ?? 'Gasto sem descrição',
                maxLines: 1, overflow: TextOverflow.ellipsis),
            subtitle: Row(
              children: [
                Icon(paymentIcon(expense.paymentType), size: 14, color: theme.colorScheme.onSurfaceVariant),
                const SizedBox(width: 4),
                Flexible(
                  child: Text(DateFormat("d 'de' MMM", 'pt_BR').format(expense.paidAt!),
                      overflow: TextOverflow.ellipsis),
                ),
              ],
            ),
            trailing: Text(expense.amount!.format(),
                style: theme.textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w600)),
          ),
      ],
    );
  }
}
