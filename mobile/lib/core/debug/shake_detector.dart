import 'dart:math';

/// Turns raw accelerometer samples (m/s², gravity included) into shakes: three
/// distinct jolts within a second.
class ShakeDetector {
  static const _threshold = 2.3 * 9.81;
  static const _jolts = 3;
  static const _window = Duration(seconds: 1);
  static const _betweenJolts = Duration(milliseconds: 100);
  static const _cooldown = Duration(milliseconds: 1500);

  final _recent = <DateTime>[];
  DateTime? _lastShake;

  /// Whether this sample completes a shake.
  bool sample(double x, double y, double z, DateTime at) {
    if (sqrt(x * x + y * y + z * z) < _threshold) return false;
    if (_lastShake != null && at.difference(_lastShake!) < _cooldown) return false;
    if (_recent.isNotEmpty && at.difference(_recent.last) < _betweenJolts) return false;

    _recent
      ..removeWhere((jolt) => at.difference(jolt) > _window)
      ..add(at);
    if (_recent.length < _jolts) return false;
    _recent.clear();
    _lastShake = at;
    return true;
  }
}
