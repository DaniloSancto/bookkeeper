import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/ui/date_fields.dart';
import '../../../core/ui/error_messages.dart';
import '../../../core/ui/money_field.dart';
import '../cubit/loan_form_cubit.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';
import 'installment_row_sheet.dart';
import 'loan_format.dart';

/// Creates a loan: its data first, then the installment table to check.
class LoanFormPage extends StatelessWidget {
  const LoanFormPage._();

  /// The created loan; null when the user gave up.
  static Future<LoanResponse?> open(BuildContext context) => Navigator.push<LoanResponse>(
        context,
        MaterialPageRoute(
          builder: (context) => BlocProvider(
            create: (context) => LoanFormCubit(loans: context.read<LoanRepository>()),
            child: const LoanFormPage._(),
          ),
        ),
      );

  Future<void> _back(BuildContext context) async {
    final cubit = context.read<LoanFormCubit>();
    if (cubit.state.status == FormStatus.saving) return;
    if (cubit.state.tableEdited) {
      final discard = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Descartar as correções?'),
          content: const Text('Ao voltar, a tabela de parcelas é montada de novo.'),
          actions: [
            TextButton(onPressed: () => Navigator.pop(context, true), child: const Text('Descartar')),
            FilledButton(onPressed: () => Navigator.pop(context, false), child: const Text('Continuar aqui')),
          ],
        ),
      );
      if (discard != true) return;
    }
    cubit.backToData();
  }

  @override
  Widget build(BuildContext context) {
    return BlocConsumer<LoanFormCubit, LoanFormState>(
      listenWhen: (previous, current) => current.created != null && previous.created == null,
      listener: (context, state) => Navigator.pop(context, state.created),
      builder: (context, state) => PopScope(
        canPop: state.table == null || state.created != null,
        onPopInvokedWithResult: (didPop, _) {
          if (!didPop) _back(context);
        },
        child: Scaffold(
          appBar: AppBar(title: Text(state.table == null ? 'Novo empréstimo' : 'Conferir parcelas')),
          body: state.table == null ? const _DataStep() : const _TableStep(),
          bottomNavigationBar: _BottomBar(state: state),
        ),
      ),
    );
  }
}

class _BottomBar extends StatelessWidget {
  const _BottomBar({required this.state});

  final LoanFormState state;

  @override
  Widget build(BuildContext context) {
    final cubit = context.read<LoanFormCubit>();
    final saving = state.status == FormStatus.saving;
    final action = state.table == null
        ? (state.canContinue ? cubit.buildTable : null)
        : (saving ? null : cubit.save);
    return Padding(
      // Rides above the keyboard, so the button stays reachable while typing.
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SafeArea(
        minimum: const EdgeInsets.fromLTRB(20, 8, 20, 12),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (state.error != null) ...[
              Text(describeError(state.error!), style: TextStyle(color: Theme.of(context).colorScheme.error)),
              const SizedBox(height: 8),
            ],
            FilledButton(
              onPressed: action,
              style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
              child: saving
                  ? const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5))
                  : Text(state.table == null ? 'Conferir parcelas' : 'Criar empréstimo'),
            ),
          ],
        ),
      ),
    );
  }
}

class _DataStep extends StatelessWidget {
  const _DataStep();

  static num? _parseRate(String text) => num.tryParse(text.replaceAll(',', '.'));

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final cubit = context.read<LoanFormCubit>();
    final state = context.watch<LoanFormCubit>().state;
    final farAhead = DateTime(DateTime.now().year + 50);
    return ListView(
      padding: const EdgeInsets.fromLTRB(20, 8, 20, 20),
      children: [
        MoneyField(
          initial: state.principal,
          large: true,
          label: 'Valor recebido',
          onChanged: cubit.principalChanged,
        ),
        const SizedBox(height: 8),
        Text('Entra em Receitas marcado como empréstimo, sem contar como renda.', style: theme.textTheme.bodySmall),
        const SizedBox(height: 16),
        TextFormField(
          initialValue: state.lender,
          onChanged: cubit.lenderChanged,
          textCapitalization: TextCapitalization.words,
          decoration: const InputDecoration(labelText: 'Banco ou credor'),
        ),
        const SizedBox(height: 12),
        DateField(label: 'Contratado em', date: state.contractedOn, onChanged: cubit.contractedOnChanged),
        const SizedBox(height: 24),
        Text('Parcelas', style: theme.textTheme.titleMedium),
        const SizedBox(height: 12),
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Expanded(
            flex: 2,
            child: TextFormField(
              initialValue: state.count?.toString(),
              keyboardType: TextInputType.number,
              inputFormatters: [FilteringTextInputFormatter.digitsOnly, LengthLimitingTextInputFormatter(3)],
              onChanged: (text) => cubit.countChanged(int.tryParse(text)),
              decoration: const InputDecoration(labelText: 'Parcelas', hintText: '12'),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            flex: 3,
            child: MoneyField(
              initial: state.installmentAmount,
              label: 'Valor da parcela',
              onChanged: cubit.installmentAmountChanged,
            ),
          ),
        ]),
        const SizedBox(height: 12),
        DateField(
          label: 'Primeiro vencimento',
          date: state.firstDueOn,
          lastDate: farAhead,
          onChanged: cubit.firstDueOnChanged,
        ),
        const SizedBox(height: 12),
        TextFormField(
          initialValue: state.monthlyRate?.toString().replaceAll('.', ','),
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          inputFormatters: [
            TextInputFormatter.withFunction((before, after) =>
                RegExp(r'^\d{0,3}([.,]\d{0,4})?$').hasMatch(after.text) ? after : before),
          ],
          onChanged: (text) => cubit.rateChanged(_parseRate(text)),
          decoration: const InputDecoration(labelText: 'Taxa de juros', hintText: '1,99', suffixText: '% ao mês'),
        ),
        const SizedBox(height: 8),
        Text(
          'Se souber o valor da parcela, a taxa é opcional. Só com a taxa, estimamos o valor e você corrige a seguir.',
          style: theme.textTheme.bodySmall,
        ),
      ],
    );
  }
}

class _TableStep extends StatelessWidget {
  const _TableStep();

  Future<void> _editRow(BuildContext context, int index) async {
    final cubit = context.read<LoanFormCubit>();
    final table = cubit.state.table!;
    final edit = await InstallmentRowSheet.show(context,
        number: index + 1, row: table[index], isLast: index == table.length - 1);
    if (edit != null) cubit.rowChanged(index, edit.row, andFollowing: edit.andFollowing);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final state = context.watch<LoanFormCubit>().state;
    final table = state.table!;
    return ListView.builder(
      itemCount: table.length + 1,
      itemBuilder: (context, index) {
        if (index == 0) {
          return Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
            child: Card(
              color: state.isEstimate ? theme.colorScheme.tertiaryContainer : null,
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Total a pagar', style: theme.textTheme.labelLarge),
                    Text(state.total.format(),
                        style: theme.textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w700)),
                    const SizedBox(height: 8),
                    Text(state.isEstimate
                        ? 'Valores estimados pela taxa. O banco inclui IOF, seguro e arredondamentos: toque nas '
                            'parcelas e deixe como no contrato.'
                        : 'Confira com o contrato e toque em uma parcela para corrigi-la.'),
                  ],
                ),
              ),
            ),
          );
        }
        final row = table[index - 1];
        return ListTile(
          onTap: state.status == FormStatus.saving ? null : () => _editRow(context, index - 1),
          title: Text('Parcela $index'),
          subtitle: Text(shortDate(row.dueOn)),
          trailing: Text(row.amount.format(), style: theme.textTheme.titleSmall),
        );
      },
    );
  }
}
