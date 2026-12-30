part of 'income_form_cubit.dart';

class IncomeFormState extends Equatable {
  const IncomeFormState({
    required this.categories,
    this.original,
    this.amount,
    this.source = '',
    this.receivedOn,
    this.categoryId,
    this.status = FormStatus.editing,
    this.error,
  });

  /// The income being edited; null when creating.
  final IncomeResponse? original;
  final Money? amount;
  final String source;

  /// Null only for an income saved without a date.
  final DateTime? receivedOn;
  final int? categoryId;
  final List<CategoryResponse> categories;
  final FormStatus status;
  final ApiException? error;

  bool get isEditing => original != null;

  /// Amount and date belong to the loan.
  bool get isLoan => original?.isLoan ?? false;

  bool get canSave => amount != null && amount!.cents > 0 && status != FormStatus.saving;

  IncomeFormState copyWith({
    Money? Function()? amount,
    String? source,
    DateTime? receivedOn,
    int? Function()? categoryId,
    List<CategoryResponse>? categories,
    FormStatus? status,
    ApiException? Function()? error,
  }) =>
      IncomeFormState(
        original: original,
        amount: amount == null ? this.amount : amount(),
        source: source ?? this.source,
        receivedOn: receivedOn ?? this.receivedOn,
        categoryId: categoryId == null ? this.categoryId : categoryId(),
        categories: categories ?? this.categories,
        status: status ?? this.status,
        error: error == null ? this.error : error(),
      );

  @override
  List<Object?> get props => [original, amount, source, receivedOn, categoryId, categories, status, error];
}
