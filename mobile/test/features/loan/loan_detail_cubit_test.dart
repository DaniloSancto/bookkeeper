import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/loan/cubit/loan_detail_cubit.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/loans.dart';
import '../../support/mocks.dart';

void main() {
  const hasPaid = ApiException(
      status: 409, code: ApiErrorCode.loanHasPaidInstallments, properties: {'loanId': 7, 'paidInstallments': [1]});
  final loan = sampleLoan();
  late MockLoanRepository loans;

  setUp(() => loans = MockLoanRepository());

  LoanDetailCubit build() => LoanDetailCubit(loans: loans, loan: loan);

  blocTest<LoanDetailCubit, LoanDetailState>(
    'undoing a payment reloads the loan, whose totals changed',
    build: build,
    setUp: () {
      when(() => loans.undoPayment(7, 1)).thenAnswer((_) async {});
      when(() => loans.findById(7)).thenAnswer((_) async => sampleLoan(paid: 0));
    },
    act: (cubit) => cubit.undoPayment(1),
    expect: () => [
      LoanDetailState(loan: loan, busy: true),
      LoanDetailState(loan: sampleLoan(paid: 0)),
    ],
  );

  blocTest<LoanDetailCubit, LoanDetailState>(
    'a failure keeps the loan on screen',
    build: build,
    setUp: () => when(() => loans.findById(7)).thenThrow(ApiException.network()),
    act: (cubit) => cubit.reload(),
    expect: () => [
      LoanDetailState(loan: loan, busy: true),
      LoanDetailState(loan: loan, error: ApiException.network()),
    ],
  );

  blocTest<LoanDetailCubit, LoanDetailState>(
    'deleting a loan with paid installments asks first, then cascades',
    build: build,
    setUp: () {
      when(() => loans.delete(7)).thenThrow(hasPaid);
      when(() => loans.delete(7, cascade: true)).thenAnswer((_) async {});
    },
    act: (cubit) async {
      await cubit.delete();
      await cubit.delete(cascade: true);
    },
    expect: () => [
      LoanDetailState(loan: loan, busy: true),
      LoanDetailState(loan: loan, pendingCascade: const [1]),
      LoanDetailState(loan: loan, busy: true),
      LoanDetailState(loan: loan, deleted: true),
    ],
  );
}
