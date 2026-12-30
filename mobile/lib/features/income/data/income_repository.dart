import '../../../core/network/api_client.dart';
import '../../../core/period/year_month.dart';
import 'dto/income_dto.dart';

abstract interface class IncomeRepository {
  /// Incomes received from the first day of [from] through the last day of [to].
  Future<List<IncomeResponse>> findByPeriod(YearMonth from, YearMonth to);

  Future<IncomeResponse> create(CreateIncomeRequest request);

  Future<IncomeResponse> update(int id, UpdateIncomeRequest request);

  /// Without [cascade], deleting the money received from a loan fails with a
  /// cascade conflict: it deletes the whole loan.
  Future<void> delete(int id, {bool cascade = false});
}

class ApiIncomeRepository implements IncomeRepository {
  ApiIncomeRepository(this._client);

  final ApiClient _client;

  @override
  Future<List<IncomeResponse>> findByPeriod(YearMonth from, YearMonth to) =>
      _client.getList('/incomes', query: YearMonth.periodQuery(from, to), decode: IncomeResponse.fromJson);

  @override
  Future<IncomeResponse> create(CreateIncomeRequest request) =>
      _client.post('/incomes', request, decode: IncomeResponse.fromJson);

  @override
  Future<IncomeResponse> update(int id, UpdateIncomeRequest request) =>
      _client.patch('/incomes/$id', request, decode: IncomeResponse.fromJson);

  @override
  Future<void> delete(int id, {bool cascade = false}) =>
      _client.delete('/incomes/$id', query: cascade ? {'cascade': 'true'} : null);
}
