import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/ui/error_messages.dart';
import '../../../core/ui/month_switcher.dart';
import '../../../core/ui/status_views.dart';
import '../../auth/view/account_menu_button.dart';
import '../../statement/view/import_statement_button.dart';
import '../cubit/incomes_cubit.dart';
import '../data/dto/income_dto.dart';
import 'income_form_sheet.dart';
import 'income_tile.dart';

class IncomesPage extends StatelessWidget {
  const IncomesPage({super.key});

  Future<void> _openForm(BuildContext context, {IncomeResponse? income}) async {
    final cubit = context.read<IncomesCubit>();
    final result = await IncomeFormSheet.show(context, categories: cubit.state.categories, income: income);
    if (!context.mounted || result == null) return;
    switch (result) {
      case IncomeFormResult.saved:
        await cubit.load();
      case IncomeFormResult.deleteRequested:
        await _confirmDelete(context, income!);
    }
  }

  Future<void> _confirmDelete(BuildContext context, IncomeResponse income) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Excluir receita?'),
        content: Text('${income.source ?? 'Esta receita'} '
            '${income.amount == null ? '' : 'de ${income.amount!.format()} '}será removida.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancelar')),
          FilledButton.tonal(onPressed: () => Navigator.pop(context, true), child: const Text('Excluir')),
        ],
      ),
    );
    if (confirmed == true && context.mounted) await context.read<IncomesCubit>().delete(income);
  }

  Future<void> _confirmCascade(BuildContext context, IncomeResponse income) async {
    final cubit = context.read<IncomesCubit>();
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        icon: const Icon(Icons.link),
        title: const Text('Receita vinculada a empréstimo'),
        content: const Text('Este é o dinheiro recebido de um empréstimo. Excluí-lo apaga o empréstimo inteiro, '
            'com as parcelas e os gastos das que já foram pagas.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Excluir empréstimo')),
        ],
      ),
    );
    if (confirmed == true) {
      await cubit.delete(income, cascade: true);
    } else {
      cubit.dismissCascade();
    }
  }

  void _showMessage(BuildContext context, String text) =>
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Receitas'), actions: [
        ImportStatementButton(onImported: context.read<IncomesCubit>().load),
        const AccountMenuButton(),
      ]),
      floatingActionButton: FloatingActionButton.extended(
        // Every tab stays mounted, so the default hero tag would clash with the expenses button.
        heroTag: 'new-income',
        onPressed: () => _openForm(context),
        icon: const Icon(Icons.add),
        label: const Text('Nova receita'),
      ),
      body: MultiBlocListener(
        listeners: [
          BlocListener<IncomesCubit, IncomesState>(
            listenWhen: (previous, current) =>
                current.pendingCascade != null && previous.pendingCascade != current.pendingCascade,
            listener: (context, state) => _confirmCascade(context, state.pendingCascade!),
          ),
          BlocListener<IncomesCubit, IncomesState>(
            listenWhen: (previous, current) => current.actionError != null && previous.actionError != current.actionError,
            listener: (context, state) => _showMessage(context, describeError(state.actionError!)),
          ),
          BlocListener<IncomesCubit, IncomesState>(
            // A delete shrinks a loaded list in place; loads always pass through `loading` first.
            listenWhen: (previous, current) =>
                previous.status == IncomesStatus.success &&
                current.status == IncomesStatus.success &&
                current.incomes.length < previous.incomes.length,
            listener: (context, _) => _showMessage(context, 'Receita excluída'),
          ),
        ],
        child: BlocBuilder<IncomesCubit, IncomesState>(
          builder: (context, state) {
            final cubit = context.read<IncomesCubit>();
            final categoryIds = state.categories.map((c) => c.id);
            return RefreshIndicator(
              onRefresh: cubit.load,
              child: CustomScrollView(
                physics: const AlwaysScrollableScrollPhysics(),
                slivers: [
                  SliverToBoxAdapter(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 8),
                      child: MonthSwitcher(month: state.month, onChanged: cubit.changeMonth),
                    ),
                  ),
                  SliverToBoxAdapter(
                    child: state.status == IncomesStatus.loading
                        ? const LinearProgressIndicator(minHeight: 2)
                        : const SizedBox(height: 2),
                  ),
                  SliverToBoxAdapter(child: _SummaryCard(state: state)),
                  if (state.status == IncomesStatus.failure && state.incomes.isEmpty)
                    SliverFillRemaining(
                      hasScrollBody: false,
                      child: ErrorView(error: state.error, onRetry: cubit.load),
                    )
                  else if (state.status == IncomesStatus.success && state.incomes.isEmpty)
                    const SliverFillRemaining(
                      hasScrollBody: false,
                      child: EmptyView(
                        icon: Icons.savings_outlined,
                        title: 'Nenhuma receita neste mês',
                        body: 'Toque em "Nova receita" ou importe o extrato da conta.',
                      ),
                    )
                  else
                    SliverList.list(children: [
                      for (final income in state.sorted)
                        IncomeTile(
                          income: income,
                          category: state.categoryOf(income),
                          categoryIds: categoryIds,
                          onTap: () => _openForm(context, income: income),
                          onDelete: () => _confirmDelete(context, income),
                        ),
                    ]),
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

  final IncomesState state;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = theme.colorScheme.onPrimaryContainer;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
      child: Card(
        color: theme.colorScheme.primaryContainer,
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text('Recebido no mês', style: theme.textTheme.labelLarge?.copyWith(color: color)),
              const SizedBox(height: 4),
              FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: Text(state.total.format(),
                    style: theme.textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w700, color: color)),
              ),
              if (!state.loanTotal.isZero) ...[
                const SizedBox(height: 4),
                Text('+ ${state.loanTotal.format()} de empréstimo, que não conta como renda',
                    style: theme.textTheme.bodySmall?.copyWith(color: color)),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
