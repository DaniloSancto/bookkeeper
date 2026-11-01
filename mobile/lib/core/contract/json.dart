import 'money.dart';

/// Wire formats shared by every DTO, matching the backend conventions:
/// `LocalDateTime` is `yyyy-MM-ddTHH:mm:ss` with no offset (the wall-clock time
/// printed on the receipt), `LocalDate` is `yyyy-MM-dd`, money is a number.

Money? readMoney(Object? value) => value == null ? null : Money.fromJson(value as num);

DateTime? readLocalDateTime(Object? value) => value == null ? null : DateTime.parse(value as String);

DateTime? readLocalDate(Object? value) => value == null ? null : DateTime.parse(value as String);

String _two(int n) => n.toString().padLeft(2, '0');

String writeLocalDate(DateTime value) => '${value.year.toString().padLeft(4, '0')}-${_two(value.month)}-${_two(value.day)}';

String writeLocalDateTime(DateTime value) =>
    '${writeLocalDate(value)}T${_two(value.hour)}:${_two(value.minute)}:${_two(value.second)}';
