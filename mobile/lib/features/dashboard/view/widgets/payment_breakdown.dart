import 'package:flutter/material.dart';

import '../../../../core/ui/chart_palette.dart';
import '../../../expense/view/expense_tile.dart';
import '../../domain/dashboard_summary.dart';

/// Share of spending per payment type: one measure, so one hue; the label and
/// icon carry identity.
class PaymentBreakdown extends StatelessWidget {
  const PaymentBreakdown({super.key, required this.slices});

  final List<PaymentSlice> slices;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = ChartPalette.primary(context);
    return Column(
      children: [
        for (final slice in slices)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Row(
              children: [
                Icon(paymentIcon(slice.type), size: 20, color: theme.colorScheme.onSurfaceVariant),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(child: Text(slice.label, style: theme.textTheme.bodyMedium)),
                          Text(slice.total.format(), style: theme.textTheme.bodyMedium),
                          SizedBox(
                            width: 48,
                            child: Text(
                              '${(slice.share * 100).toStringAsFixed(0)}%',
                              textAlign: TextAlign.end,
                              style: theme.textTheme.bodySmall?.copyWith(color: theme.colorScheme.onSurfaceVariant),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 6),
                      ClipRRect(
                        borderRadius: BorderRadius.circular(4),
                        child: LinearProgressIndicator(
                          value: slice.share,
                          minHeight: 8,
                          color: color,
                          backgroundColor: theme.colorScheme.surfaceContainerHighest,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
      ],
    );
  }
}
