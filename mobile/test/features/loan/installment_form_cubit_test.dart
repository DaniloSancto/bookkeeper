import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/loan/cubit/installment_form_cubit.dart';
import 'package:bookkeeper/features/loan/data/dto/loan_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/loans.dart';
import '../../support/mocks.dart';

void main() {
  final paid = sampleLoan().installments[0];
  final open = sampleLoan().installments[1];
  late MockLoanRepository loans;

  setUpAll(registerFallbacks);

  setUp(() {
    loans = MockLoanRepository();
    when(() => loans.pay(any(), any(), any())).thenAnswer((_) async => paid);
    when(() => loans.updateInstallment(any(), any(), any())).thenAnswer((_) async => paid);
  });

  InstallmentFormCubit build(LoanInstallmentResponse installment, InstallmentFormMode mode) => InstallmentFormCubit(
        loans: loans, loanId: 7, installment: installment, mode: mode, now: () => DateTime(2026, 3, 9, 8, 30));

  UpdateInstallmentRequest sentUpdate(int number) =>
      verify(() => loans.updateInstallment(7, number, captureAny())).captured.single as UpdateInstallmentRequest;

  test('paying starts from the scheduled amount and shows what is saved', () async {
    final cubit = build(open, InstallmentFormMode.pay);
    expect(cubit.state.amount, const Money(40000));
    expect(cubit.state.date, DateTime(2026, 3, 9, 8, 30));
    expect(cubit.state.saved, Money.zero);

    cubit
      ..amountChanged(const Money(37550))
      ..paymentTypeChanged(PaymentType.pix);
    expect(cubit.state.saved, const Money(2450));
    await cubit.save();

    final request = verify(() => loans.pay(7, 2, captureAny())).captured.single as PayInstallmentRequest;
    expect(request.toJson(), {'amount': 375.5, 'paidAt': '2026-03-09T08:30:00', 'paymentType': 'PIX'});
    expect(cubit.state.status, FormStatus.saved);
  });

  test('editing a payment sends only what changed', () async {
    final cubit = build(paid, InstallmentFormMode.editPayment)..amountChanged(const Money(39000));
    await cubit.save();

    expect(sentUpdate(1).toJson(), {'paidAmount': 390});
  });

  test('correcting the bank table touches the schedule, not the payment', () async {
    final cubit = build(paid, InstallmentFormMode.editSchedule);
    expect(cubit.state.amount, const Money(40000));
    expect(cubit.state.saved, isNull);

    cubit.dateChanged(DateTime(2026, 2, 12));
    await cubit.save();

    expect(sentUpdate(1).toJson(), {'dueOn': '2026-02-12'});
  });

  test('saving without changes calls nothing', () async {
    final cubit = build(paid, InstallmentFormMode.editPayment);
    await cubit.save();

    expect(cubit.state.status, FormStatus.saved);
    verifyNever(() => loans.updateInstallment(any(), any(), any()));
  });

  test('needs an amount, and keeps the error of a refused payment', () async {
    when(() => loans.pay(any(), any(), any())).thenThrow(ApiException.network());
    final cubit = build(open, InstallmentFormMode.pay)..amountChanged(null);
    expect(cubit.state.canSave, isFalse);

    cubit.amountChanged(const Money(100));
    await cubit.save();
    expect(cubit.state.status, FormStatus.failure);
    expect(cubit.state.error, ApiException.network());
  });
}
