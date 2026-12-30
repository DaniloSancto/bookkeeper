import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../category/data/dto/category_dto.dart';
import '../../category/view/category_avatar.dart';
import '../data/dto/expense_dto.dart';

IconData paymentIcon(PaymentType? type) => switch (type) {
      PaymentType.debit => Icons.account_balance_outlined,
      PaymentType.credit => Icons.credit_card,
      PaymentType.pix => Icons.pix,
      null => Icons.payments_outlined,
    };

class ExpenseTile extends StatelessWidget {
  const ExpenseTile({
    super.key,
    required this.expense,
    required this.category,
    required this.categoryIds,
    required this.onTap,
    required this.onDelete,
  });

  final ExpenseResponse expense;
  final CategoryResponse? category;
  final Iterable<int> categoryIds;
  final VoidCallback onTap;

  /// Asks for confirmation; the list updates from the bloc, not from the swipe.
  final Future<void> Function() onDelete;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final title = expense.description ?? expense.location ?? category?.name ?? 'Gasto sem descrição';
    final details = [
      category?.name ?? 'Sem categoria',
      if (expense.description != null && expense.location != null) expense.location!,
      if (expense.paidAt != null) DateFormat.Hm('pt_BR').format(expense.paidAt!),
    ].join(' · ');

    return Dismissible(
      key: ValueKey(expense.id),
      direction: DismissDirection.endToStart,
      confirmDismiss: (_) async {
        await onDelete();
        return false;
      },
      background: Container(
        alignment: Alignment.centerRight,
        padding: const EdgeInsets.only(right: 24),
        color: theme.colorScheme.errorContainer,
        child: Icon(Icons.delete_outline, color: theme.colorScheme.onErrorContainer),
      ),
      child: ListTile(
        onTap: onTap,
        contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 2),
        leading: CategoryAvatar(category: category, categoryIds: categoryIds),
        title: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis),
        subtitle: Text(details, maxLines: 1, overflow: TextOverflow.ellipsis),
        trailing: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          crossAxisAlignment: CrossAxisAlignment.end,
          children: [
            Text(
              expense.amount?.format() ?? '—',
              style: theme.textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w600),
            ),
            Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (expense.fees != null && !expense.fees!.isZero)
                  Text('+${expense.fees!.format()} tarifa  ',
                      style: theme.textTheme.labelSmall?.copyWith(color: theme.colorScheme.onSurfaceVariant)),
                Tooltip(
                  message: expense.paymentType?.label ?? 'Forma de pagamento não informada',
                  child: Icon(paymentIcon(expense.paymentType), size: 16, color: theme.colorScheme.onSurfaceVariant),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
