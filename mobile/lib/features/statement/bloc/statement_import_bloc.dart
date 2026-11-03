import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/contract.dart';
import '../../../core/contract/money.dart';
import '../../../core/network/api_exception.dart';
import '../../category/data/category_repository.dart';
import '../../category/data/dto/category_dto.dart';
import '../data/dto/statement_dto.dart';
import '../data/statement_repository.dart';

part 'statement_import_event.dart';
part 'statement_import_state.dart';

/// Reviews one bank statement PDF before anything is saved: the user picks
/// which lines become expenses/incomes and adjusts category and description.
class StatementImportBloc extends Bloc<StatementImportEvent, StatementImportState> {
  StatementImportBloc({
    required this._statements,
    required this._categories,
    required this._pdf,
  }) : super(const StatementImportState()) {
    on<StatementImportStarted>(_onStarted);
    on<StatementPasswordSubmitted>(_onPasswordSubmitted);
    on<StatementLineToggled>(
        (event, emit) => _update(emit, event.fingerprint, (l) => l.copyWith(selected: !l.selected)));
    on<StatementLineCategoryChanged>(
        (event, emit) => _update(emit, event.fingerprint, (l) => l.copyWith(categoryId: () => event.categoryId)));
    on<StatementLineDescriptionChanged>(
        (event, emit) => _update(emit, event.fingerprint, (l) => l.copyWith(description: event.description)));
    on<StatementSelectedCategorized>(_onSelectedCategorized);
    on<StatementImportSubmitted>(_onSubmitted);
  }

  final StatementRepository _statements;
  final CategoryRepository _categories;
  final UploadFile _pdf;

  Future<void> _onStarted(StatementImportStarted event, Emitter<StatementImportState> emit) async {
    emit(state.copyWith(status: StatementImportStatus.loading));
    final List<CategoryResponse> categories;
    try {
      categories = await _categories.findAll();
    } on ApiException catch (e) {
      emit(state.copyWith(status: StatementImportStatus.failure, error: () => e));
      return;
    }
    await _read(emit, categories: categories);
  }

  Future<void> _onPasswordSubmitted(StatementPasswordSubmitted event, Emitter<StatementImportState> emit) async {
    emit(state.copyWith(status: StatementImportStatus.loading, wrongPassword: false));
    await _read(emit, categories: state.categories, password: event.password);
  }

  Future<void> _read(Emitter<StatementImportState> emit,
      {required List<CategoryResponse> categories, String? password}) async {
    try {
      final preview = await _statements.preview(_pdf, password: password);
      emit(state.copyWith(
        status: StatementImportStatus.ready,
        categories: categories,
        preview: preview,
        lines: [for (final line in preview.lines) ReviewLine.from(line)],
      ));
    } on ApiException catch (e) {
      final loaded = state.copyWith(categories: categories);
      emit(switch (e.code) {
        ApiErrorCode.statementPasswordRequired => loaded.copyWith(status: StatementImportStatus.needsPassword),
        ApiErrorCode.statementPasswordInvalid =>
          loaded.copyWith(status: StatementImportStatus.needsPassword, wrongPassword: true),
        _ => loaded.copyWith(status: StatementImportStatus.failure, error: () => e),
      });
    }
  }

  void _update(Emitter<StatementImportState> emit, String fingerprint, ReviewLine Function(ReviewLine) change) {
    emit(state.copyWith(lines: [
      for (final line in state.lines) line.line.fingerprint == fingerprint ? change(line) : line,
    ]));
  }

  void _onSelectedCategorized(StatementSelectedCategorized event, Emitter<StatementImportState> emit) {
    emit(state.copyWith(lines: [
      for (final line in state.lines) line.selected ? line.copyWith(categoryId: () => event.categoryId) : line,
    ]));
  }

  Future<void> _onSubmitted(StatementImportSubmitted event, Emitter<StatementImportState> emit) async {
    final selected = state.selected.toList();
    if (selected.isEmpty || state.status == StatementImportStatus.importing) return;

    emit(state.copyWith(status: StatementImportStatus.importing, actionError: () => null));
    try {
      final result = await _statements.importLines(
          ImportStatementRequest([for (final line in selected) line.toRequest()]));
      emit(state.copyWith(status: StatementImportStatus.done, result: result));
    } on ApiException catch (e) {
      emit(state.copyWith(status: StatementImportStatus.ready, actionError: () => e));
    }
  }
}
