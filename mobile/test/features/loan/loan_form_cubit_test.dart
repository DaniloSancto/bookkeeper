import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/loan/cubit/loan_form_cubit.dart';
import 'package:bookkeeper/features/loan/data/dto/loan_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/loans.dart';
import '../../support/mocks.dart';

void main() {
  late MockLoanRepository loans;

  setUpAll(registerFallbacks);

  setUp(() {
    loans = MockLoanRepository();
    when(() => loans.create(any())).thenAnswer((_) async => sampleLoan());
  });

  LoanFormCubit build() => LoanFormCubit(loans: loans, now: () => DateTime(2026, 1, 31, 15));

  LoanFormCubit filled() => build()
    ..lenderChanged(' Banco X ')
    ..principalChanged(const Money(100000))
    ..countChanged(3)
    ..installmentAmountChanged(const Money(40000));

  InstallmentRequest row(int month, int day, int cents) =>
      InstallmentRequest(dueOn: DateTime(2026, month, day), amount: Money(cents));

  test('the first due date follows the contract date until it is chosen', () {
    final cubit = build();
    expect(cubit.state.firstDueOn, DateTime(2026, 2, 28));

    cubit.contractedOnChanged(DateTime(2026, 1, 10));
    expect(cubit.state.firstDueOn, DateTime(2026, 2, 10));

    cubit
      ..firstDueOnChanged(DateTime(2026, 3, 5))
      ..contractedOnChanged(DateTime(2026, 1, 12));
    expect(cubit.state.firstDueOn, DateTime(2026, 3, 5));
  });

  test('needs the amount received, the count, and an installment amount or a rate', () {
    final cubit = build()
      ..principalChanged(const Money(100000))
      ..countChanged(3);
    expect(cubit.state.canContinue, isFalse);

    cubit.rateChanged(1.99);
    expect(cubit.state.canContinue, isTrue);

    cubit
      ..rateChanged(null)
      ..installmentAmountChanged(const Money(40000));
    expect(cubit.state.canContinue, isTrue);

    cubit.countChanged(LoanFormState.maxInstallments + 1);
    expect(cubit.state.canContinue, isFalse);
  });

  test("the bank's installment amount fills the table without asking the server", () async {
    final cubit = filled()..firstDueOnChanged(DateTime(2026, 3, 31));
    await cubit.buildTable();

    expect(cubit.state.table, [row(3, 31, 40000), row(4, 30, 40000), row(5, 31, 40000)]);
    expect(cubit.state.total, const Money(120000));
    verifyNever(() => loans.preview(any()));
  });

  test('with only the rate, the server estimates the amounts', () async {
    when(() => loans.preview(any())).thenAnswer((_) async =>
        LoanPreviewResponse([row(2, 28, 40211), row(3, 31, 40211), row(4, 30, 40211)]));
    final cubit = filled()
      ..installmentAmountChanged(null)
      ..rateChanged(9.7)
      ..firstDueOnChanged(DateTime(2026, 3, 5));
    await cubit.buildTable();

    expect(cubit.state.table, [row(3, 5, 40211), row(4, 5, 40211), row(5, 5, 40211)]);
    expect(cubit.state.isEstimate, isTrue);
    final request = verify(() => loans.preview(captureAny())).captured.single as CreateLoanRequest;
    expect(request.installmentsCount, 3);
    expect(request.monthlyRate, 9.7);
  });

  test('corrects one row, or that row and the following ones', () async {
    final cubit = filled()..firstDueOnChanged(DateTime(2026, 2, 10));
    await cubit.buildTable();

    cubit.rowChanged(0, row(2, 10, 41000));
    expect(cubit.state.table, [row(2, 10, 41000), row(3, 10, 40000), row(4, 10, 40000)]);

    // Only what changed in the row spreads: here the date, not the amount.
    cubit.rowChanged(0, row(2, 15, 41000), andFollowing: true);
    expect(cubit.state.table, [row(2, 15, 41000), row(3, 15, 40000), row(4, 15, 40000)]);

    cubit.rowChanged(1, row(3, 15, 39000), andFollowing: true);
    expect(cubit.state.table, [row(2, 15, 41000), row(3, 15, 39000), row(4, 15, 39000)]);
  });

  test('creates with the reviewed table', () async {
    final cubit = filled()..firstDueOnChanged(DateTime(2026, 2, 10));
    await cubit.buildTable();
    await cubit.save();

    final request = verify(() => loans.create(captureAny())).captured.single as CreateLoanRequest;
    expect(request.lender, 'Banco X');
    expect(request.contractedOn, DateTime(2026, 1, 31));
    expect(request.installments, cubit.state.table);
    expect(cubit.state.created, sampleLoan());
  });

  test('going back and changing the data drops the old table', () async {
    final cubit = filled();
    await cubit.buildTable();
    cubit.backToData();

    expect(cubit.state.table, isNull);
    expect(cubit.state.principal, const Money(100000));
  });

  test('a refused loan keeps the table and says why', () async {
    when(() => loans.create(any())).thenThrow(ApiException.network());
    final cubit = filled();
    await cubit.buildTable();
    await cubit.save();

    expect(cubit.state.status, FormStatus.failure);
    expect(cubit.state.error, ApiException.network());
    expect(cubit.state.table, hasLength(3));
  });
}
