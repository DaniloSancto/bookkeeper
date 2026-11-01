import 'package:bookkeeper/core/contract/json.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/contract/patch.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Money', () {
    test('reads BigDecimal JSON numbers into exact cents', () {
      expect(Money.fromJson(813.73).cents, 81373);
      expect(Money.fromJson(0.1).cents, 10);
      expect(Money.fromJson(5400).cents, 540000);
    });

    test('writes back as a decimal number with two places of precision', () {
      expect(const Money(81373).toJson(), 813.73);
      expect(const Money(540000).toJson(), 5400);
    });

    test('adds and compares', () {
      expect(const Money(150) + const Money(250), const Money(400));
      expect(const Money(-1).isNegative, isTrue);
    });

    test('formats as Brazilian real', () {
      expect(const Money(123456).format(), 'R\$ 1.234,56');
    });
  });

  group('Local date/time (no time zone, as on the receipt)', () {
    test('reads LocalDateTime as wall-clock time', () {
      final value = readLocalDateTime('2026-10-31T23:30:15')!;
      expect([value.year, value.month, value.day, value.hour, value.minute, value.second], [2026, 10, 31, 23, 30, 15]);
      expect(value.isUtc, isFalse);
    });

    test('writes LocalDateTime without millis or offset', () {
      expect(writeLocalDateTime(DateTime(2026, 10, 1, 9, 5, 7, 123)), '2026-10-01T09:05:07');
    });

    test('reads and writes LocalDate', () {
      expect(readLocalDate('2026-02-03'), DateTime(2026, 2, 3));
      expect(writeLocalDate(DateTime(2026, 2, 3, 22)), '2026-02-03');
    });

    test('null stays null', () {
      expect(readLocalDateTime(null), isNull);
      expect(readLocalDate(null), isNull);
      expect(readMoney(null), isNull);
    });
  });

  group('Patch', () {
    test('only set fields are written, explicit null included', () {
      final json = <String, Object?>{};
      const Patch<String?>.keep().writeTo(json, 'location');
      const Patch<String?>.set(null).writeTo(json, 'description');
      const Patch<int>.set(3).writeTo(json, 'categoryId', (v) => v * 10);

      expect(json, {'description': null, 'categoryId': 30});
    });
  });
}
