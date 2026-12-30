part of 'incomes_cubit.dart';

enum IncomesStatus { initial, loading, success, failure }

class IncomesState extends Equatable {
  const IncomesState({
    required this.month,
    this.status = IncomesStatus.initial,
    this.incomes = const [],
    this.categories = const [],
    this.error,
    this.actionError,
    this.pendingCascade,
  });

  final YearMonth month;
  final IncomesStatus status;

  /// Everything received in [month], as returned by the API.
  final List<IncomeResponse> incomes;
  final List<CategoryResponse> categories;

  /// Why the month could not be loaded.
  final ApiException? error;

  /// Why the last delete failed (shown once, list stays as it is).
  final ApiException? actionError;

  /// Loan money the user asked to delete: the whole loan would go with it.
  final IncomeResponse? pendingCascade;

  CategoryResponse? categoryOf(IncomeResponse income) =>
      categories.where((c) => c.id == income.categoryId).firstOrNull;

  /// Newest first.
  List<IncomeResponse> get sorted => [...incomes]
    ..sort((a, b) => (b.receivedOn ?? DateTime(0)).compareTo(a.receivedOn ?? DateTime(0)));

  /// Real income: money borrowed has to be paid back, so it doesn't count.
  Money get total => _sum(incomes.where((i) => !i.isLoan));

  Money get loanTotal => _sum(incomes.where((i) => i.isLoan));

  static Money _sum(Iterable<IncomeResponse> incomes) =>
      incomes.fold(Money.zero, (sum, i) => sum + (i.amount ?? Money.zero));

  IncomesState copyWith({
    YearMonth? month,
    IncomesStatus? status,
    List<IncomeResponse>? incomes,
    List<CategoryResponse>? categories,
    ApiException? Function()? error,
    ApiException? Function()? actionError,
    IncomeResponse? Function()? pendingCascade,
  }) =>
      IncomesState(
        month: month ?? this.month,
        status: status ?? this.status,
        incomes: incomes ?? this.incomes,
        categories: categories ?? this.categories,
        error: error == null ? this.error : error(),
        actionError: actionError == null ? this.actionError : actionError(),
        pendingCascade: pendingCascade == null ? this.pendingCascade : pendingCascade(),
      );

  @override
  List<Object?> get props => [month, status, incomes, categories, error, actionError, pendingCascade];
}
