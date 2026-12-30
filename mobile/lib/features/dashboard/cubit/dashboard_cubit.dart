import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/period/year_month.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../../expense/data/dto/expense_dto.dart';
import '../../expense/data/expense_repository.dart';
import '../../income/data/dto/income_dto.dart';
import '../../income/data/income_repository.dart';
import '../domain/dashboard_summary.dart';

enum DashboardStatus { initial, loading, success, failure }

class DashboardState extends Equatable {
  const DashboardState({required this.month, this.status = DashboardStatus.initial, this.summary, this.error});

  final YearMonth month;
  final DashboardStatus status;

  /// Kept while reloading or after a failure, so the screen never blanks out.
  final DashboardSummary? summary;
  final ApiException? error;

  @override
  List<Object?> get props => [month, status, summary, error];
}

class DashboardCubit extends Cubit<DashboardState> {
  DashboardCubit({
    required this._expenses,
    required this._incomes,
    required this._categories,
    required YearMonth initialMonth,
    this._now = DateTime.now,
  }) : super(DashboardState(month: initialMonth));

  final ExpenseRepository _expenses;
  final IncomeRepository _incomes;
  final CategoryRepository _categories;
  final DateTime Function() _now;

  Future<void> changeMonth(YearMonth month) => _load(month);

  Future<void> load() => _load(state.month);

  Future<void> _load(YearMonth month) async {
    emit(DashboardState(month: month, status: DashboardStatus.loading, summary: state.summary));
    try {
      final results = await Future.wait<Object>([
        _expenses.findByPeriod(month.minus(DashboardSummary.trendMonths - 1), month),
        _incomes.findByPeriod(month, month),
        _categories.findAll(),
      ]);
      if (isClosed || state.month != month) return;
      emit(DashboardState(
        month: month,
        status: DashboardStatus.success,
        summary: DashboardSummary.compute(
          month: month,
          expenses: results[0] as List<ExpenseResponse>,
          incomes: results[1] as List<IncomeResponse>,
          categories: results[2] as List<CategoryResponse>,
          today: _now(),
        ),
      ));
    } on ApiException catch (e) {
      if (isClosed || state.month != month) return;
      emit(DashboardState(month: month, status: DashboardStatus.failure, summary: state.summary, error: e));
    }
  }
}
