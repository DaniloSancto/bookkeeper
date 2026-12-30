import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/contract/patch.dart';
import '../../../core/form/form_status.dart';
import '../../../core/network/api_exception.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../data/dto/income_dto.dart';
import '../data/income_repository.dart';

export '../../../core/form/form_status.dart';

part 'income_form_state.dart';

/// Create/edit sheet for one income. Edits send only the changed fields, so
/// renaming loan money never touches its amount (only the loan may change it).
class IncomeFormCubit extends Cubit<IncomeFormState> {
  IncomeFormCubit({
    required this._incomes,
    required this._categories,
    required List<CategoryResponse> availableCategories,
    IncomeResponse? original,
    DateTime Function() now = DateTime.now,
  }) : super(original == null
            ? IncomeFormState(receivedOn: _day(now()), categories: availableCategories)
            : IncomeFormState(
                original: original,
                amount: original.amount,
                source: original.source ?? '',
                receivedOn: original.receivedOn,
                categoryId: original.categoryId,
                categories: availableCategories,
              ));

  final IncomeRepository _incomes;
  final CategoryRepository _categories;

  static DateTime _day(DateTime t) => DateTime(t.year, t.month, t.day);

  static String? _clean(String text) => text.trim().isEmpty ? null : text.trim();

  void amountChanged(Money? amount) => emit(state.copyWith(amount: () => amount));

  void sourceChanged(String source) => emit(state.copyWith(source: source));

  void receivedOnChanged(DateTime date) => emit(state.copyWith(receivedOn: _day(date)));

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
    final original = state.original;
    if (original == null) {
      return _submit(() => _incomes.create(CreateIncomeRequest(
            amount: state.amount,
            source: _clean(state.source),
            receivedOn: state.receivedOn,
            categoryId: state.categoryId,
          )));
    }

    Patch<T> diff<T>(T before, T after) => before == after ? Patch<T>.keep() : Patch<T>.set(after);
    final request = UpdateIncomeRequest(
      amount: diff(original.amount, state.amount),
      source: diff(original.source, _clean(state.source)),
      receivedOn: diff(original.receivedOn, state.receivedOn),
      categoryId: diff(original.categoryId, state.categoryId),
    );
    if (request.isEmpty) return emit(state.copyWith(status: FormStatus.saved));
    return _submit(() => _incomes.update(original.id, request));
  }

  Future<void> _submit(Future<IncomeResponse> Function() send) async {
    emit(state.copyWith(status: FormStatus.saving, error: () => null));
    try {
      await send();
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.saved));
    } on ApiException catch (e) {
      if (isClosed) return;
      emit(state.copyWith(status: FormStatus.failure, error: () => e));
    }
  }
}
