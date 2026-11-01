import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

typedef Handler = ResponseBody Function(RequestOptions options);

/// Stands in for the network: records each request and answers with [handler].
class FakeAdapter implements HttpClientAdapter {
  FakeAdapter([Handler? handler]) : handler = handler ?? ((_) => json({}, 200));

  Handler handler;
  final requests = <RequestOptions>[];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    return handler(options);
  }

  @override
  void close({bool force = false}) {}
}

ResponseBody json(Object? body, int status, {String contentType = 'application/json'}) =>
    ResponseBody.fromString(body == null ? '' : jsonEncode(body), status, headers: {
      Headers.contentTypeHeader: [contentType],
    });
