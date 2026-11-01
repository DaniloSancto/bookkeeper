import 'package:flutter/services.dart';
import 'package:intl/intl.dart';

import '../contract/money.dart';

/// Cash-register style money input: digits fill in from the cents, so typing
/// "1", "2", "5", "0" shows 0,01 → 0,12 → 1,25 → 12,50. No comma to hunt for.
class CentsInputFormatter extends TextInputFormatter {
  static const _maxDigits = 11;
  static final _format = NumberFormat('#,##0.00', 'pt_BR');

  static String format(Money money) => _format.format(money.asDouble);

  /// Null for an empty field.
  static Money? parse(String text) {
    final digits = text.replaceAll(RegExp(r'\D'), '');
    return digits.isEmpty ? null : Money(int.parse(digits));
  }

  @override
  TextEditingValue formatEditUpdate(TextEditingValue oldValue, TextEditingValue newValue) {
    var digits = newValue.text.replaceAll(RegExp(r'\D'), '').replaceFirst(RegExp(r'^0+'), '');
    if (digits.length > _maxDigits) digits = digits.substring(0, _maxDigits);
    if (digits.isEmpty) return const TextEditingValue();
    final text = format(Money(int.parse(digits)));
    return TextEditingValue(text: text, selection: TextSelection.collapsed(offset: text.length));
  }
}
