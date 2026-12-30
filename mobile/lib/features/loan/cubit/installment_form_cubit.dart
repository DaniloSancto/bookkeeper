import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/contract/patch.dart';
import '../../../core/form/form_status.dart';
import '../../../core/network/api_exception.dart';
import '../../expense/data/dto/expense_dto.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';

export '../../../core/form/form_status.dart';

part 'installment_form_state.dart';

/// Pays one installment, or edits either its payment or its row of the bank's table.
class InstallmentFormCubit extends Cubit<InstallmentFormState> {
  InstallmentFormCubit({
    required this._loans,
    required this._loanId,
    required LoanInstallmentResponse installment,
    required InstallmentFormMode mode,
    DateTime Function() now = DateTime.now,
  }) : super(InstallmentFormState(
          installment: installment,
          mode: mode,
          amount: mode == InstallmentFormMode.editPayment ? installment.paidAmount : installment.scheduledAmount,
          date: switch (mode) {
            InstallmentFormMode.pay => now(),
            InstallmentFormMode.editPayment => installment.paidAt!,
            InstallmentFormMode.editSchedule => installment.dueOn,
          },
        ));

  final LoanRepository _loans;
  final int _loanId;

  void amountChanged(Money? amount) => emit(state.copyWith(amount: () => amount));

  void dateChanged(DateTime date) => emit(state.copyWith(date: date));

  void paymentTypeChanged(PaymentType? type) => emit(state.copyWith(paymentType: () => type));

  Future<void> save() async {
    if (!state.canSave) return;
    final installment = state.installment;
    final amount = state.amount!;
    if (state.mode == InstallmentFormMode.pay) {
      return _submit(() => _loans.pay(_loanId, installment.number,
          PayInstallmentRequest(amount: amount, paidAt: state.date, paymentType: state.paymentType)));
    }

    Patch<T> diff<T>(T? before, T after) => before == after ? Patch<T>.keep() : Patch<T>.set(after);
    final request = state.mode == InstallmentFormMode.editPayment
        ? UpdateInstallmentRequest(
            paidAmount: diff(installment.paidAmount, amount), paidAt: diff(installment.paidAt, state.date))
        : UpdateInstallmentRequest(
            scheduledAmount: diff(installment.scheduledAmount, amount), dueOn: diff(installment.dueOn, state.date));
    if (request.isEmpty) return emit(state.copyWith(status: FormStatus.saved));
    return _submit(() => _loans.updateInstallment(_loanId, installment.number, request));
  }

  Future<void> _submit(Future<LoanInstallmentResponse> Function() send) async {
    emit(state.copyWith(status: FormStatus.saving, error: () => null));
    try {
      await send();
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.saved));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.failure, error: () => e));
    }
  }
}
