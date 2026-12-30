import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/network/api_exception.dart';
import '../../../core/period/year_month.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../data/dto/income_dto.dart';
import '../data/income_repository.dart';

part 'incomes_state.dart';

/// One month of incomes, with deletes that respect the cascade contract.
class IncomesCubit extends Cubit<IncomesState> {
  IncomesCubit({required this._incomes, required this._categories, required YearMonth initialMonth})
      : super(IncomesState(month: initialMonth));

  final IncomeRepository _incomes;
  final CategoryRepository _categories;

  Future<void> load() => changeMonth(state.month);

  Future<void> changeMonth(YearMonth month) async {
    emit(state.copyWith(month: month, status: IncomesStatus.loading, error: () => null));
    try {
      final results = await Future.wait<Object>([_incomes.findByPeriod(month, month), _categories.findAll()]);
      // A newer month may have been requested, or the session ended, while this one was loading.
      if (isClosed || state.month != month) return;
      emit(state.copyWith(
        status: IncomesStatus.success,
        incomes: results[0] as List<IncomeResponse>,
        categories: results[1] as List<CategoryResponse>,
      ));
    } on ApiException catch (e) {
      if (isClosed || state.month != month) return;
      emit(state.copyWith(status: IncomesStatus.failure, error: () => e));
    }
  }

  /// [cascade] means the user already confirmed that the loan goes too.
  Future<void> delete(IncomeResponse income, {bool cascade = false}) async {
    emit(state.copyWith(actionError: () => null));
    try {
      await _incomes.delete(income.id, cascade: cascade);
      if (isClosed) return;
      emit(state.copyWith(
        incomes: [for (final i in state.incomes) if (i.id != income.id) i],
        pendingCascade: () => null,
      ));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(e.isCascadeConflict && !cascade
          ? state.copyWith(pendingCascade: () => income)
          : state.copyWith(actionError: () => e, pendingCascade: () => null));
    }
  }

  void dismissCascade() => emit(state.copyWith(pendingCascade: () => null));
}
