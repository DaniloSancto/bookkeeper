import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/ui/date_fields.dart';
import '../../../core/ui/error_messages.dart';
import '../../../core/ui/money_field.dart';
import '../../expense/data/dto/expense_dto.dart';
import '../../expense/view/expense_tile.dart';
import '../cubit/installment_form_cubit.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';
import 'loan_format.dart';

enum InstallmentFormResult { saved, correctRequested, undoRequested }

class InstallmentFormSheet extends StatelessWidget {
  const InstallmentFormSheet._();

  static Future<InstallmentFormResult?> show(
    BuildContext context, {
    required int loanId,
    required LoanInstallmentResponse installment,
    required InstallmentFormMode mode,
  }) {
    final loans = context.read<LoanRepository>();
    return showModalBottomSheet<InstallmentFormResult>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      showDragHandle: true,
      builder: (_) => BlocProvider(
        create: (_) => InstallmentFormCubit(loans: loans, loanId: loanId, installment: installment, mode: mode),
        child: const InstallmentFormSheet._(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return BlocListener<InstallmentFormCubit, InstallmentFormState>(
      listenWhen: (previous, current) => current.status == FormStatus.saved,
      listener: (context, _) => Navigator.pop(context, InstallmentFormResult.saved),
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
    final cubit = context.read<InstallmentFormCubit>();
    final state = context.watch<InstallmentFormCubit>().state;
    final installment = state.installment;
    final mode = state.mode;
    final schedule = mode == InstallmentFormMode.editSchedule;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          switch (mode) {
            InstallmentFormMode.pay => 'Pagar parcela ${installment.number}',
            InstallmentFormMode.editPayment => 'Pagamento da parcela ${installment.number}',
            InstallmentFormMode.editSchedule => 'Corrigir parcela ${installment.number}',
          },
          style: theme.textTheme.titleLarge,
        ),
        const SizedBox(height: 4),
        Text(
          schedule
              ? 'Como está na tabela do banco. O que já foi pago não muda.'
              : 'Previsto: ${installment.scheduledAmount.format()} em ${shortDate(installment.dueOn)}',
          style: theme.textTheme.bodyMedium?.copyWith(color: theme.colorScheme.onSurfaceVariant),
        ),
        const SizedBox(height: 16),
        MoneyField(
          initial: state.amount,
          large: true,
          label: schedule ? 'Valor da parcela' : 'Valor pago',
          onChanged: cubit.amountChanged,
        ),
        if (state.saved != null) ...[
          const SizedBox(height: 8),
          Text(describeSaved(state.saved!), style: theme.textTheme.bodySmall),
        ],
        const SizedBox(height: 16),
        if (schedule)
          DateField(
            label: 'Vencimento',
            date: state.date,
            lastDate: DateTime(DateTime.now().year + 50),
            onChanged: cubit.dateChanged,
          )
        else
          DateTimeRow(value: state.date, onChanged: cubit.dateChanged),
        if (mode == InstallmentFormMode.pay) ...[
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
        ],
        if (!schedule) ...[
          const SizedBox(height: 12),
          Text(
            mode == InstallmentFormMode.pay
                ? 'O pagamento também entra em Gastos.'
                : 'O gasto criado por este pagamento é atualizado junto.',
            style: theme.textTheme.bodySmall,
          ),
        ],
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
              : Text(mode == InstallmentFormMode.pay ? 'Registrar pagamento' : 'Salvar alterações'),
        ),
        if (!schedule) ...[
          const SizedBox(height: 8),
          TextButton.icon(
            onPressed: () => Navigator.pop(context, InstallmentFormResult.correctRequested),
            icon: const Icon(Icons.edit_outlined),
            label: const Text('Corrigir valor ou vencimento'),
          ),
        ],
        if (mode == InstallmentFormMode.editPayment)
          TextButton.icon(
            onPressed: () => Navigator.pop(context, InstallmentFormResult.undoRequested),
            icon: Icon(Icons.undo, color: theme.colorScheme.error),
            label: Text('Desfazer pagamento', style: TextStyle(color: theme.colorScheme.error)),
          ),
      ],
    );
  }
}
