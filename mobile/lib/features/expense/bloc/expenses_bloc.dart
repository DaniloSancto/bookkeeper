import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/network/api_exception.dart';
import '../../../core/period/year_month.dart';
import '../../../core/text/search.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../data/dto/expense_dto.dart';
import '../data/expense_repository.dart';

part 'expenses_event.dart';
part 'expenses_state.dart';

/// The expense control screen: one month of expenses, searchable and
/// filterable by category, with deletes that respect the cascade contract.
class ExpensesBloc extends Bloc<ExpensesEvent, ExpensesState> {
  ExpensesBloc({
    required this._expenses,
    required this._categories,
    required YearMonth initialMonth,
  }) : super(ExpensesState(month: initialMonth)) {
    on<ExpensesStarted>((event, emit) => _load(emit, state.month));
    on<ExpensesRefreshed>((event, emit) => _load(emit, state.month));
    on<ExpensesMonthChanged>((event, emit) => _load(emit, event.month));
    on<ExpensesQueryChanged>((event, emit) => emit(state.copyWith(query: event.query)));
    on<ExpensesCategoryFilterChanged>(
        (event, emit) => emit(state.copyWith(categoryFilter: () => event.categoryId)));
    on<ExpenseDeleteRequested>(_onDelete);
    on<ExpenseCascadeDismissed>((event, emit) => emit(state.copyWith(pendingCascade: () => null)));
  }

  final ExpenseRepository _expenses;
  final CategoryRepository _categories;

  Future<void> _load(Emitter<ExpensesState> emit, YearMonth month) async {
    emit(state.copyWith(month: month, status: ExpensesStatus.loading, error: () => null));
    try {
      final results = await Future.wait<Object>([_expenses.findByPeriod(month, month), _categories.findAll()]);
      // A newer month may have been requested while this one was loading.
      if (state.month != month) return;
      emit(state.copyWith(
        status: ExpensesStatus.success,
        expenses: results[0] as List<ExpenseResponse>,
        categories: results[1] as List<CategoryResponse>,
      ));
    } on ApiException catch (e) {
      if (state.month != month) return;
      emit(state.copyWith(status: ExpensesStatus.failure, error: () => e));
    }
  }

  Future<void> _onDelete(ExpenseDeleteRequested event, Emitter<ExpensesState> emit) async {
    try {
      await _expenses.delete(event.expense.id, cascade: event.cascade);
      emit(state.copyWith(
        expenses: [for (final e in state.expenses) if (e.id != event.expense.id) e],
        pendingCascade: () => null,
      ));
    } on ApiException catch (e) {
      emit(e.isCascadeConflict && !event.cascade
          ? state.copyWith(pendingCascade: () => CascadeConfirmation(event.expense, e))
          : state.copyWith(actionError: () => e, pendingCascade: () => null));
    }
  }
}
