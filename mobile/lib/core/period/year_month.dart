import 'package:equatable/equatable.dart';
import 'package:intl/intl.dart';

import '../contract/json.dart';

/// A calendar month, the unit the app browses data by. Maps onto the backend's
/// `?from=&to=` period filter (both days inclusive).
class YearMonth extends Equatable implements Comparable<YearMonth> {
  const YearMonth(this.year, this.month);

  factory YearMonth.of(DateTime date) => YearMonth(date.year, date.month);

  factory YearMonth.now() => YearMonth.of(DateTime.now());

  final int year;
  final int month;

  DateTime get firstDay => DateTime(year, month);

  DateTime get lastDay => DateTime(year, month + 1, 0);

  int get dayCount => lastDay.day;

  YearMonth get previous => minus(1);

  YearMonth get next => minus(-1);

  YearMonth minus(int months) {
    final index = year * 12 + (month - 1) - months;
    return YearMonth(index ~/ 12, index % 12 + 1);
  }

  bool contains(DateTime date) => date.year == year && date.month == month;

  Map<String, String> toQuery() => periodQuery(this, this);

  /// From the first day of [start] through the last day of [end].
  static Map<String, String> periodQuery(YearMonth start, YearMonth end) =>
      {'from': writeLocalDate(start.firstDay), 'to': writeLocalDate(end.lastDay)};

  /// "outubro de 2026"
  String label() => DateFormat.yMMMM('pt_BR').format(firstDay);

  /// "out"
  String shortLabel() => DateFormat.MMM('pt_BR').format(firstDay).replaceAll('.', '');

  @override
  int compareTo(YearMonth other) => (year * 12 + month).compareTo(other.year * 12 + other.month);

  @override
  List<Object?> get props => [year, month];
}
