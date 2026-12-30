import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

final _format = DateFormat("d 'de' MMM 'de' y", 'pt_BR');

/// A date shown like a text field, picked from a calendar.
class DateField extends StatelessWidget {
  const DateField({super.key, required this.label, required this.date, required this.onChanged, this.lastDate});

  final String label;
  final DateTime date;
  final ValueChanged<DateTime> onChanged;

  /// A year from now unless given.
  final DateTime? lastDate;

  @override
  Widget build(BuildContext context) => InkWell(
        borderRadius: BorderRadius.circular(14),
        onTap: () async {
          final picked = await showDatePicker(
            context: context,
            initialDate: date,
            firstDate: DateTime(2000),
            lastDate: lastDate ?? DateTime.now().add(const Duration(days: 365)),
          );
          if (picked != null) onChanged(picked);
        },
        child: InputDecorator(
          decoration: InputDecoration(labelText: label, suffixIcon: const Icon(Icons.calendar_today_outlined, size: 18)),
          child: Text(_format.format(date), style: Theme.of(context).textTheme.bodyLarge),
        ),
      );
}

/// When something was paid: a date button and a time button.
class DateTimeRow extends StatelessWidget {
  const DateTimeRow({super.key, required this.value, required this.onChanged});

  final DateTime value;
  final ValueChanged<DateTime> onChanged;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: OutlinedButton.icon(
            icon: const Icon(Icons.calendar_today_outlined, size: 18),
            label: Text(_format.format(value)),
            onPressed: () async {
              final date = await showDatePicker(
                context: context,
                initialDate: value,
                firstDate: DateTime(2000),
                lastDate: DateTime.now().add(const Duration(days: 365)),
              );
              if (date != null) {
                onChanged(DateTime(date.year, date.month, date.day, value.hour, value.minute, value.second));
              }
            },
          ),
        ),
        const SizedBox(width: 12),
        OutlinedButton.icon(
          icon: const Icon(Icons.schedule, size: 18),
          label: Text(DateFormat.Hm('pt_BR').format(value)),
          onPressed: () async {
            final time = await showTimePicker(context: context, initialTime: TimeOfDay.fromDateTime(value));
            if (time != null) {
              onChanged(DateTime(value.year, value.month, value.day, time.hour, time.minute));
            }
          },
        ),
      ],
    );
  }
}
