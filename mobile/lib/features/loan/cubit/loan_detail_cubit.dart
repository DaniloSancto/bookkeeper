import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/network/api_exception.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';

part 'loan_detail_state.dart';

/// One loan. Every change to an installment moves the loan's totals, which
/// only the backend sums, so the loan is read again after each one.
class LoanDetailCubit extends Cubit<LoanDetailState> {
  LoanDetailCubit({required this._loans, required LoanResponse loan}) : super(LoanDetailState(loan: loan));

  final LoanRepository _loans;

  int get _id => state.loan.id;

  Future<void> reload() => _run(() async => LoanDetailState(loan: await _loans.findById(_id)));

  Future<void> undoPayment(int number) => _run(() async {
        await _loans.undoPayment(_id, number);
        return LoanDetailState(loan: await _loans.findById(_id));
      });

  /// [cascade] means the user already confirmed that the paid installments' expenses go too.
  Future<void> delete({bool cascade = false}) => _run(() async {
        try {
          await _loans.delete(_id, cascade: cascade);
          return LoanDetailState(loan: state.loan, deleted: true);
        } on ApiException catch (e) {
          if (!e.isCascadeConflict || cascade) rethrow;
          final paid = e.properties['paidInstallments'] as List? ?? const [];
          return LoanDetailState(loan: state.loan, pendingCascade: [for (final n in paid) (n as num).toInt()]);
        }
      });

  Future<void> _run(Future<LoanDetailState> Function() action) async {
    if (state.busy) return;
    emit(LoanDetailState(loan: state.loan, busy: true));
    LoanDetailState result;
    try {
      result = await action();
    } on ApiException catch (e) {
      result = LoanDetailState(loan: state.loan, error: e);
    }
    if (!isClosed) emit(result);
  }
}
