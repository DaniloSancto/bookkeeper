import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/ui/date_fields.dart';
import '../../../core/ui/error_messages.dart';
import '../../../core/ui/money_field.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../../category/view/category_picker.dart';
import '../cubit/expense_form_cubit.dart';
import '../data/dto/expense_dto.dart';
import '../data/expense_repository.dart';
import 'expense_tile.dart';

enum ExpenseFormResult { saved, deleteRequested }

class ExpenseFormSheet extends StatelessWidget {
  const ExpenseFormSheet._();

  static Future<ExpenseFormResult?> show(
    BuildContext context, {
    required List<CategoryResponse> categories,
    ExpenseResponse? expense,
  }) {
    final expenses = context.read<ExpenseRepository>();
    final categoryRepository = context.read<CategoryRepository>();
    return showModalBottomSheet<ExpenseFormResult>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      showDragHandle: true,
      builder: (_) => BlocProvider(
        create: (_) => ExpenseFormCubit(
          expenses: expenses,
          categories: categoryRepository,
          availableCategories: categories,
          original: expense,
        ),
        child: const ExpenseFormSheet._(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return BlocListener<ExpenseFormCubit, ExpenseFormState>(
      listenWhen: (previous, current) => current.status == FormStatus.saved,
      listener: (context, _) => Navigator.pop(context, ExpenseFormResult.saved),
      child: Padding(
        padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
        child: const SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(20, 0, 20, 20),
          child: _FormBody(),
        ),
      ),
    );
  }
}

class _FormBody extends StatelessWidget {
  const _FormBody();

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final cubit = context.read<ExpenseFormCubit>();
    final state = context.watch<ExpenseFormCubit>().state;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(state.isEditing ? 'Editar gasto' : 'Novo gasto', style: theme.textTheme.titleLarge),
        const SizedBox(height: 16),
        MoneyField(
          initial: state.amount,
          autofocus: !state.isEditing,
          large: true,
          label: 'Valor',
          onChanged: cubit.amountChanged,
        ),
        const SizedBox(height: 20),
        Text('Forma de pagamento', style: theme.textTheme.labelLarge),
        const SizedBox(height: 8),
        SegmentedButton<PaymentType>(
          segments: [
            for (final type in PaymentType.values)
              ButtonSegment(value: type, label: Text(type.label), icon: Icon(paymentIcon(type))),
          ],
          selected: {?state.paymentType},
          emptySelectionAllowed: true,
          showSelectedIcon: false,
          onSelectionChanged: (selection) => cubit.paymentTypeChanged(selection.firstOrNull),
        ),
        const SizedBox(height: 20),
        Text('Categoria', style: theme.textTheme.labelLarge),
        const SizedBox(height: 8),
        CategoryPicker(
          categories: state.categories,
          selectedId: state.categoryId,
          onChanged: cubit.categoryChanged,
          onCreate: cubit.createCategory,
        ),
        const SizedBox(height: 20),
        TextFormField(
          initialValue: state.description,
          onChanged: cubit.descriptionChanged,
          textCapitalization: TextCapitalization.sentences,
          decoration: const InputDecoration(labelText: 'Descrição', prefixIcon: Icon(Icons.notes)),
        ),
        const SizedBox(height: 12),
        TextFormField(
          initialValue: state.location,
          onChanged: cubit.locationChanged,
          textCapitalization: TextCapitalization.words,
          decoration: const InputDecoration(labelText: 'Local', prefixIcon: Icon(Icons.place_outlined)),
        ),
        const SizedBox(height: 12),
        DateTimeRow(value: state.paidAt, onChanged: cubit.paidAtChanged),
        Theme(
          data: theme.copyWith(dividerColor: Colors.transparent),
          child: ExpansionTile(
            tilePadding: EdgeInsets.zero,
            title: const Text('Mais detalhes'),
            initiallyExpanded: state.fees != null,
            children: [
              MoneyField(
                initial: state.fees,
                label: 'Tarifas / juros (opcional)',
                onChanged: cubit.feesChanged,
              ),
            ],
          ),
        ),
        if (state.error != null) ...[
          Text(describeError(state.error!), style: TextStyle(color: theme.colorScheme.error)),
          const SizedBox(height: 12),
        ],
        FilledButton(
          onPressed: state.canSave ? cubit.save : null,
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
          child: state.status == FormStatus.saving
              ? const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5))
              : Text(state.isEditing ? 'Salvar alterações' : 'Adicionar gasto'),
        ),
        if (state.isEditing) ...[
          const SizedBox(height: 8),
          TextButton.icon(
            onPressed: () => Navigator.pop(context, ExpenseFormResult.deleteRequested),
            icon: Icon(Icons.delete_outline, color: theme.colorScheme.error),
            label: Text('Excluir gasto', style: TextStyle(color: theme.colorScheme.error)),
          ),
        ],
      ],
    );
  }
}
