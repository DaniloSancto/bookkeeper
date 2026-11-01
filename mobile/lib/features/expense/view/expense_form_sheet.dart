import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:intl/intl.dart';

import '../../../core/contract/money.dart';
import '../../../core/ui/cents_input_formatter.dart';
import '../../../core/ui/chart_palette.dart';
import '../../../core/ui/error_messages.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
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
        _MoneyField(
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
        _CategoryPicker(state: state),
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
        _PaidAtRow(paidAt: state.paidAt, onChanged: cubit.paidAtChanged),
        Theme(
          data: theme.copyWith(dividerColor: Colors.transparent),
          child: ExpansionTile(
            tilePadding: EdgeInsets.zero,
            title: const Text('Mais detalhes'),
            initiallyExpanded: state.fees != null,
            children: [
              _MoneyField(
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

class _MoneyField extends StatefulWidget {
  const _MoneyField({
    required this.initial,
    required this.label,
    required this.onChanged,
    this.autofocus = false,
    this.large = false,
  });

  final Money? initial;
  final String label;
  final ValueChanged<Money?> onChanged;
  final bool autofocus;
  final bool large;

  @override
  State<_MoneyField> createState() => _MoneyFieldState();
}

class _MoneyFieldState extends State<_MoneyField> {
  late final _controller =
      TextEditingController(text: widget.initial == null ? '' : CentsInputFormatter.format(widget.initial!));

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final style = widget.large
        ? theme.textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w700)
        : theme.textTheme.bodyLarge;
    return TextField(
      controller: _controller,
      autofocus: widget.autofocus,
      keyboardType: TextInputType.number,
      inputFormatters: [CentsInputFormatter()],
      style: style,
      onChanged: (text) => widget.onChanged(CentsInputFormatter.parse(text)),
      decoration: InputDecoration(
        labelText: widget.label,
        hintText: '0,00',
        prefixText: r'R$ ',
        prefixStyle: style,
      ),
    );
  }
}

class _CategoryPicker extends StatelessWidget {
  const _CategoryPicker({required this.state});

  final ExpenseFormState state;

  Future<void> _create(BuildContext context) async {
    final cubit = context.read<ExpenseFormCubit>();
    final controller = TextEditingController();
    final name = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Nova categoria'),
        content: TextField(
          controller: controller,
          autofocus: true,
          textCapitalization: TextCapitalization.sentences,
          decoration: const InputDecoration(hintText: 'Ex.: Mercado, Transporte'),
          onSubmitted: (value) => Navigator.pop(context, value),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(context, controller.text), child: const Text('Criar')),
        ],
      ),
    );
    controller.dispose();
    if (name != null) await cubit.createCategory(name);
  }

  @override
  Widget build(BuildContext context) {
    final cubit = context.read<ExpenseFormCubit>();
    final ids = state.categories.map((c) => c.id);
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        for (final category in state.categories)
          ChoiceChip(
            avatar: CircleAvatar(radius: 5, backgroundColor: ChartPalette.forCategory(context, category.id, ids)),
            label: Text(category.name),
            selected: state.categoryId == category.id,
            onSelected: (selected) => cubit.categoryChanged(selected ? category.id : null),
          ),
        ActionChip(
          avatar: const Icon(Icons.add, size: 18),
          label: const Text('Nova'),
          onPressed: () => _create(context),
        ),
      ],
    );
  }
}

class _PaidAtRow extends StatelessWidget {
  const _PaidAtRow({required this.paidAt, required this.onChanged});

  final DateTime paidAt;
  final ValueChanged<DateTime> onChanged;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: OutlinedButton.icon(
            icon: const Icon(Icons.calendar_today_outlined, size: 18),
            label: Text(DateFormat("d 'de' MMM 'de' y", 'pt_BR').format(paidAt)),
            onPressed: () async {
              final date = await showDatePicker(
                context: context,
                initialDate: paidAt,
                firstDate: DateTime(2000),
                lastDate: DateTime.now().add(const Duration(days: 365)),
              );
              if (date != null) {
                onChanged(DateTime(date.year, date.month, date.day, paidAt.hour, paidAt.minute, paidAt.second));
              }
            },
          ),
        ),
        const SizedBox(width: 12),
        OutlinedButton.icon(
          icon: const Icon(Icons.schedule, size: 18),
          label: Text(DateFormat.Hm('pt_BR').format(paidAt)),
          onPressed: () async {
            final time = await showTimePicker(context: context, initialTime: TimeOfDay.fromDateTime(paidAt));
            if (time != null) {
              onChanged(DateTime(paidAt.year, paidAt.month, paidAt.day, time.hour, time.minute));
            }
          },
        ),
      ],
    );
  }
}
