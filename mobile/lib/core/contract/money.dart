import 'package:equatable/equatable.dart';
import 'package:intl/intl.dart';

/// A BRL amount held as integer cents, so sums never drift the way doubles do.
/// On the wire it is the backend's `BigDecimal`: a plain JSON number.
class Money extends Equatable implements Comparable<Money> {
  const Money(this.cents);

  static const zero = Money(0);

  factory Money.fromJson(num value) => Money((value * 100).round());

  final int cents;

  num toJson() => cents % 100 == 0 ? cents ~/ 100 : cents / 100;

  double get asDouble => cents / 100;

  bool get isNegative => cents < 0;

  bool get isZero => cents == 0;

  Money operator +(Money other) => Money(cents + other.cents);

  Money operator -(Money other) => Money(cents - other.cents);

  static final _currency = NumberFormat.currency(locale: 'pt_BR', symbol: r'R$');
  static final _compact = NumberFormat.compactCurrency(locale: 'pt_BR', symbol: r'R$', decimalDigits: 0);

  String format() => _currency.format(asDouble);

  /// Short label for chart axes, e.g. "R$ 2 mil".
  String formatCompact() => _compact.format(asDouble);

  @override
  int compareTo(Money other) => cents.compareTo(other.cents);

  @override
  List<Object?> get props => [cents];

  @override
  String toString() => format();
}
