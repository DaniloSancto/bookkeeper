import 'package:flutter/material.dart';

import '../data/dto/loan_dto.dart';

/// Share of the installments already paid.
class LoanProgress extends StatelessWidget {
  const LoanProgress({super.key, required this.loan});

  final LoanResponse loan;

  @override
  Widget build(BuildContext context) => LinearProgressIndicator(
        value: loan.installments.isEmpty ? 0 : loan.paidCount / loan.installments.length,
        minHeight: 8,
        borderRadius: BorderRadius.circular(4),
        backgroundColor: Theme.of(context).colorScheme.surfaceContainerHighest,
      );
}
