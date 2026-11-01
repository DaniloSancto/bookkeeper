
import 'package:bookkeeper/core/contract/contract.dart';
import 'package:bookkeeper/core/network/api_client.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/core/network/token_storage.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../support/fake_adapter.dart';

class Echo implements RequestDto {
  const Echo(this.value);

  final String value;

  @override
  JsonMap toJson() => {'value': value};
}

void main() {
  late FakeAdapter adapter;
  late InMemoryTokenStorage tokens;
  late ApiClient client;

  setUp(() {
    adapter = FakeAdapter((_) => json({}, 200));
    tokens = InMemoryTokenStorage(const AuthTokens(accessToken: 'access-1', refreshToken: 'refresh-1'));
    client = ApiClient(baseUrl: 'http://api.test', tokens: tokens, adapter: adapter);
  });

  test('sends the bearer token and decodes the typed response', () async {
    adapter.handler = (_) => json([{'value': 'a'}, {'value': 'b'}], 200);

    final values = await client.getList('/things', decode: (j) => j['value'] as String);

    expect(values, ['a', 'b']);
    expect(adapter.requests.single.headers['Authorization'], 'Bearer access-1');
  });

  test('drops null query parameters', () async {
    await client.get('/things', query: {'from': '2026-10-01', 'to': null}, decode: (j) => j);

    expect(adapter.requests.single.uri.queryParameters, {'from': '2026-10-01'});
  });

  test('public calls carry no token', () async {
    await client.post('/auth/login', const Echo('x'), decode: (j) => j, authenticated: false);

    expect(adapter.requests.single.headers.containsKey('Authorization'), isFalse);
    expect(adapter.requests.single.data, {'value': 'x'});
  });

  test('maps a problem response into ApiException', () async {
    adapter.handler = (_) => json(
        {'status': 404, 'title': 'Not Found', 'detail': 'Expense not found with id: 9', 'code': 'EXPENSE_NOT_FOUND'},
        404,
        contentType: 'application/problem+json');

    await expectLater(
      client.get('/expenses/9', decode: (j) => j),
      throwsA(isA<ApiException>()
          .having((e) => e.code, 'code', ApiErrorCode.expenseNotFound)
          .having((e) => e.status, 'status', 404)),
    );
  });

  test('on 401 refreshes once, stores the rotated pair and retries the request', () async {
    adapter.handler = (options) {
      if (options.path.endsWith('/auth/refresh')) {
        expect(options.data, {'refreshToken': 'refresh-1'});
        return json({'accessToken': 'access-2', 'refreshToken': 'refresh-2', 'tokenType': 'Bearer', 'expiresIn': 900},
            200);
      }
      return options.headers['Authorization'] == 'Bearer access-2' ? json({'ok': true}, 200) : json(null, 401);
    };

    final body = await client.get('/users/me', decode: (j) => j);

    expect(body, {'ok': true});
    expect(await tokens.read(), const AuthTokens(accessToken: 'access-2', refreshToken: 'refresh-2'));
    expect(adapter.requests.map((r) => r.path), ['/users/me', '/auth/refresh', '/users/me']);
  });

  test('when refresh is rejected the session ends: tokens cleared and listeners told', () async {
    adapter.handler = (options) => options.path.endsWith('/auth/refresh')
        ? json({'status': 401, 'code': 'INVALID_REFRESH_TOKEN', 'title': 'Unauthorized', 'detail': 'x'}, 401)
        : json(null, 401);
    final expired = expectLater(client.sessionExpired, emits(null));

    await expectLater(
      client.get('/users/me', decode: (j) => j),
      throwsA(isA<ApiException>().having((e) => e.status, 'status', 401)),
    );
    await expired;
    expect(await tokens.read(), isNull);
  });
}
