part of 'expenses_bloc.dart';

enum ExpensesStatus { initial, loading, success, failure }

/// The backend refused a delete until the user confirms its side effects
/// (e.g. reopening a loan installment); [problem] says which.
class CascadeConfirmation extends Equatable {
  const CascadeConfirmation(this.expense, this.problem);

  final ExpenseResponse expense;
  final ApiException problem;

  @override
  List<Object?> get props => [expense, problem];
}

class ExpenseDay extends Equatable {
  const ExpenseDay(this.day, this.expenses);

  final DateTime day;
  final List<ExpenseResponse> expenses;

  Money get total => expenses.fold(Money.zero, (sum, e) => sum + (e.amount ?? Money.zero));

  @override
  List<Object?> get props => [day, expenses];
}

class ExpensesState extends Equatable {
  const ExpensesState({
    required this.month,
    this.status = ExpensesStatus.initial,
    this.expenses = const [],
    this.categories = const [],
    this.query = '',
    this.categoryFilter,
    this.error,
    this.actionError,
    this.pendingCascade,
  });

  final YearMonth month;
  final ExpensesStatus status;

  /// Everything paid in [month], as returned by the API.
  final List<ExpenseResponse> expenses;
  final List<CategoryResponse> categories;
  final String query;
  final int? categoryFilter;

  /// Why the month could not be loaded.
  final ApiException? error;

  /// Why the last delete failed (shown once, list stays as it is).
  final ApiException? actionError;
  final CascadeConfirmation? pendingCascade;

  CategoryResponse? categoryOf(ExpenseResponse expense) =>
      categories.where((c) => c.id == expense.categoryId).firstOrNull;

  /// [expenses] after search and category filter, newest first.
  List<ExpenseResponse> get visible {
    final needle = foldForSearch(query.trim());
    bool matches(ExpenseResponse e) =>
        needle.isEmpty ||
        [e.description, e.location, categoryOf(e)?.name]
            .any((text) => text != null && foldForSearch(text).contains(needle));

    return [
      for (final e in expenses)
        if ((categoryFilter == null || e.categoryId == categoryFilter) && matches(e)) e,
    ]..sort((a, b) => (b.paidAt ?? DateTime(0)).compareTo(a.paidAt ?? DateTime(0)));
  }

  List<ExpenseDay> get days {
    final groups = <DateTime, List<ExpenseResponse>>{};
    for (final e in visible) {
      final paidAt = e.paidAt ?? DateTime(0);
      groups.putIfAbsent(DateTime(paidAt.year, paidAt.month, paidAt.day), () => []).add(e);
    }
    return [for (final entry in groups.entries) ExpenseDay(entry.key, entry.value)];
  }

  Money get total => visible.fold(Money.zero, (sum, e) => sum + (e.amount ?? Money.zero));

  ExpensesState copyWith({
    YearMonth? month,
    ExpensesStatus? status,
    List<ExpenseResponse>? expenses,
    List<CategoryResponse>? categories,
    String? query,
    int? Function()? categoryFilter,
    ApiException? Function()? error,
    ApiException? Function()? actionError,
    CascadeConfirmation? Function()? pendingCascade,
  }) =>
      ExpensesState(
        month: month ?? this.month,
        status: status ?? this.status,
        expenses: expenses ?? this.expenses,
        categories: categories ?? this.categories,
        query: query ?? this.query,
        categoryFilter: categoryFilter == null ? this.categoryFilter : categoryFilter(),
        error: error == null ? this.error : error(),
        actionError: actionError == null ? this.actionError : actionError(),
        pendingCascade: pendingCascade == null ? this.pendingCascade : pendingCascade(),
      );

  @override
  List<Object?> get props =>
      [month, status, expenses, categories, query, categoryFilter, error, actionError, pendingCascade];
}
