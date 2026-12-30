import 'package:dio/dio.dart';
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

  group('reports each call once, plus the refresh behind it', () {
    late List<ApiCall> calls;

    setUp(() {
      calls = [];
      client = ApiClient(baseUrl: 'http://api.test', tokens: tokens, adapter: adapter, onCall: calls.add);
    });

    test('success', () async {
      adapter.handler = (_) => json({}, 201);
      await client.post('/things', const Echo('secret'), decode: (j) => j);

      expect((calls.single.method, calls.single.path, calls.single.status), ('POST', '/things', 201));
      expect(calls.single.error, isNull);
    });

    test('a 401 recovered by the refresh is a success, after the refresh itself', () async {
      adapter.handler = (options) => options.path.endsWith('/auth/refresh')
          ? json({'accessToken': 'access-2', 'refreshToken': 'refresh-2'}, 200)
          : json({}, options.headers['Authorization'] == 'Bearer access-2' ? 200 : 401);
      await client.get('/things', decode: (j) => j);

      expect([for (final c in calls) (c.method, c.path, c.status)],
          [('POST', '/auth/refresh', 200), ('GET', '/things', 200)]);
    });

    test('a rejected refresh is reported with its reason', () async {
      adapter.handler = (options) => options.path.endsWith('/auth/refresh')
          ? json({'status': 401, 'code': 'INVALID_REFRESH_TOKEN'}, 401)
          : json(null, 401);
      await expectLater(client.get('/things', decode: (j) => j), throwsA(isA<ApiException>()));

      expect([for (final c in calls) (c.path, c.status)], [('/auth/refresh', 401), ('/things', 401)]);
      expect(calls.first.error!.code, ApiErrorCode.invalidRefreshToken);
    });

    test('failure', () async {
      adapter.handler = (_) => json({'status': 404, 'code': 'EXPENSE_NOT_FOUND'}, 404);
      await expectLater(client.get('/things', decode: (j) => j), throwsA(isA<ApiException>()));

      expect(calls.single.status, 404);
      expect(calls.single.error!.code, ApiErrorCode.expenseNotFound);
    });

    test('no answer keeps the underlying cause', () async {
      adapter.handler = (options) =>
          throw DioException.connectionError(requestOptions: options, reason: 'Connection refused');
      await expectLater(client.get('/things', decode: (j) => j), throwsA(isA<ApiException>()));

      expect(calls.single.status, isNull);
      expect(calls.single.error!.code, ApiErrorCode.network);
      expect(calls.single.cause, contains('Connection refused'));
    });
  });

  test('uploads a file as multipart with its text fields, dropping null ones', () async {
    adapter.handler = (_) => json({'value': 'read'}, 200);

    final value = await client.upload('/files', file: const UploadFile(bytes: [37, 80, 68, 70], filename: 'x.pdf'),
        fields: {'password': '123', 'note': null}, decode: (j) => j['value'] as String);

    expect(value, 'read');
    final request = adapter.requests.single;
    expect(request.method, 'POST');
    expect(request.headers['Authorization'], 'Bearer access-1');
    expect(request.contentType, startsWith('multipart/form-data'));
    final form = request.data as FormData;
    expect(form.fields.map((f) => '${f.key}=${f.value}'), ['password=123']);
    expect(form.files.single.key, 'file');
    expect(form.files.single.value.filename, 'x.pdf');
    expect(form.files.single.value.length, 4);
  });

  test('a multipart upload is sent again after the 401 refresh', () async {
    adapter.handler = (options) {
      if (options.path.endsWith('/auth/refresh')) {
        return json({'accessToken': 'access-2', 'refreshToken': 'refresh-2', 'tokenType': 'Bearer', 'expiresIn': 900},
            200);
      }
      return options.headers['Authorization'] == 'Bearer access-2' ? json({'ok': true}, 200) : json(null, 401);
    };

    final body = await client.upload('/files', file: const UploadFile(bytes: [1, 2], filename: 'x.pdf'),
        decode: (j) => j);

    expect(body, {'ok': true});
    expect(adapter.requests.map((r) => r.path), ['/files', '/auth/refresh', '/files']);
    expect((adapter.requests.last.data as FormData).files.single.value.filename, 'x.pdf');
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

  group('a refresh that fails without being rejected keeps the session', () {
    late bool expired;

    setUp(() {
      expired = false;
      client.sessionExpired.listen((_) => expired = true);
    });

    Future<ApiException> failure() async {
      try {
        await client.get('/users/me', decode: (j) => j);
      } on ApiException catch (e) {
        return e;
      }
      return fail('should have failed');
    }

    test('no connection', () async {
      adapter.handler = (options) => options.path.endsWith('/auth/refresh')
          ? throw DioException.connectionError(requestOptions: options, reason: 'Connection refused')
          : json(null, 401);

      expect((await failure()).code, ApiErrorCode.network);
      expect(await tokens.read(), const AuthTokens(accessToken: 'access-1', refreshToken: 'refresh-1'));
      expect(expired, isFalse);
    });

    test('server error, and the next call refreshes normally', () async {
      adapter.handler = (options) => options.path.endsWith('/auth/refresh')
          ? json({'status': 503, 'code': 'SERVICE_UNAVAILABLE'}, 503)
          : json(null, 401);

      expect((await failure()).status, 503);
      expect(expired, isFalse);

      adapter.handler = (options) => options.path.endsWith('/auth/refresh')
          ? json({'accessToken': 'access-2', 'refreshToken': 'refresh-2'}, 200)
          : json({'ok': true}, options.headers['Authorization'] == 'Bearer access-2' ? 200 : 401);
      expect(await client.get('/users/me', decode: (j) => j), {'ok': true});
    });
  });
}
