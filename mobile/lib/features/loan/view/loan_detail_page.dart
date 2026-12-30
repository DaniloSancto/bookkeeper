import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/ui/error_messages.dart';
import '../cubit/installment_form_cubit.dart';
import '../cubit/loan_detail_cubit.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';
import 'installment_form_sheet.dart';
import 'loan_format.dart';
import 'loan_progress.dart';

class LoanDetailPage extends StatelessWidget {
  const LoanDetailPage._();

  /// True when the loan was deleted.
  static Future<bool> open(BuildContext context, LoanResponse loan) async =>
      await Navigator.push<bool>(
        context,
        MaterialPageRoute(
          builder: (context) => BlocProvider(
            create: (context) => LoanDetailCubit(loans: context.read<LoanRepository>(), loan: loan),
            child: const LoanDetailPage._(),
          ),
        ),
      ) ??
      false;

  Future<void> _openInstallment(BuildContext context, LoanInstallmentResponse installment,
      {InstallmentFormMode? mode}) async {
    final cubit = context.read<LoanDetailCubit>();
    final result = await InstallmentFormSheet.show(
      context,
      loanId: cubit.state.loan.id,
      installment: installment,
      mode: mode ?? (installment.isPaid ? InstallmentFormMode.editPayment : InstallmentFormMode.pay),
    );
    if (!context.mounted || result == null) return;
    switch (result) {
      case InstallmentFormResult.saved:
        await cubit.reload();
      case InstallmentFormResult.correctRequested:
        await _openInstallment(context, installment, mode: InstallmentFormMode.editSchedule);
      case InstallmentFormResult.undoRequested:
        await _confirmUndo(context, installment);
    }
  }

  Future<void> _confirmUndo(BuildContext context, LoanInstallmentResponse installment) async {
    final cubit = context.read<LoanDetailCubit>();
    final confirmed = await _confirm(
      context,
      title: 'Desfazer pagamento?',
      text: 'A parcela ${installment.number} volta a ficar em aberto e o gasto de '
          '${installment.paidAmount!.format()} criado por ela é removido.',
      action: 'Desfazer',
    );
    if (confirmed) await cubit.undoPayment(installment.number);
  }

  Future<void> _confirmDelete(BuildContext context) async {
    final cubit = context.read<LoanDetailCubit>();
    final confirmed = await _confirm(
      context,
      title: 'Excluir empréstimo?',
      text: 'As parcelas e o valor recebido, em Receitas, também são removidos.',
      action: 'Excluir',
    );
    if (confirmed) await cubit.delete();
  }

  Future<void> _confirmCascade(BuildContext context, List<int> paid) async {
    final cubit = context.read<LoanDetailCubit>();
    final confirmed = await _confirm(
      context,
      title: 'Há parcelas pagas',
      text: paid.length == 1
          ? 'O gasto da parcela ${paid.single}, que já foi paga, também será excluído.'
          : 'Os gastos das ${paid.length} parcelas já pagas (${paid.join(', ')}) também serão excluídos.',
      action: 'Excluir tudo',
    );
    if (confirmed) await cubit.delete(cascade: true);
  }

  static Future<bool> _confirm(BuildContext context,
          {required String title, required String text, required String action}) async =>
      await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: Text(title),
          content: Text(text),
          actions: [
            TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancelar')),
            FilledButton(onPressed: () => Navigator.pop(context, true), child: Text(action)),
          ],
        ),
      ) ??
      false;

  @override
  Widget build(BuildContext context) {
    final cubit = context.read<LoanDetailCubit>();
    return BlocConsumer<LoanDetailCubit, LoanDetailState>(
      listener: (context, state) {
        if (state.deleted) return Navigator.pop(context, true);
        if (state.pendingCascade != null) _confirmCascade(context, state.pendingCascade!);
        if (state.error != null) {
          ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(describeError(state.error!))));
        }
      },
      builder: (context, state) {
        final loan = state.loan;
        return Scaffold(
          appBar: AppBar(title: Text(loanTitle(loan)), actions: [
            IconButton(
              tooltip: 'Excluir empréstimo',
              icon: const Icon(Icons.delete_outline),
              onPressed: state.busy ? null : () => _confirmDelete(context),
            ),
          ]),
          body: RefreshIndicator(
            onRefresh: cubit.reload,
            child: ListView.builder(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.only(bottom: 32),
              itemCount: loan.installments.length + 1,
              itemBuilder: (context, index) {
                if (index == 0) return _Header(loan: loan, busy: state.busy);
                final installment = loan.installments[index - 1];
                return _InstallmentTile(
                  installment: installment,
                  onTap: state.busy ? null : () => _openInstallment(context, installment),
                );
              },
            ),
          ),
        );
      },
    );
  }
}

class _Header extends StatelessWidget {
  const _Header({required this.loan, required this.busy});

  final LoanResponse loan;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.textTheme.bodyMedium?.copyWith(color: theme.colorScheme.onSurfaceVariant);
    Widget row(String label, String value) => Padding(
          padding: const EdgeInsets.symmetric(vertical: 3),
          // Drops the value to its own line when large text leaves no room.
          child: Wrap(alignment: WrapAlignment.spaceBetween, spacing: 12, children: [
            Text(label, style: muted),
            Text(value, style: theme.textTheme.bodyMedium?.copyWith(fontWeight: FontWeight.w600)),
          ]),
        );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        busy ? const LinearProgressIndicator(minHeight: 2) : const SizedBox(height: 2),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
          child: Card(
            child: Padding(
              padding: const EdgeInsets.all(20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(loan.isSettled ? 'Quitado' : 'Falta pagar', style: theme.textTheme.labelLarge),
                  const SizedBox(height: 4),
                  FittedBox(
                    fit: BoxFit.scaleDown,
                    alignment: Alignment.centerLeft,
                    child: Text((loan.isSettled ? loan.totalPaid : loan.remainingBalance).format(),
                        style: theme.textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w700)),
                  ),
                  const SizedBox(height: 12),
                  LoanProgress(loan: loan),
                  const SizedBox(height: 8),
                  Text('${loan.paidCount} de ${loan.installments.length} pagas', style: muted),
                  if (loan.paidCount > 0) ...[
                    const SizedBox(height: 4),
                    _Saved(saved: loan.interestSaved),
                  ],
                  const Divider(height: 28),
                  row('Recebido', loan.principal.format()),
                  row('Total contratado', loan.totalScheduled.format()),
                  row('Já pago', loan.totalPaid.format()),
                  row('Contratado em', shortDate(loan.contractedOn)),
                  if (loan.monthlyRate != null) row('Taxa', formatRate(loan.monthlyRate!)),
                ],
              ),
            ),
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
          child: Text('Parcelas', style: theme.textTheme.titleMedium),
        ),
      ],
    );
  }
}

class _Saved extends StatelessWidget {
  const _Saved({required this.saved});

  final Money saved;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Text(
      describeSaved(saved),
      style: theme.textTheme.bodySmall?.copyWith(
        color: switch (saved.cents) {
          0 => theme.colorScheme.onSurfaceVariant,
          < 0 => theme.colorScheme.error,
          _ => theme.colorScheme.primary,
        },
      ),
    );
  }
}

class _InstallmentTile extends StatelessWidget {
  const _InstallmentTile({required this.installment, required this.onTap});

  final LoanInstallmentResponse installment;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final overdue = installment.isOverdue(DateTime.now());
    final (icon, color) = installment.isPaid
        ? (Icons.check_circle, theme.colorScheme.primary)
        : overdue
            ? (Icons.error_outline, theme.colorScheme.error)
            : (Icons.radio_button_unchecked, theme.colorScheme.outline);
    final saved = installment.interestSaved;
    return ListTile(
      onTap: onTap,
      leading: Icon(icon, color: color),
      title: Text('Parcela ${installment.number}'),
      subtitle: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            installment.isPaid
                ? 'Paga em ${shortDate(installment.paidAt!)}'
                : '${overdue ? 'Venceu' : 'Vence'} em ${shortDate(installment.dueOn)}',
            style: overdue ? TextStyle(color: theme.colorScheme.error) : null,
          ),
          if (saved != null && !saved.isZero) _Saved(saved: saved),
        ],
      ),
      trailing: Text((installment.paidAmount ?? installment.scheduledAmount).format(),
          style: theme.textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w600)),
    );
  }
}
