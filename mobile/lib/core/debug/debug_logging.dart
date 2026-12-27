import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:path_provider/path_provider.dart';
import 'package:sensors_plus/sensors_plus.dart';

import 'app_log.dart';
import 'shake_detector.dart';

/// Wires [AppLog] to the device. Only called in debug builds (see `main.dart`):
/// in release nothing is recorded and the accelerometer is never read.
abstract final class DebugLogging {
  static Future<AppLog> install() async {
    final log = await _open();

    final presentError = FlutterError.onError;
    FlutterError.onError = (details) {
      log.recordError(details.exception, details.stack, origin: details.library);
      presentError?.call(details);
    };
    final handleError = PlatformDispatcher.instance.onError;
    PlatformDispatcher.instance.onError = (error, stack) {
      log.recordError(error, stack);
      return handleError?.call(error, stack) ?? false;
    };
    Bloc.observer = _LogBlocObserver(log);
    return log;
  }

  static Stream<void> shakes() {
    final detector = ShakeDetector();
    return accelerometerEventStream(samplingPeriod: SensorInterval.gameInterval)
        .where((event) => detector.sample(event.x, event.y, event.z, DateTime.now()));
  }

  static Future<AppLog> _open() async {
    try {
      final cache = await getApplicationCacheDirectory();
      return await AppLog.open(File('${cache.path}/debug_logs.jsonl'));
    } catch (e) {
      debugPrint('Debug log kept in memory only: $e');
      return AppLog();
    }
  }
}

class _LogBlocObserver extends BlocObserver {
  const _LogBlocObserver(this._log);

  final AppLog _log;

  @override
  void onError(BlocBase<dynamic> bloc, Object error, StackTrace stackTrace) {
    _log.recordError(error, stackTrace, origin: '${bloc.runtimeType}');
    super.onError(bloc, error, stackTrace);
  }
}
