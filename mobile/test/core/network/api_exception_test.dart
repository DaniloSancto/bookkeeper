import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('parses the backend problem contract including extra properties', () {
    final error = ApiException.fromProblem(409, {
      'type': 'about:blank',
      'title': 'Conflict',
      'status': 409,
      'detail': 'Deleting this expense reopens installment 2 of loan 5',
      'instance': '/expenses/10',
      'code': 'EXPENSE_LINKED_TO_LOAN',
      'loanId': 5,
      'installmentNumber': 2,
    });

    expect(error.status, 409);
    expect(error.code, ApiErrorCode.expenseLinkedToLoan);
    expect(error.detail, 'Deleting this expense reopens installment 2 of loan 5');
    expect(error.properties['loanId'], 5);
    expect(error.properties['installmentNumber'], 2);
    expect(error.isCascadeConflict, isTrue);
  });

  test('a body outside the contract still becomes an ApiException', () {
    final error = ApiException.fromProblem(502, 'Bad Gateway');

    expect(error.status, 502);
    expect(error.code, ApiErrorCode.unknown);
    expect(error.isCascadeConflict, isFalse);
  });

  test('network failures have their own code', () {
    expect(ApiException.network().code, ApiErrorCode.network);
  });
}
