import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/ui/status_views.dart';
import '../../auth/view/account_menu_button.dart';
import '../cubit/loans_cubit.dart';
import '../data/dto/loan_dto.dart';
import 'loan_detail_page.dart';
import 'loan_form_page.dart';
import 'loan_format.dart';
import 'loan_progress.dart';

class LoansPage extends StatelessWidget {
  const LoansPage({super.key});

  Future<void> _create(BuildContext context) async {
    final created = await LoanFormPage.open(context);
    if (created == null || !context.mounted) return;
    _showMessage(context, 'Empréstimo criado');
    await context.read<LoansCubit>().load();
  }

  Future<void> _openDetail(BuildContext context, LoanResponse loan) async {
    final deleted = await LoanDetailPage.open(context, loan);
    if (!context.mounted) return;
    if (deleted) _showMessage(context, 'Empréstimo excluído');
    await context.read<LoansCubit>().load();
  }

  void _showMessage(BuildContext context, String text) =>
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));

  @override
  Widget build(BuildContext context) {
    final cubit = context.read<LoansCubit>();
    return Scaffold(
      appBar: AppBar(title: const Text('Empréstimos'), actions: const [AccountMenuButton()]),
      floatingActionButton: FloatingActionButton.extended(
        // Every tab stays mounted, so the default hero tag would clash with the other tabs' buttons.
        heroTag: 'new-loan',
        onPressed: () => _create(context),
        icon: const Icon(Icons.add),
        label: const Text('Novo empréstimo'),
      ),
      body: BlocConsumer<LoansCubit, LoansState>(
        // With loans on screen, a failed refresh would otherwise go unnoticed.
        listenWhen: (previous, current) =>
            current.status == LoansStatus.failure && previous.status != current.status && current.loans.isNotEmpty,
        listener: (context, _) => _showMessage(context, 'Não foi possível atualizar os empréstimos'),
        builder: (context, state) => RefreshIndicator(
          onRefresh: cubit.load,
          child: CustomScrollView(
            physics: const AlwaysScrollableScrollPhysics(),
            slivers: [
              SliverToBoxAdapter(
                child: state.status == LoansStatus.loading
                    ? const LinearProgressIndicator(minHeight: 2)
                    : const SizedBox(height: 2),
              ),
              if (state.loans.isNotEmpty) ...[
                SliverToBoxAdapter(child: _SummaryCard(state: state)),
                SliverList.list(children: [
                  for (final loan in state.sorted) _LoanCard(loan: loan, onTap: () => _openDetail(context, loan)),
                ]),
              ] else if (state.status == LoansStatus.failure)
                SliverFillRemaining(
                  hasScrollBody: false,
                  child: ErrorView(error: state.error, onRetry: cubit.load),
                )
              else if (state.status == LoansStatus.success)
                const SliverFillRemaining(
                  hasScrollBody: false,
                  child: EmptyView(
                    icon: Icons.account_balance_outlined,
                    title: 'Nenhum empréstimo',
                    body: 'Cadastre um empréstimo para acompanhar as parcelas e ver quanto economiza ao adiantar.',
                  ),
                ),
              const SliverToBoxAdapter(child: SizedBox(height: 96)),
            ],
          ),
        ),
      ),
    );
  }
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({required this.state});

  final LoansState state;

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
              Text('Falta pagar', style: theme.textTheme.labelLarge?.copyWith(color: color)),
              const SizedBox(height: 4),
              FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: Text(state.remaining.format(),
                    style: theme.textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w700, color: color)),
              ),
              if (!state.interestSaved.isZero) ...[
                const SizedBox(height: 4),
                Text(describeSaved(state.interestSaved), style: theme.textTheme.bodySmall?.copyWith(color: color)),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class _LoanCard extends StatelessWidget {
  const _LoanCard({required this.loan, required this.onTap});

  final LoanResponse loan;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.textTheme.bodySmall?.copyWith(color: theme.colorScheme.onSurfaceVariant);
    final next = loan.next;
    final overdue = next?.isOverdue(DateTime.now()) ?? false;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
      child: Card(
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(children: [
                  Expanded(
                    child: Text(loanTitle(loan),
                        maxLines: 1, overflow: TextOverflow.ellipsis, style: theme.textTheme.titleMedium),
                  ),
                  const SizedBox(width: 12),
                  Text(loan.isSettled ? 'Quitado' : loan.remainingBalance.format(),
                      style: theme.textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w600)),
                ]),
                const SizedBox(height: 12),
                LoanProgress(loan: loan),
                const SizedBox(height: 8),
                Text('${loan.paidCount} de ${loan.installments.length} pagas', style: muted),
                if (next != null)
                  Text(
                    overdue
                        ? 'Parcela ${next.number} venceu em ${shortDate(next.dueOn)}'
                        : 'Próxima: ${next.scheduledAmount.format()} em ${shortDate(next.dueOn)}',
                    style: overdue ? muted?.copyWith(color: theme.colorScheme.error) : muted,
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
