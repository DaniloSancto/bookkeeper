import 'package:flutter/material.dart';

import '../contract/money.dart';
import 'cents_input_formatter.dart';

class MoneyField extends StatefulWidget {
  const MoneyField({
    super.key,
    required this.initial,
    required this.label,
    required this.onChanged,
    this.autofocus = false,
    this.large = false,
    this.enabled = true,
  });

  final Money? initial;
  final String label;
  final ValueChanged<Money?> onChanged;
  final bool autofocus;
  final bool large;
  final bool enabled;

  @override
  State<MoneyField> createState() => _MoneyFieldState();
}

class _MoneyFieldState extends State<MoneyField> {
  late final _controller =
      TextEditingController(text: widget.initial == null ? '' : CentsInputFormatter.format(widget.initial!));

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final style = widget.large
        ? theme.textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.w700)
        : theme.textTheme.bodyLarge;
    return TextField(
      controller: _controller,
      enabled: widget.enabled,
      autofocus: widget.autofocus,
      keyboardType: TextInputType.number,
      inputFormatters: [CentsInputFormatter()],
      style: style,
      onChanged: (text) => widget.onChanged(CentsInputFormatter.parse(text)),
      decoration: InputDecoration(
        labelText: widget.label,
        hintText: '0,00',
        prefixText: r'R$ ',
        prefixStyle: style,
      ),
    );
  }
}
