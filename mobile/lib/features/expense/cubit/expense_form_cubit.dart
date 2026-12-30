import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/contract/patch.dart';
import '../../../core/form/form_status.dart';
import '../../../core/network/api_exception.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../data/dto/expense_dto.dart';
import '../data/expense_repository.dart';

export '../../../core/form/form_status.dart';

part 'expense_form_state.dart';

/// Create/edit sheet for one expense. Edits are sent as a PATCH holding only
/// the fields the user actually changed, so e.g. renaming a loan installment's
/// expense never touches its amount (which only the loan may change).
class ExpenseFormCubit extends Cubit<ExpenseFormState> {
  ExpenseFormCubit({
    required this._expenses,
    required this._categories,
    required List<CategoryResponse> availableCategories,
    ExpenseResponse? original,
    DateTime Function() now = DateTime.now,
  }) : super(original == null
            ? ExpenseFormState(paidAt: _wholeSeconds(now()), paymentType: PaymentType.pix, categories: availableCategories)
            : ExpenseFormState(
                original: original,
                amount: original.amount,
                paymentType: original.paymentType,
                fees: original.fees,
                location: original.location ?? '',
                description: original.description ?? '',
                paidAt: original.paidAt ?? _wholeSeconds(now()),
                categoryId: original.categoryId,
                categories: availableCategories,
              ));

  final ExpenseRepository _expenses;
  final CategoryRepository _categories;

  static DateTime _wholeSeconds(DateTime t) => DateTime(t.year, t.month, t.day, t.hour, t.minute, t.second);

  static String? _clean(String text) => text.trim().isEmpty ? null : text.trim();

  void amountChanged(Money? amount) => emit(state.copyWith(amount: () => amount));

  void paymentTypeChanged(PaymentType? type) => emit(state.copyWith(paymentType: () => type));

  void feesChanged(Money? fees) => emit(state.copyWith(fees: () => fees));

  void locationChanged(String location) => emit(state.copyWith(location: location));

  void descriptionChanged(String description) => emit(state.copyWith(description: description));

  void paidAtChanged(DateTime paidAt) => emit(state.copyWith(paidAt: _wholeSeconds(paidAt)));

  void categoryChanged(int? categoryId) => emit(state.copyWith(categoryId: () => categoryId));

  Future<void> createCategory(String name) async {
    final trimmed = name.trim();
    if (trimmed.isEmpty) return;
    try {
      final created = await _categories.create(trimmed);
      if (isClosed) return;
      final categories = [...state.categories, created]..sort((a, b) => a.name.compareTo(b.name));
      emit(state.copyWith(categories: categories, categoryId: () => created.id, error: () => null));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(state.copyWith(error: () => e));
    }
  }

  Future<void> save() async {
    if (state.isEditing) return _update(state.original!);

    emit(state.copyWith(status: FormStatus.saving, error: () => null));
    try {
      await _expenses.create(CreateExpenseRequest(
        amount: state.amount,
        paymentType: state.paymentType,
        fees: state.fees,
        location: _clean(state.location),
        description: _clean(state.description),
        paidAt: state.paidAt,
        categoryId: state.categoryId,
      ));
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.saved));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.failure, error: () => e));
    }
  }

  Future<void> _update(ExpenseResponse original) async {
    Patch<T> diff<T>(T before, T after) => before == after ? Patch<T>.keep() : Patch<T>.set(after);

    final request = UpdateExpenseRequest(
      amount: diff(original.amount, state.amount),
      paymentType: diff(original.paymentType, state.paymentType),
      fees: diff(original.fees, state.fees),
      location: diff(original.location, _clean(state.location)),
      description: diff(original.description, _clean(state.description)),
      paidAt: diff(original.paidAt, state.paidAt),
      categoryId: diff(original.categoryId, state.categoryId),
    );
    if (request.isEmpty) return emit(state.copyWith(status: FormStatus.saved));

    emit(state.copyWith(status: FormStatus.saving, error: () => null));
    try {
      await _expenses.update(original.id, request);
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.saved));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.failure, error: () => e));
    }
  }
}
