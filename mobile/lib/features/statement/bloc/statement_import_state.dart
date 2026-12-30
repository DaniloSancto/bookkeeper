part of 'statement_import_bloc.dart';

enum StatementImportStatus { initial, loading, needsPassword, ready, importing, done, failure }

/// A statement line under review, with the user's choices.
class ReviewLine extends Equatable {
  const ReviewLine({required this.line, required this.selected, this.categoryId, required this.description});

  /// Only real spending/income not recorded yet starts selected.
  factory ReviewLine.from(StatementLineResponse line) => ReviewLine(
        line: line,
        selected: line.kind == StatementLineKind.regular && !line.duplicate && !line.possibleDuplicate,
        categoryId: line.suggestedCategoryId,
        description: line.description ?? '',
      );

  final StatementLineResponse line;
  final bool selected;
  final int? categoryId;
  final String description;

  /// The category still is the one suggested from the user's history.
  bool get isSuggestion => categoryId != null && categoryId == line.suggestedCategoryId;

  ImportStatementLineRequest toRequest() => ImportStatementLineRequest(
        fingerprint: line.fingerprint,
        type: line.type,
        date: line.date,
        amount: line.amount,
        description: description.trim().isEmpty ? null : description.trim(),
        paymentType: line.paymentType,
        categoryId: categoryId,
        merchantKey: line.merchantKey,
      );

  ReviewLine copyWith({bool? selected, int? Function()? categoryId, String? description}) => ReviewLine(
        line: line,
        selected: selected ?? this.selected,
        categoryId: categoryId == null ? this.categoryId : categoryId(),
        description: description ?? this.description,
      );

  @override
  List<Object?> get props => [line, selected, categoryId, description];
}

class StatementImportState extends Equatable {
  const StatementImportState({
    this.status = StatementImportStatus.initial,
    this.preview,
    this.categories = const [],
    this.lines = const [],
    this.wrongPassword = false,
    this.error,
    this.actionError,
    this.result,
  });

  final StatementImportStatus status;
  final StatementPreviewResponse? preview;
  final List<CategoryResponse> categories;

  /// In statement order.
  final List<ReviewLine> lines;

  /// The last password submitted did not open the PDF.
  final bool wrongPassword;

  /// Why the statement could not be read.
  final ApiException? error;

  /// Why the last import failed (shown once; the review stays as it is).
  final ApiException? actionError;
  final ImportStatementResponse? result;

  Iterable<ReviewLine> get selected => lines.where((l) => l.selected);

  int get selectedCount => selected.length;

  int get suggestedCount => selected.where((l) => l.isSuggestion).length;

  Money get selectedExpenses => _total(StatementLineType.expense);

  Money get selectedIncomes => _total(StatementLineType.income);

  Money _total(StatementLineType type) =>
      selected.where((l) => l.line.type == type).fold(Money.zero, (sum, l) => sum + l.line.amount);

  StatementImportState copyWith({
    StatementImportStatus? status,
    StatementPreviewResponse? preview,
    List<CategoryResponse>? categories,
    List<ReviewLine>? lines,
    bool? wrongPassword,
    ApiException? Function()? error,
    ApiException? Function()? actionError,
    ImportStatementResponse? result,
  }) =>
      StatementImportState(
        status: status ?? this.status,
        preview: preview ?? this.preview,
        categories: categories ?? this.categories,
        lines: lines ?? this.lines,
        wrongPassword: wrongPassword ?? this.wrongPassword,
        error: error == null ? this.error : error(),
        actionError: actionError == null ? this.actionError : actionError(),
        result: result ?? this.result,
      );

  @override
  List<Object?> get props => [status, preview, categories, lines, wrongPassword, error, actionError, result];
}
