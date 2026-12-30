import 'package:bookkeeper/core/period/add_months.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('keeps the day, or the last day of a shorter month', () {
    final start = DateTime(2026, 1, 31);

    expect(addMonths(start, 0), start);
    expect(addMonths(start, 1), DateTime(2026, 2, 28));
    expect(addMonths(start, 2), DateTime(2026, 3, 31));
    expect(addMonths(start, 12), DateTime(2027, 1, 31));
  });
}
