import 'package:equatable/equatable.dart';

/// Stable `code` values of the backend problem contract. UI decisions branch
/// on these, never on the human-readable `detail`.
abstract final class ApiErrorCode {
  static const invalidCredentials = 'INVALID_CREDENTIALS';
  static const invalidRefreshToken = 'INVALID_REFRESH_TOKEN';
  static const tooManyLoginAttempts = 'TOO_MANY_LOGIN_ATTEMPTS';
  static const registrationClosed = 'REGISTRATION_CLOSED';
  static const emailInUse = 'EMAIL_IN_USE';
  static const categoryNameInUse = 'CATEGORY_NAME_IN_USE';
  static const categoryNotFound = 'CATEGORY_NOT_FOUND';
  static const expenseNotFound = 'EXPENSE_NOT_FOUND';
  static const expenseLinkedToLoan = 'EXPENSE_LINKED_TO_LOAN';
  static const incomeNotFound = 'INCOME_NOT_FOUND';
  static const incomeLinkedToLoan = 'INCOME_LINKED_TO_LOAN';
  static const loanHasPaidInstallments = 'LOAN_HAS_PAID_INSTALLMENTS';
  static const loanNotFound = 'LOAN_NOT_FOUND';
  static const installmentNotFound = 'INSTALLMENT_NOT_FOUND';
  static const installmentAlreadyPaid = 'INSTALLMENT_ALREADY_PAID';
  static const installmentNotPaid = 'INSTALLMENT_NOT_PAID';
  static const invalidLoan = 'INVALID_LOAN';
  static const malformedRequest = 'MALFORMED_REQUEST';
  static const invalidDateRange = 'INVALID_DATE_RANGE';
  static const statementPasswordRequired = 'STATEMENT_PASSWORD_REQUIRED';
  static const statementPasswordInvalid = 'STATEMENT_PASSWORD_INVALID';
  static const statementUnrecognized = 'STATEMENT_UNRECOGNIZED';
  static const statementUnreadable = 'STATEMENT_UNREADABLE';
  static const statementImportInvalid = 'STATEMENT_IMPORT_INVALID';

  /// Client-side only: the request never got an HTTP answer.
  static const network = 'NETWORK_ERROR';

  /// Client-side only: the answer did not follow the problem contract.
  static const unknown = 'UNKNOWN';

  static const _cascadeConflicts = {expenseLinkedToLoan, incomeLinkedToLoan, loanHasPaidInstallments};
}

/// An API error as described by the backend problem contract
/// (`{status, title, detail, code, ...extra}`).
class ApiException extends Equatable implements Exception {
  const ApiException({
    required this.status,
    required this.code,
    this.title,
    this.detail,
    this.properties = const {},
  });

  factory ApiException.fromProblem(int status, Object? body) {
    if (body is! Map) {
      return ApiException(status: status, code: ApiErrorCode.unknown, detail: body?.toString());
    }
    final json = Map<String, Object?>.from(body);
    const standard = {'type', 'title', 'status', 'detail', 'instance', 'code'};
    return ApiException(
      status: (json['status'] as num?)?.toInt() ?? status,
      code: json['code'] as String? ?? ApiErrorCode.unknown,
      title: json['title'] as String?,
      detail: json['detail'] as String?,
      properties: {
        for (final entry in json.entries)
          if (!standard.contains(entry.key)) entry.key: entry.value,
      },
    );
  }

  factory ApiException.network() =>
      const ApiException(status: 0, code: ApiErrorCode.network, detail: 'Sem conexão com o servidor');

  final int status;
  final String code;
  final String? title;
  final String? detail;

  /// Extra context a problem carries, e.g. `loanId` on a cascade conflict.
  final Map<String, Object?> properties;

  /// A 409 that only asks for confirmation: repeating with `cascade=true` proceeds.
  bool get isCascadeConflict => ApiErrorCode._cascadeConflicts.contains(code);

  /// No answer, or the server failed: says nothing about the request or the session.
  bool get isTemporary => code == ApiErrorCode.network || status >= 500;

  @override
  List<Object?> get props => [status, code, title, detail, properties];

  @override
  String toString() => 'ApiException($status $code: $detail)';
}
