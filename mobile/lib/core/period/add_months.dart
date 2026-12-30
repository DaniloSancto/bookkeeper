/// [date] plus [months], on the same day or on the last one of a shorter month
/// (Jan 31 → Feb 28), like the backend's `LocalDate.plusMonths`.
DateTime addMonths(DateTime date, int months) {
  final lastDay = DateTime(date.year, date.month + months + 1, 0).day;
  return DateTime(date.year, date.month + months, date.day < lastDay ? date.day : lastDay);
}
