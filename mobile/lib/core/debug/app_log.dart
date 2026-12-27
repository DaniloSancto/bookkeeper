import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:equatable/equatable.dart';
import 'package:flutter/foundation.dart';

import '../network/api_client.dart';

enum LogLevel { info, warning, error }

/// Where the event came from: the app itself, or a call to the backend.
enum LogSource { app, api }

class LogEntry extends Equatable {
  const LogEntry({required this.at, required this.level, required this.source, required this.message, this.details});

  factory LogEntry.fromJson(Map<String, Object?> json) => LogEntry(
        at: DateTime.parse(json['at'] as String),
        level: LogLevel.values.byName(json['level'] as String),
        source: LogSource.values.byName(json['source'] as String),
        message: json['message'] as String,
        details: json['details'] as String?,
      );

  final DateTime at;
  final LogLevel level;
  final LogSource source;
  final String message;
  final String? details;

  Map<String, Object?> toJson() => {
        'at': at.toIso8601String(),
        'level': level.name,
        'source': source.name,
        'message': message,
        if (details != null) 'details': details,
      };

  @override
  List<Object?> get props => [at, level, source, message, details];

  @override
  String toString() => '${at.toIso8601String()} [${level.name.toUpperCase()}] [${source.name.toUpperCase()}] $message'
      '${details == null ? '' : '\n$details'}';
}

/// The important events of a debug session, kept only on this device: one JSON
/// object per line in [_file], capped at [maxEntries]. Request and response
/// bodies are never recorded, so no password, token or amount gets in from them.
class AppLog extends ChangeNotifier {
  AppLog({this._file, this.maxEntries = 500, this._clock = DateTime.now});

  /// Restores what previous runs left in [file].
  static Future<AppLog> open(File file, {int maxEntries = 500, DateTime Function() clock = DateTime.now}) async {
    final log = AppLog(file: file, maxEntries: maxEntries, clock: clock);
    await log._restore();
    return log;
  }

  final File? _file;
  final int maxEntries;
  final DateTime Function() _clock;
  final _entries = <LogEntry>[];
  Future<void> _writes = Future.value();
  Object? _lastError;

  /// Newest first.
  List<LogEntry> get entries => _entries.reversed.toList(growable: false);

  /// Completes when everything added so far has reached the file.
  Future<void> get flushed => _writes;

  void add(LogLevel level, LogSource source, String message, {String? details}) {
    final entry = LogEntry(at: _clock(), level: level, source: source, message: message, details: details);
    _entries.add(entry);
    _trim();
    _write((file) => file.writeAsString('${jsonEncode(entry.toJson())}\n', mode: FileMode.append, flush: true));
    _notifyLater();
  }

  /// A bloc error reaches both the bloc observer and the platform's uncaught
  /// error hook; the same error object in a row is recorded once.
  void recordError(Object error, StackTrace? stack, {String? origin}) {
    if (identical(error, _lastError)) return;
    _lastError = error;
    add(LogLevel.error, LogSource.app, origin == null ? '$error' : '$origin: $error', details: stack?.toString());
  }

  /// Every failure, plus successful writes. Successful reads are just noise.
  void recordCall(ApiCall call) {
    final error = call.error;
    if (error == null && call.method == 'GET') return;

    final status = call.status;
    final outcome = [?status, ?error?.code].join(' ');
    final details = [
      if (error != null) ...[
        if (status == null) 'Servidor: ${call.baseUrl}',
        ?error.detail,
        ?call.cause,
        ?error.properties['trace']?.toString(),
      ],
    ].join('\n');
    add(
      switch (status) {
        _ when error == null => LogLevel.info,
        final s? when s < 500 => LogLevel.warning,
        _ => LogLevel.error,
      },
      LogSource.api,
      '${call.method} ${call.path} → $outcome (${call.duration.inMilliseconds} ms)',
      details: details.isEmpty ? null : details,
    );
  }

  Future<void> clear() {
    _entries.clear();
    _write((file) => file.writeAsString('', flush: true));
    _notifyLater();
    return _writes;
  }

  Future<void> _restore() async {
    final file = _file!;
    try {
      if (!await file.exists()) return;
      final content = utf8.decode(await file.readAsBytes(), allowMalformed: true);
      final lines = const LineSplitter().convert(content);
      for (final line in lines) {
        try {
          _entries.add(LogEntry.fromJson(Map<String, Object?>.from(jsonDecode(line) as Map)));
        } catch (_) {
          // A line cut short when the app was killed.
        }
      }
      _trim();
      if (_entries.length != lines.length) {
        _write((file) => file.writeAsString([for (final e in _entries) '${jsonEncode(e.toJson())}\n'].join(), flush: true));
        await _writes;
      }
    } on FileSystemException catch (e) {
      debugPrint('Debug log not restored: $e');
    }
  }

  void _trim() {
    if (_entries.length > maxEntries) _entries.removeRange(0, _entries.length - maxEntries);
  }

  /// Writes run one at a time, in order; a failing one must never break the app.
  void _write(Future<void> Function(File file) action) {
    final file = _file;
    if (file == null) return;
    _writes = _writes.then((_) => action(file)).catchError((Object e) => debugPrint('Debug log not saved: $e'));
  }

  /// Errors are often recorded in the middle of a build, when listeners can't rebuild.
  void _notifyLater() => scheduleMicrotask(notifyListeners);
}
