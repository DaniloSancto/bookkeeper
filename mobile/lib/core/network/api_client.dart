import 'dart:async';

import 'package:dio/dio.dart';

import '../contract/contract.dart';
import 'api_exception.dart';
import 'token_storage.dart';

/// The outcome of one [ApiClient] call, for observers. Deliberately without bodies,
/// query or headers: those carry credentials and financial data.
class ApiCall {
  const ApiCall({
    required this.method,
    required this.path,
    required this.baseUrl,
    required this.duration,
    this.status,
    this.error,
    this.cause,
  });

  final String method;
  final String path;
  final String baseUrl;
  final Duration duration;

  /// Null when no HTTP answer arrived; [cause] then says why.
  final int? status;
  final ApiException? error;
  final String? cause;
}

/// The only door to the backend. Speaks the contract in both directions:
/// sends [RequestDto]s, returns values built by a [Decoder], and turns every
/// failure into an [ApiException]. Authentication is transparent: the access
/// token is attached to each call and, on a 401, the refresh token is rotated
/// once and the call retried.
class ApiClient {
  ApiClient({required String baseUrl, required this._tokens, HttpClientAdapter? adapter, this._onCall})
      : _dio = Dio(_options(baseUrl)),
        _refreshDio = Dio(_options(baseUrl)) {
    if (adapter != null) {
      _dio.httpClientAdapter = adapter;
      _refreshDio.httpClientAdapter = adapter;
    }
    _dio.interceptors.add(QueuedInterceptorsWrapper(onRequest: _attachToken, onError: _refreshOn401));
  }

  static const _authenticatedKey = 'bookkeeper.authenticated';
  static const _retriedKey = 'bookkeeper.retried';

  static BaseOptions _options(String baseUrl) => BaseOptions(
        baseUrl: baseUrl,
        connectTimeout: const Duration(seconds: 10),
        receiveTimeout: const Duration(seconds: 20),
        contentType: Headers.jsonContentType,
        responseType: ResponseType.json,
      );

  final TokenStorage _tokens;
  final Dio _dio;
  final Dio _refreshDio;
  final void Function(ApiCall call)? _onCall;
  final _sessionExpired = StreamController<void>.broadcast();

  /// Fires when the refresh token is no longer accepted: the user must log in again.
  Stream<void> get sessionExpired => _sessionExpired.stream;

  Future<T> get<T>(String path, {Map<String, Object?>? query, required Decoder<T> decode}) async =>
      decode(_asMap(await _send(path, 'GET', query: query)));

  Future<List<T>> getList<T>(String path, {Map<String, Object?>? query, required Decoder<T> decode}) async {
    final data = await _send(path, 'GET', query: query);
    return [for (final item in data as List) decode(_asMap(item))];
  }

  Future<T> post<T>(String path, RequestDto body, {required Decoder<T> decode, bool authenticated = true}) async =>
      decode(_asMap(await _send(path, 'POST', body: body, authenticated: authenticated)));

  Future<void> postVoid(String path, RequestDto body, {bool authenticated = true}) =>
      _send(path, 'POST', body: body, authenticated: authenticated);

  Future<T> patch<T>(String path, RequestDto body, {required Decoder<T> decode}) async =>
      decode(_asMap(await _send(path, 'PATCH', body: body)));

  Future<T> put<T>(String path, RequestDto body, {required Decoder<T> decode}) async =>
      decode(_asMap(await _send(path, 'PUT', body: body)));

  Future<void> delete(String path, {Map<String, Object?>? query}) => _send(path, 'DELETE', query: query);

  /// POSTs [file] as the `file` part of a multipart form, next to the non-null [fields].
  Future<T> upload<T>(String path,
      {required UploadFile file, Map<String, String?> fields = const {}, required Decoder<T> decode}) async {
    final form = FormData.fromMap({
      for (final entry in fields.entries)
        if (entry.value != null) entry.key: entry.value,
      'file': MultipartFile.fromBytes(file.bytes, filename: file.filename),
    });
    return decode(_asMap(await _send(path, 'POST', data: form)));
  }

  Future<Object?> _send(String path, String method,
      {Map<String, Object?>? query, RequestDto? body, Object? data, bool authenticated = true}) async {
    final watch = Stopwatch()..start();
    try {
      final response = await _dio.request<Object?>(
        path,
        data: data ?? body?.toJson(),
        queryParameters: query == null ? null : {
          for (final entry in query.entries)
            if (entry.value != null) entry.key: entry.value,
        },
        options: Options(method: method, extra: {_authenticatedKey: authenticated}),
      );
      _report(method, path, watch, status: response.statusCode);
      return response.data;
    } on DioException catch (e) {
      _reportFailure(method, path, watch, e);
      throw _toApiException(e);
    }
  }

  void _report(String method, String path, Stopwatch watch, {int? status, ApiException? error, String? cause}) =>
      _onCall?.call(ApiCall(
          method: method, path: path, baseUrl: _dio.options.baseUrl, duration: watch.elapsed,
          status: status, error: error, cause: cause));

  void _reportFailure(String method, String path, Stopwatch watch, DioException e) {
    final status = e.response?.statusCode;
    _report(method, path, watch,
        status: status,
        error: _toApiException(e),
        cause: status == null ? '${e.type.name}: ${e.message ?? e.error}' : null);
  }

  static JsonMap _asMap(Object? data) => Map<String, Object?>.from(data as Map);

  static ApiException _toApiException(DioException e) {
    if (e.error is ApiException) return e.error as ApiException;
    final response = e.response;
    if (response == null) return ApiException.network();
    return ApiException.fromProblem(response.statusCode ?? 0, response.data);
  }

  Future<void> _attachToken(RequestOptions options, RequestInterceptorHandler handler) async {
    if (options.extra[_authenticatedKey] != false) {
      final tokens = await _tokens.read();
      if (tokens != null) options.headers['Authorization'] = 'Bearer ${tokens.accessToken}';
    }
    handler.next(options);
  }

  Future<void> _refreshOn401(DioException error, ErrorInterceptorHandler handler) async {
    final options = error.requestOptions;
    final eligible = error.response?.statusCode == 401 &&
        options.extra[_authenticatedKey] != false &&
        options.extra[_retriedKey] != true;
    if (!eligible) return handler.next(error);

    final current = await _tokens.read();
    if (current == null) return handler.next(error);

    // Requests are queued: a concurrent 401 may arrive after another one already
    // rotated the pair. Then the token it was sent with is stale; just retry.
    final sentWith = options.headers['Authorization'];
    var fresh = current;
    if (sentWith == 'Bearer ${current.accessToken}') {
      const path = '/auth/refresh';
      final watch = Stopwatch()..start();
      try {
        final response = await _refreshDio.post<Map<String, Object?>>(
          path,
          data: {'refreshToken': current.refreshToken},
        );
        _report('POST', path, watch, status: response.statusCode);
        fresh = AuthTokens(
          accessToken: response.data!['accessToken'] as String,
          refreshToken: response.data!['refreshToken'] as String,
        );
        await _tokens.save(fresh);
      } on DioException catch (refreshError) {
        _reportFailure('POST', path, watch, refreshError);
        // Only a rejected token ends the session. Offline or with the server
        // failing it is still good, and the next call tries again.
        if (refreshError.response?.statusCode != 401) return handler.next(refreshError);
        await _tokens.clear();
        _sessionExpired.add(null);
        return handler.next(error);
      }
    }

    options.extra[_retriedKey] = true;
    options.headers['Authorization'] = 'Bearer ${fresh.accessToken}';
    // A multipart body is a one-shot stream: the first attempt already consumed it.
    final data = options.data;
    if (data is FormData) options.data = data.clone();
    try {
      handler.resolve(await _dio.fetch<Object?>(options));
    } on DioException catch (retryError) {
      handler.next(retryError);
    }
  }
}
