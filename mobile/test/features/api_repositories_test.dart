import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/contract/patch.dart';
import 'package:bookkeeper/core/network/api_client.dart';
import 'package:bookkeeper/core/network/token_storage.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/auth/data/auth_repository.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/expense/data/expense_repository.dart';
import 'package:bookkeeper/features/income/data/income_repository.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/fake_adapter.dart';

void main() {
  late FakeAdapter adapter;
  late InMemoryTokenStorage tokens;
  late ApiClient client;

  setUp(() {
    adapter = FakeAdapter();
    tokens = InMemoryTokenStorage(const AuthTokens(accessToken: 'a', refreshToken: 'r'));
    client = ApiClient(baseUrl: 'http://api.test', tokens: tokens, adapter: adapter);
  });

  group('ApiExpenseRepository', () {
    test('lists a period through the from/to filter', () async {
      adapter.handler = (_) => json([
            {'id': 1, 'amount': 10, 'paidAt': '2026-09-03T10:00:00'},
          ], 200);

      final expenses = await ApiExpenseRepository(client).findByPeriod(const YearMonth(2026, 9), const YearMonth(2026, 10));

      expect(expenses.single.amount, const Money(1000));
      expect(adapter.requests.single.uri.path, '/expenses');
      expect(adapter.requests.single.uri.queryParameters, {'from': '2026-09-01', 'to': '2026-10-31'});
    });

    test('patches only the sent fields', () async {
      adapter.handler = (_) => json({'id': 5}, 200);

      await ApiExpenseRepository(client).update(5, UpdateExpenseRequest(description: const Patch.set('Café')));

      expect(adapter.requests.single.method, 'PATCH');
      expect(adapter.requests.single.uri.path, '/expenses/5');
      expect(adapter.requests.single.data, {'description': 'Café'});
    });

    test('delete carries the cascade confirmation', () async {
      adapter.handler = (_) => json(null, 204);

      await ApiExpenseRepository(client).delete(5, cascade: true);

      expect(adapter.requests.single.method, 'DELETE');
      expect(adapter.requests.single.uri.queryParameters, {'cascade': 'true'});
    });
  });

  test('ApiIncomeRepository lists a period', () async {
    adapter.handler = (_) => json([
          {'id': 1, 'amount': 100, 'receivedOn': '2026-10-05', 'loanId': null},
        ], 200);

    final incomes = await ApiIncomeRepository(client).findByPeriod(const YearMonth(2026, 10), const YearMonth(2026, 10));

    expect(incomes.single.receivedOn, DateTime(2026, 10, 5));
    expect(adapter.requests.single.uri.queryParameters, {'from': '2026-10-01', 'to': '2026-10-31'});
  });

  group('ApiAuthRepository', () {
    test('login stores the issued pair without sending a stale bearer', () async {
      adapter.handler = (_) => json({'accessToken': 'new-a', 'refreshToken': 'new-r', 'tokenType': 'Bearer', 'expiresIn': 900}, 200);

      await ApiAuthRepository(client, tokens).login(email: 'a@b.c', password: 'x');

      expect(adapter.requests.single.uri.path, '/auth/login');
      expect(adapter.requests.single.headers.containsKey('Authorization'), isFalse);
      expect(await tokens.read(), const AuthTokens(accessToken: 'new-a', refreshToken: 'new-r'));
    });

    test('logout revokes the refresh token and forgets the session even if the call fails', () async {
      adapter.handler = (_) => json(null, 500);

      await ApiAuthRepository(client, tokens).logout();

      expect(adapter.requests.single.uri.path, '/auth/logout');
      expect(adapter.requests.single.data, {'refreshToken': 'r'});
      expect(await tokens.read(), isNull);
    });
  });
}
