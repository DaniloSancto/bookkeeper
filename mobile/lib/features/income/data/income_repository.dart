import '../../../core/network/api_client.dart';
import '../../../core/period/year_month.dart';
import 'dto/income_dto.dart';

abstract interface class IncomeRepository {
  /// Incomes received from the first day of [from] through the last day of [to].
  Future<List<IncomeResponse>> findByPeriod(YearMonth from, YearMonth to);
}

class ApiIncomeRepository implements IncomeRepository {
  ApiIncomeRepository(this._client);

  final ApiClient _client;

  @override
  Future<List<IncomeResponse>> findByPeriod(YearMonth from, YearMonth to) =>
      _client.getList('/incomes', query: YearMonth.periodQuery(from, to), decode: IncomeResponse.fromJson);
}
