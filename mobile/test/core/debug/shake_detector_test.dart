import 'package:bookkeeper/core/debug/shake_detector.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  final start = DateTime(2026);
  DateTime ms(int value) => start.add(Duration(milliseconds: value));
  const g = 9.81;

  test('three strong jolts within a second are a shake', () {
    final detector = ShakeDetector();
    expect(detector.sample(3 * g, 0, 0, ms(0)), isFalse);
    expect(detector.sample(-3 * g, 0, 0, ms(200)), isFalse);
    expect(detector.sample(3 * g, 0, 0, ms(400)), isTrue);
  });

  test('resting, a single bump and slow jolts are not', () {
    final detector = ShakeDetector();
    for (var i = 0; i < 20; i++) {
      expect(detector.sample(0, 0, g, ms(i * 100)), isFalse);
    }
    // One bump spans several consecutive samples.
    expect([for (final t in [3000, 3020, 3040, 3060]) detector.sample(3 * g, 0, 0, ms(t))], everyElement(isFalse));
    expect([for (final t in [6000, 7000, 8000]) detector.sample(3 * g, 0, 0, ms(t))], everyElement(isFalse));
  });

  test('one long shake fires once', () {
    final detector = ShakeDetector();
    final fired = [for (var t = 0; t <= 1400; t += 200) detector.sample(3 * g, 0, 0, ms(t))];
    expect(fired.where((f) => f), hasLength(1));
  });
}
