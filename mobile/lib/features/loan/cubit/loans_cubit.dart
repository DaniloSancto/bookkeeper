import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/network/api_exception.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';

part 'loans_state.dart';

class LoansCubit extends Cubit<LoansState> {
  LoansCubit(this._loans) : super(const LoansState());

  final LoanRepository _loans;

  Future<void> load() async {
    emit(state.copyWith(status: LoansStatus.loading, error: () => null));
    try {
      final loans = await _loans.findAll();
      if (isClosed) return;
      emit(state.copyWith(status: LoansStatus.success, loans: loans));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(state.copyWith(status: LoansStatus.failure, error: () => e));
    }
  }
}
