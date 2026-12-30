import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:intl/intl.dart';

import '../../../core/ui/error_messages.dart';
import '../../../core/ui/money_field.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../../category/view/category_picker.dart';
import '../cubit/income_form_cubit.dart';
import '../data/dto/income_dto.dart';
import '../data/income_repository.dart';

enum IncomeFormResult { saved, deleteRequested }

class IncomeFormSheet extends StatelessWidget {
  const IncomeFormSheet._();

  static Future<IncomeFormResult?> show(
    BuildContext context, {
    required List<CategoryResponse> categories,
    IncomeResponse? income,
  }) {
    final incomes = context.read<IncomeRepository>();
    final categoryRepository = context.read<CategoryRepository>();
    return showModalBottomSheet<IncomeFormResult>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      showDragHandle: true,
      builder: (_) => BlocProvider(
        create: (_) => IncomeFormCubit(
          incomes: incomes,
          categories: categoryRepository,
          availableCategories: categories,
          original: income,
        ),
        child: const IncomeFormSheet._(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return BlocListener<IncomeFormCubit, IncomeFormState>(
      listenWhen: (previous, current) => current.status == FormStatus.saved,
      listener: (context, _) => Navigator.pop(context, IncomeFormResult.saved),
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

  Future<void> _pickDate(BuildContext context, DateTime? current) async {
    final cubit = context.read<IncomeFormCubit>();
    final date = await showDatePicker(
      context: context,
      initialDate: current ?? DateTime.now(),
      firstDate: DateTime(2000),
      lastDate: DateTime.now().add(const Duration(days: 365)),
    );
    if (date != null) cubit.receivedOnChanged(date);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final cubit = context.read<IncomeFormCubit>();
    final state = context.watch<IncomeFormCubit>().state;
    final receivedOn = state.receivedOn;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(state.isEditing ? 'Editar receita' : 'Nova receita', style: theme.textTheme.titleLarge),
        const SizedBox(height: 16),
        MoneyField(
          initial: state.amount,
          autofocus: !state.isEditing,
          large: true,
          enabled: !state.isLoan,
          label: 'Valor',
          onChanged: cubit.amountChanged,
        ),
        const SizedBox(height: 12),
        TextFormField(
          initialValue: state.source,
          onChanged: cubit.sourceChanged,
          textCapitalization: TextCapitalization.sentences,
          decoration: const InputDecoration(
            labelText: 'De onde veio',
            hintText: 'Ex.: Salário, Freela',
            prefixIcon: Icon(Icons.notes),
          ),
        ),
        const SizedBox(height: 12),
        OutlinedButton.icon(
          icon: const Icon(Icons.calendar_today_outlined, size: 18),
          label: Text(receivedOn == null ? 'Sem data' : DateFormat("d 'de' MMM 'de' y", 'pt_BR').format(receivedOn)),
          onPressed: state.isLoan ? null : () => _pickDate(context, receivedOn),
        ),
        if (state.isLoan) ...[
          const SizedBox(height: 8),
          Text('Valor e data vêm do empréstimo e não podem ser alterados aqui.', style: theme.textTheme.bodySmall),
        ],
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
        if (state.error != null) ...[
          Text(describeError(state.error!), style: TextStyle(color: theme.colorScheme.error)),
          const SizedBox(height: 12),
        ],
        FilledButton(
          onPressed: state.canSave ? cubit.save : null,
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
          child: state.status == FormStatus.saving
              ? const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5))
              : Text(state.isEditing ? 'Salvar alterações' : 'Adicionar receita'),
        ),
        if (state.isEditing) ...[
          const SizedBox(height: 8),
          TextButton.icon(
            onPressed: () => Navigator.pop(context, IncomeFormResult.deleteRequested),
            icon: Icon(Icons.delete_outline, color: theme.colorScheme.error),
            label: Text('Excluir receita', style: TextStyle(color: theme.colorScheme.error)),
          ),
        ],
      ],
    );
  }
}
