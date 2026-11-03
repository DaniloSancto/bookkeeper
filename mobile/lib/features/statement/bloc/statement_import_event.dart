part of 'statement_import_bloc.dart';

sealed class StatementImportEvent extends Equatable {
  const StatementImportEvent();

  @override
  List<Object?> get props => [];
}

/// Reads the picked PDF (and the categories to choose from).
final class StatementImportStarted extends StatementImportEvent {
  const StatementImportStarted();
}

final class StatementPasswordSubmitted extends StatementImportEvent {
  const StatementPasswordSubmitted(this.password);

  final String password;

  @override
  List<Object?> get props => [password];
}

final class StatementLineToggled extends StatementImportEvent {
  const StatementLineToggled(this.fingerprint);

  final String fingerprint;

  @override
  List<Object?> get props => [fingerprint];
}

final class StatementLineCategoryChanged extends StatementImportEvent {
  const StatementLineCategoryChanged(this.fingerprint, this.categoryId);

  final String fingerprint;

  /// Null leaves the line without a category.
  final int? categoryId;

  @override
  List<Object?> get props => [fingerprint, categoryId];
}

final class StatementLineDescriptionChanged extends StatementImportEvent {
  const StatementLineDescriptionChanged(this.fingerprint, this.description);

  final String fingerprint;
  final String description;

  @override
  List<Object?> get props => [fingerprint, description];
}

/// Applies one category to every selected line.
final class StatementSelectedCategorized extends StatementImportEvent {
  const StatementSelectedCategorized(this.categoryId);

  final int? categoryId;

  @override
  List<Object?> get props => [categoryId];
}

final class StatementImportSubmitted extends StatementImportEvent {
  const StatementImportSubmitted();
}
