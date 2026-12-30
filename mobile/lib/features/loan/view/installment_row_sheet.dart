import 'package:flutter/material.dart';

import '../../../core/contract/money.dart';
import '../../../core/ui/date_fields.dart';
import '../../../core/ui/money_field.dart';
import '../data/dto/loan_dto.dart';

typedef InstallmentRowEdit = ({InstallmentRequest row, bool andFollowing});

/// Corrects a row of a loan that was not created yet.
class InstallmentRowSheet extends StatefulWidget {
  const InstallmentRowSheet._({required this.number, required this.row, required this.isLast});

  final int number;
  final InstallmentRequest row;
  final bool isLast;

  static Future<InstallmentRowEdit?> show(BuildContext context,
          {required int number, required InstallmentRequest row, required bool isLast}) =>
      showModalBottomSheet<InstallmentRowEdit>(
        context: context,
        isScrollControlled: true,
        useSafeArea: true,
        showDragHandle: true,
        builder: (_) => InstallmentRowSheet._(number: number, row: row, isLast: isLast),
      );

  @override
  State<InstallmentRowSheet> createState() => _InstallmentRowSheetState();
}

class _InstallmentRowSheetState extends State<InstallmentRowSheet> {
  late Money? _amount = widget.row.amount;
  late DateTime _dueOn = widget.row.dueOn;
  bool _andFollowing = false;

  @override
  Widget build(BuildContext context) {
    final amount = _amount;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('Corrigir parcela ${widget.number}', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 16),
            MoneyField(
              initial: amount,
              large: true,
              label: 'Valor da parcela',
              onChanged: (value) => setState(() => _amount = value),
            ),
            const SizedBox(height: 12),
            DateField(
              label: 'Vencimento',
              date: _dueOn,
              lastDate: DateTime(DateTime.now().year + 50),
              onChanged: (date) => setState(() => _dueOn = date),
            ),
            if (!widget.isLast)
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                controlAffinity: ListTileControlAffinity.leading,
                title: const Text('Aplicar também às parcelas seguintes'),
                value: _andFollowing,
                onChanged: (value) => setState(() => _andFollowing = value!),
              ),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: amount == null || amount.cents <= 0
                  ? null
                  : () => Navigator.pop(context, (
                        row: InstallmentRequest(dueOn: _dueOn, amount: amount),
                        andFollowing: _andFollowing,
                      )),
              style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
              child: const Text('Aplicar'),
            ),
          ],
        ),
      ),
    );
  }
}
