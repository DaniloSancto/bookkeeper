import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../category/data/dto/category_dto.dart';
import '../../category/view/category_avatar.dart';
import '../data/dto/income_dto.dart';

class IncomeTile extends StatelessWidget {
  const IncomeTile({
    super.key,
    required this.income,
    required this.category,
    required this.categoryIds,
    required this.onTap,
    required this.onDelete,
  });

  final IncomeResponse income;
  final CategoryResponse? category;
  final Iterable<int> categoryIds;
  final VoidCallback onTap;

  /// Asks for confirmation; the list updates from the cubit, not from the swipe.
  final Future<void> Function() onDelete;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final details = [
      if (income.receivedOn != null) DateFormat("d 'de' MMM", 'pt_BR').format(income.receivedOn!),
      income.isLoan ? 'Empréstimo' : category?.name ?? 'Sem categoria',
    ].join(' · ');

    return Dismissible(
      key: ValueKey(income.id),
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
        title: Text(income.source ?? category?.name ?? 'Receita sem descrição',
            maxLines: 1, overflow: TextOverflow.ellipsis),
        subtitle: Text(details, maxLines: 1, overflow: TextOverflow.ellipsis),
        trailing: Text(
          income.amount?.format() ?? '—',
          style: theme.textTheme.titleSmall?.copyWith(
            fontWeight: FontWeight.w600,
            color: income.isLoan ? theme.colorScheme.onSurfaceVariant : theme.colorScheme.primary,
          ),
        ),
      ),
    );
  }
}
