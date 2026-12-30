import 'dart:io';

import 'package:bookkeeper/core/debug/app_log.dart';
import 'package:bookkeeper/core/network/api_client.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  late Directory dir;
  late File file;

  setUp(() {
    dir = Directory.systemTemp.createTempSync('app_log_test');
    file = File('${dir.path}/debug_logs.jsonl');
  });

  tearDown(() => dir.deleteSync(recursive: true));

  test('entries survive a restart, newest first', () async {
    final log = await AppLog.open(file, clock: () => DateTime(2026, 12, 27, 14, 35));
    log.add(LogLevel.info, LogSource.app, 'first');
    log.add(LogLevel.error, LogSource.api, 'second', details: 'line 1\nline 2');
    await log.flushed;

    final reopened = await AppLog.open(file);

    expect(reopened.entries.map((e) => e.message), ['second', 'first']);
    expect(reopened.entries.first, log.entries.first);
    expect(reopened.entries.first.details, 'line 1\nline 2');
    expect(reopened.entries.first.at, DateTime(2026, 12, 27, 14, 35));
  });

  test('keeps only the most recent entries, in memory and on disk', () async {
    final log = await AppLog.open(file, maxEntries: 3);
    for (var i = 1; i <= 5; i++) {
      log.add(LogLevel.info, LogSource.app, '$i');
    }
    await log.flushed;
    expect(log.entries.map((e) => e.message), ['5', '4', '3']);

    final reopened = await AppLog.open(file, maxEntries: 3);

    expect(reopened.entries.map((e) => e.message), ['5', '4', '3']);
    expect(file.readAsLinesSync(), hasLength(3));
  });

  test('skips a line cut short by a crash', () async {
    final log = await AppLog.open(file);
    log.add(LogLevel.info, LogSource.app, 'ok');
    await log.flushed;
    file.writeAsStringSync('{"at":"2026-', mode: FileMode.append);

    final reopened = await AppLog.open(file);
    reopened.add(LogLevel.info, LogSource.app, 'after');
    await reopened.flushed;

    expect((await AppLog.open(file)).entries.map((e) => e.message), ['after', 'ok']);
  });

  test('clear erases memory and disk', () async {
    final log = await AppLog.open(file);
    log.add(LogLevel.info, LogSource.app, 'x');
    await log.clear();

    expect(log.entries, isEmpty);
    expect((await AppLog.open(file)).entries, isEmpty);
  });

  test('an unwritable file never breaks the app', () async {
    final log = await AppLog.open(File('${dir.path}/missing/dir/log.jsonl'));
    log.add(LogLevel.info, LogSource.app, 'x');
    await log.flushed;

    expect(log.entries, hasLength(1));
  });

  test('the same error reported by two hooks is logged once', () {
    final log = AppLog();
    final error = StateError('boom');
    log.recordError(error, StackTrace.current, origin: 'ExpensesBloc');
    log.recordError(error, StackTrace.current);

    expect(log.entries.single.message, 'ExpensesBloc: Bad state: boom');
    expect(log.entries.single.level, LogLevel.error);
    expect(log.entries.single.details, contains('app_log_test.dart'));
  });

  group('API calls', () {
    ApiCall call(String method, {int? status, ApiException? error, String? cause}) => ApiCall(
        method: method, path: '/expenses', baseUrl: 'http://api.test', duration: const Duration(milliseconds: 42),
        status: status, error: error, cause: cause);

    test('every success is recorded, reads and writes', () {
      final log = AppLog();
      log.recordCall(call('GET', status: 200));
      log.recordCall(call('POST', status: 201));

      expect([for (final e in log.entries) e.message],
          ['POST /expenses → 201 (42 ms)', 'GET /expenses → 200 (42 ms)']);
      expect(log.entries.map((e) => (e.level, e.source)), everyElement((LogLevel.info, LogSource.api)));
    });

    test('4xx is a warning carrying the problem code', () {
      final log = AppLog();
      log.recordCall(call('GET',
          status: 404, error: const ApiException(status: 404, code: 'EXPENSE_NOT_FOUND', detail: 'Expense 9')));

      expect(log.entries.single.level, LogLevel.warning);
      expect(log.entries.single.message, 'GET /expenses → 404 EXPENSE_NOT_FOUND (42 ms)');
      expect(log.entries.single.details, contains('Expense 9'));
    });

    test('5xx is an error carrying the backend stack trace', () {
      final log = AppLog();
      log.recordCall(call('GET', status: 500, error: ApiException.fromProblem(500,
          const {'status': 500, 'error': 'Internal Server Error', 'trace': 'java.lang.NullPointerException\n\tat X'})));

      expect(log.entries.single.level, LogLevel.error);
      expect(log.entries.single.details, contains('java.lang.NullPointerException\n\tat X'));
    });

    test('no connection says which address was tried and why it failed', () {
      final log = AppLog();
      log.recordCall(call('GET', error: ApiException.network(), cause: 'Connection refused'));

      expect(log.entries.single.level, LogLevel.error);
      expect(log.entries.single.message, 'GET /expenses → NETWORK_ERROR (42 ms)');
      expect(log.entries.single.details, allOf(contains('http://api.test'), contains('Connection refused')));
    });
  });
}
