part of 'expenses_bloc.dart';

sealed class ExpensesEvent extends Equatable {
  const ExpensesEvent();

  @override
  List<Object?> get props => [];
}

final class ExpensesStarted extends ExpensesEvent {
  const ExpensesStarted();
}

/// Pull-to-refresh, or a record changed elsewhere (e.g. the form saved).
final class ExpensesRefreshed extends ExpensesEvent {
  const ExpensesRefreshed();
}

final class ExpensesMonthChanged extends ExpensesEvent {
  const ExpensesMonthChanged(this.month);

  final YearMonth month;

  @override
  List<Object?> get props => [month];
}

final class ExpensesQueryChanged extends ExpensesEvent {
  const ExpensesQueryChanged(this.query);

  final String query;

  @override
  List<Object?> get props => [query];
}

final class ExpensesCategoryFilterChanged extends ExpensesEvent {
  const ExpensesCategoryFilterChanged(this.categoryId);

  /// Null shows every category.
  final int? categoryId;

  @override
  List<Object?> get props => [categoryId];
}

final class ExpenseDeleteRequested extends ExpensesEvent {
  const ExpenseDeleteRequested(this.expense, {this.cascade = false});

  final ExpenseResponse expense;

  /// The user already confirmed the side effects the backend reported.
  final bool cascade;

  @override
  List<Object?> get props => [expense, cascade];
}

final class ExpenseCascadeDismissed extends ExpensesEvent {
  const ExpenseCascadeDismissed();
}
