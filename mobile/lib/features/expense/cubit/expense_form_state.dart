part of 'expense_form_cubit.dart';

enum FormStatus { editing, saving, saved, failure }

class ExpenseFormState extends Equatable {
  const ExpenseFormState({
    required this.paidAt,
    required this.categories,
    this.original,
    this.amount,
    this.paymentType,
    this.fees,
    this.location = '',
    this.description = '',
    this.categoryId,
    this.status = FormStatus.editing,
    this.error,
  });

  /// The expense being edited; null when creating.
  final ExpenseResponse? original;
  final Money? amount;
  final PaymentType? paymentType;
  final Money? fees;
  final String location;
  final String description;
  final DateTime paidAt;
  final int? categoryId;
  final List<CategoryResponse> categories;
  final FormStatus status;
  final ApiException? error;

  bool get isEditing => original != null;

  bool get canSave => amount != null && amount!.cents > 0 && status != FormStatus.saving;

  ExpenseFormState copyWith({
    Money? Function()? amount,
    PaymentType? Function()? paymentType,
    Money? Function()? fees,
    String? location,
    String? description,
    DateTime? paidAt,
    int? Function()? categoryId,
    List<CategoryResponse>? categories,
    FormStatus? status,
    ApiException? Function()? error,
  }) =>
      ExpenseFormState(
        original: original,
        amount: amount == null ? this.amount : amount(),
        paymentType: paymentType == null ? this.paymentType : paymentType(),
        fees: fees == null ? this.fees : fees(),
        location: location ?? this.location,
        description: description ?? this.description,
        paidAt: paidAt ?? this.paidAt,
        categoryId: categoryId == null ? this.categoryId : categoryId(),
        categories: categories ?? this.categories,
        status: status ?? this.status,
        error: error == null ? this.error : error(),
      );

  @override
  List<Object?> get props =>
      [original, amount, paymentType, fees, location, description, paidAt, categoryId, categories, status, error];
}
