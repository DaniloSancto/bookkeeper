import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/features/loan/data/dto/loan_dto.dart';

/// A 1.000,00 loan in three installments of 400,00, the first one paid 20,00 cheaper.
LoanResponse sampleLoan({int id = 7, String? lender = 'Banco X', int paid = 1, DateTime? firstDueOn}) {
  final first = firstDueOn ?? DateTime(2026, 2, 10);
  final installments = [
    for (var n = 1; n <= 3; n++)
      LoanInstallmentResponse(
        number: n,
        dueOn: DateTime(first.year, first.month + n - 1, first.day),
        scheduledAmount: const Money(40000),
        paidAmount: n <= paid ? const Money(38000) : null,
        paidAt: n <= paid ? DateTime(first.year, first.month + n - 1, first.day, 9, 30) : null,
        interestSaved: n <= paid ? const Money(2000) : null,
        expenseId: n <= paid ? 100 + n : null,
      ),
  ];
  return LoanResponse(
    id: id,
    lender: lender,
    principal: const Money(100000),
    monthlyRate: 9.7,
    installmentsCount: 3,
    contractedOn: DateTime(2026, 1, 10),
    incomeId: 50,
    totalScheduled: const Money(120000),
    totalPaid: Money(38000 * paid),
    interestSaved: Money(2000 * paid),
    remainingBalance: Money(40000 * (3 - paid)),
    installments: installments,
  );
}
