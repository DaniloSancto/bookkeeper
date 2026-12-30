import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/loan/cubit/loans_cubit.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/loans.dart';
import '../../support/mocks.dart';

void main() {
  late MockLoanRepository loans;

  setUp(() => loans = MockLoanRepository());

  blocTest<LoansCubit, LoansState>(
    'loads every loan',
    build: () => LoansCubit(loans),
    setUp: () => when(() => loans.findAll()).thenAnswer((_) async => [sampleLoan()]),
    act: (cubit) => cubit.load(),
    expect: () => [
      const LoansState(status: LoansStatus.loading),
      LoansState(status: LoansStatus.success, loans: [sampleLoan()]),
    ],
  );

  blocTest<LoansCubit, LoansState>(
    'keeps the reason when it cannot load',
    build: () => LoansCubit(loans),
    setUp: () => when(() => loans.findAll()).thenThrow(ApiException.network()),
    act: (cubit) => cubit.load(),
    expect: () => [
      const LoansState(status: LoansStatus.loading),
      LoansState(status: LoansStatus.failure, error: ApiException.network()),
    ],
  );

  test('open loans come first, by next due date, and settled ones last', () {
    final settled = sampleLoan(id: 1, paid: 3);
    final later = sampleLoan(id: 2, firstDueOn: DateTime(2026, 6, 10));
    final sooner = sampleLoan(id: 3);
    final state = LoansState(loans: [settled, later, sooner]);

    expect([for (final loan in state.sorted) loan.id], [3, 2, 1]);
    expect(state.remaining, const Money(160000));
    expect(state.interestSaved, const Money(10000));
  });
}
