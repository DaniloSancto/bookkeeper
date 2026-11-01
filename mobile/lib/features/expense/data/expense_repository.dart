import '../../../core/network/api_client.dart';
import '../../../core/period/year_month.dart';
import 'dto/expense_dto.dart';

abstract interface class ExpenseRepository {
  /// Expenses paid from the first day of [from] through the last day of [to].
  Future<List<ExpenseResponse>> findByPeriod(YearMonth from, YearMonth to);

  Future<ExpenseResponse> create(CreateExpenseRequest request);

  Future<ExpenseResponse> update(int id, UpdateExpenseRequest request);

  /// Without [cascade], deleting a loan installment's expense fails with a
  /// cascade conflict naming the installment that would be reopened.
  Future<void> delete(int id, {bool cascade = false});
}

class ApiExpenseRepository implements ExpenseRepository {
  ApiExpenseRepository(this._client);

  final ApiClient _client;

  @override
  Future<List<ExpenseResponse>> findByPeriod(YearMonth from, YearMonth to) =>
      _client.getList('/expenses', query: YearMonth.periodQuery(from, to), decode: ExpenseResponse.fromJson);

  @override
  Future<ExpenseResponse> create(CreateExpenseRequest request) =>
      _client.post('/expenses', request, decode: ExpenseResponse.fromJson);

  @override
  Future<ExpenseResponse> update(int id, UpdateExpenseRequest request) =>
      _client.patch('/expenses/$id', request, decode: ExpenseResponse.fromJson);

  @override
  Future<void> delete(int id, {bool cascade = false}) =>
      _client.delete('/expenses/$id', query: cascade ? {'cascade': 'true'} : null);
}
