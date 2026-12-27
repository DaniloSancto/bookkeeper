import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:intl/intl.dart';

import '../../../core/contract/contract.dart';
import '../../../core/ui/chart_palette.dart';
import '../../../core/ui/error_messages.dart';
import '../../../core/ui/month_switcher.dart';
import '../../../core/ui/status_views.dart';
import '../../auth/view/account_menu_button.dart';
import '../../statement/view/statement_import_page.dart';
import '../bloc/expenses_bloc.dart';
import '../data/dto/expense_dto.dart';
import 'expense_form_sheet.dart';
import 'expense_tile.dart';

class ExpensesPage extends StatelessWidget {
  const ExpensesPage({super.key});

  Future<void> _openForm(BuildContext context, {ExpenseResponse? expense}) async {
    final bloc = context.read<ExpensesBloc>();
    final result = await ExpenseFormSheet.show(context, categories: bloc.state.categories, expense: expense);
    if (!context.mounted || result == null) return;
    switch (result) {
      case ExpenseFormResult.saved:
        bloc.add(const ExpensesRefreshed());
      case ExpenseFormResult.deleteRequested:
        await _confirmDelete(context, expense!);
    }
  }

  Future<void> _confirmDelete(BuildContext context, ExpenseResponse expense) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Excluir gasto?'),
        content: Text('${expense.description ?? 'Este gasto'} '
            '${expense.amount == null ? '' : 'de ${expense.amount!.format()} '}será removido.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancelar')),
          FilledButton.tonal(onPressed: () => Navigator.pop(context, true), child: const Text('Excluir')),
        ],
      ),
    );
    if (confirmed == true && context.mounted) {
      context.read<ExpensesBloc>().add(ExpenseDeleteRequested(expense));
    }
  }

  Future<void> _confirmCascade(BuildContext context, CascadeConfirmation pending) async {
    final installment = pending.problem.properties['installmentNumber'];
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        icon: const Icon(Icons.link),
        title: const Text('Gasto vinculado a empréstimo'),
        content: Text(installment == null
            ? 'Este gasto é o pagamento de uma parcela de empréstimo. Excluí-lo reabre a parcela.'
            : 'Este gasto é o pagamento da parcela $installment de um empréstimo. '
                'Excluí-lo marca a parcela como não paga novamente.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Excluir e reabrir parcela')),
        ],
      ),
    );
    if (!context.mounted) return;
    final bloc = context.read<ExpensesBloc>();
    bloc.add(confirmed == true
        ? ExpenseDeleteRequested(pending.expense, cascade: true)
        : const ExpenseCascadeDismissed());
  }

  /// Picks a bank statement or card bill PDF and opens its review; imported records show up on return.
  Future<void> _importStatement(BuildContext context) async {
    final file = await FilePicker.pickFile(type: FileType.custom, allowedExtensions: const ['pdf']);
    if (file == null || !context.mounted) return;
    final bytes = await file.readAsBytes();
    if (!context.mounted) return;
    final result = await Navigator.push(
        context, StatementImportPage.route(UploadFile(bytes: bytes, filename: file.name)));
    if (result == null || !context.mounted) return;
    context.read<ExpensesBloc>().add(const ExpensesRefreshed());
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(importSummary(result))));
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Gastos'), actions: [
        IconButton(
          tooltip: 'Importar extrato ou fatura',
          icon: const Icon(Icons.upload_file_outlined),
          onPressed: () => _importStatement(context),
        ),
        const AccountMenuButton(),
      ]),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => _openForm(context),
        icon: const Icon(Icons.add),
        label: const Text('Novo gasto'),
      ),
      body: MultiBlocListener(
        listeners: [
          BlocListener<ExpensesBloc, ExpensesState>(
            listenWhen: (previous, current) =>
                current.pendingCascade != null && previous.pendingCascade != current.pendingCascade,
            listener: (context, state) => _confirmCascade(context, state.pendingCascade!),
          ),
          BlocListener<ExpensesBloc, ExpensesState>(
            listenWhen: (previous, current) => current.actionError != null && previous.actionError != current.actionError,
            listener: (context, state) => ScaffoldMessenger.of(context)
                .showSnackBar(SnackBar(content: Text(describeError(state.actionError!)))),
          ),
          BlocListener<ExpensesBloc, ExpensesState>(
            // A delete shrinks a loaded list in place; loads always pass through `loading` first.
            listenWhen: (previous, current) =>
                previous.status == ExpensesStatus.success &&
                current.status == ExpensesStatus.success &&
                previous.month == current.month &&
                current.expenses.length < previous.expenses.length,
            listener: (context, state) =>
                ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Gasto excluído'))),
          ),
        ],
        child: BlocBuilder<ExpensesBloc, ExpensesState>(
          builder: (context, state) {
            final bloc = context.read<ExpensesBloc>();
            final categoryIds = state.categories.map((c) => c.id);
            final days = state.days;
            return RefreshIndicator(
              onRefresh: () async {
                bloc.add(const ExpensesRefreshed());
                await bloc.stream.firstWhere((s) => s.status != ExpensesStatus.loading);
              },
              child: CustomScrollView(
                physics: const AlwaysScrollableScrollPhysics(),
                slivers: [
                  SliverToBoxAdapter(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 8),
                      child: MonthSwitcher(month: state.month, onChanged: (m) => bloc.add(ExpensesMonthChanged(m))),
                    ),
                  ),
                  SliverToBoxAdapter(
                    child: state.status == ExpensesStatus.loading
                        ? const LinearProgressIndicator(minHeight: 2)
                        : const SizedBox(height: 2),
                  ),
                  SliverToBoxAdapter(child: _SummaryCard(state: state)),
                  SliverToBoxAdapter(child: _Filters(state: state)),
                  if (state.status == ExpensesStatus.failure && state.expenses.isEmpty)
                    SliverFillRemaining(
                      hasScrollBody: false,
                      child: ErrorView(error: state.error, onRetry: () => bloc.add(const ExpensesRefreshed())),
                    )
                  else if (state.status == ExpensesStatus.success && days.isEmpty)
                    SliverFillRemaining(
                      hasScrollBody: false,
                      child: state.expenses.isEmpty
                          ? EmptyView(
                              icon: Icons.receipt_long_outlined,
                              title: 'Nenhum gasto neste mês',
                              body: 'Toque em "Novo gasto" para registrar o primeiro.',
                            )
                          : EmptyView(
                              icon: Icons.filter_alt_off_outlined,
                              title: 'Nada encontrado',
                              body: 'Nenhum gasto corresponde à busca ou ao filtro.',
                              action: TextButton(
                                onPressed: () => bloc
                                  ..add(const ExpensesQueryChanged(''))
                                  ..add(const ExpensesCategoryFilterChanged(null)),
                                child: const Text('Limpar filtros'),
                              ),
                            ),
                    )
                  else
                    for (final day in days) ...[
                      SliverToBoxAdapter(child: _DayHeader(day: day)),
                      SliverList.list(
                        children: [
                          for (final expense in day.expenses)
                            ExpenseTile(
                              expense: expense,
                              category: state.categoryOf(expense),
                              categoryIds: categoryIds,
                              onTap: () => _openForm(context, expense: expense),
                              onDelete: () => _confirmDelete(context, expense),
                            ),
                        ],
                      ),
                    ],
                  const SliverToBoxAdapter(child: SizedBox(height: 96)),
                ],
              ),
            );
          },
        ),
      ),
    );
  }
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({required this.state});

  final ExpensesState state;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final filtered = state.query.trim().isNotEmpty || state.categoryFilter != null;
    final count = state.visible.length;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
      child: Card(
        color: theme.colorScheme.primaryContainer,
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(filtered ? 'Total filtrado' : 'Total do mês',
                        style: theme.textTheme.labelLarge?.copyWith(color: theme.colorScheme.onPrimaryContainer)),
                    const SizedBox(height: 4),
                    FittedBox(
                      fit: BoxFit.scaleDown,
                      alignment: Alignment.centerLeft,
                      child: Text(
                        state.total.format(),
                        style: theme.textTheme.headlineMedium?.copyWith(
                          fontWeight: FontWeight.w700,
                          color: theme.colorScheme.onPrimaryContainer,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              Column(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Text('$count', style: theme.textTheme.titleLarge?.copyWith(color: theme.colorScheme.onPrimaryContainer)),
                  Text(count == 1 ? 'lançamento' : 'lançamentos',
                      style: theme.textTheme.labelMedium?.copyWith(color: theme.colorScheme.onPrimaryContainer)),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Filters extends StatelessWidget {
  const _Filters({required this.state});

  final ExpensesState state;

  @override
  Widget build(BuildContext context) {
    final bloc = context.read<ExpensesBloc>();
    final categoryIds = state.categories.map((c) => c.id);
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
          child: _SearchField(query: state.query, onChanged: (q) => bloc.add(ExpensesQueryChanged(q))),
        ),
        if (state.categories.isNotEmpty)
          SizedBox(
            height: 48,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 16),
              children: [
                ChoiceChip(
                  label: const Text('Todas'),
                  selected: state.categoryFilter == null,
                  onSelected: (_) => bloc.add(const ExpensesCategoryFilterChanged(null)),
                ),
                for (final category in state.categories) ...[
                  const SizedBox(width: 8),
                  ChoiceChip(
                    avatar: CircleAvatar(
                        radius: 5, backgroundColor: ChartPalette.forCategory(context, category.id, categoryIds)),
                    label: Text(category.name),
                    selected: state.categoryFilter == category.id,
                    onSelected: (selected) =>
                        bloc.add(ExpensesCategoryFilterChanged(selected ? category.id : null)),
                  ),
                ],
              ],
            ),
          ),
      ],
    );
  }
}

class _SearchField extends StatefulWidget {
  const _SearchField({required this.query, required this.onChanged});

  final String query;
  final ValueChanged<String> onChanged;

  @override
  State<_SearchField> createState() => _SearchFieldState();
}

class _SearchFieldState extends State<_SearchField> {
  late final _controller = TextEditingController(text: widget.query);

  @override
  void didUpdateWidget(_SearchField oldWidget) {
    super.didUpdateWidget(oldWidget);
    // Cleared from outside (e.g. "Limpar filtros").
    if (widget.query != _controller.text) _controller.text = widget.query;
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return TextField(
      controller: _controller,
      onChanged: widget.onChanged,
      textInputAction: TextInputAction.search,
      decoration: InputDecoration(
        hintText: 'Buscar por descrição, local ou categoria',
        prefixIcon: const Icon(Icons.search),
        isDense: true,
        suffixIcon: widget.query.isEmpty
            ? null
            : IconButton(
                tooltip: 'Limpar busca',
                icon: const Icon(Icons.close),
                onPressed: () => widget.onChanged(''),
              ),
      ),
    );
  }
}

class _DayHeader extends StatelessWidget {
  const _DayHeader({required this.day});

  final ExpenseDay day;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final today = DateUtils.dateOnly(DateTime.now());
    final label = switch (today.difference(day.day).inDays) {
      0 => 'Hoje',
      1 => 'Ontem',
      _ => toBeginningOfSentenceCase(DateFormat("EEEE, d 'de' MMMM", 'pt_BR').format(day.day)),
    };
    final style = theme.textTheme.labelLarge?.copyWith(color: theme.colorScheme.onSurfaceVariant);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
      child: Row(
        children: [
          Expanded(child: Text(label, style: style)),
          Text(day.total.format(), style: style),
        ],
      ),
    );
  }
}
