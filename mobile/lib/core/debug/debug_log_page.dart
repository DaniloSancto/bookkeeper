import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';

import '../ui/status_views.dart';
import 'app_log.dart';

enum _Filter {
  all('Todos'),
  errors('Erros'),
  api('API'),
  app('App');

  const _Filter(this.label);

  final String label;

  bool matches(LogEntry entry) => switch (this) {
        all => true,
        errors => entry.level == LogLevel.error,
        api => entry.source == LogSource.api,
        app => entry.source == LogSource.app,
      };
}

/// Debug-only panel over [AppLog]: newest first, grouped by day.
class DebugLogPage extends StatefulWidget {
  const DebugLogPage({super.key, required this.log});

  final AppLog log;

  @override
  State<DebugLogPage> createState() => _DebugLogPageState();
}

class _DebugLogPageState extends State<DebugLogPage> {
  var _filter = _Filter.all;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
        listenable: widget.log,
        builder: (context, _) {
          final entries = widget.log.entries.where(_filter.matches).toList();
          return Scaffold(
            appBar: AppBar(
              title: const Text('Logs de debug'),
              actions: [
                IconButton(
                  tooltip: 'Copiar logs',
                  icon: const Icon(Icons.copy_all_outlined),
                  onPressed: entries.isEmpty ? null : () => _copy(context, entries.join('\n\n')),
                ),
                IconButton(
                  tooltip: 'Limpar logs',
                  icon: const Icon(Icons.delete_outline),
                  onPressed: widget.log.entries.isEmpty ? null : () => _confirmClear(context),
                ),
              ],
            ),
            body: Column(
              children: [
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                  child: Wrap(
                    spacing: 8,
                    children: [
                      for (final filter in _Filter.values)
                        ChoiceChip(
                          label: Text(filter.label),
                          selected: filter == _filter,
                          onSelected: (_) => setState(() => _filter = filter),
                        ),
                    ],
                  ),
                ),
                Expanded(
                  child: entries.isEmpty
                      ? const EmptyView(
                          icon: Icons.receipt_long_outlined,
                          title: 'Nenhum log',
                          body: 'Erros e chamadas importantes aparecem aqui.')
                      : ListView.builder(
                          itemCount: entries.length,
                          itemBuilder: (context, index) {
                            final entry = entries[index];
                            final startsDay =
                                index == 0 || !DateUtils.isSameDay(entries[index - 1].at, entry.at);
                            return Column(
                              key: ObjectKey(entry),
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                if (startsDay) _DayHeader(entry.at),
                                _EntryTile(entry: entry, onCopy: () => _copy(context, '$entry')),
                              ],
                            );
                          },
                        ),
                ),
              ],
            ),
          );
        },
      );

  Future<void> _copy(BuildContext context, String text) async {
    final messenger = ScaffoldMessenger.of(context);
    await Clipboard.setData(ClipboardData(text: text));
    messenger.showSnackBar(const SnackBar(content: Text('Copiado')));
  }

  Future<void> _confirmClear(BuildContext context) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Limpar logs?'),
        content: const Text('Todos os logs salvos neste aparelho serão apagados.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Limpar')),
        ],
      ),
    );
    if (confirmed ?? false) await widget.log.clear();
  }
}

class _DayHeader extends StatelessWidget {
  const _DayHeader(this.day);

  final DateTime day;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
        child: Text(
          DateUtils.isSameDay(day, DateTime.now()) ? 'Hoje' : DateFormat("d 'de' MMMM", 'pt_BR').format(day),
          style: Theme.of(context).textTheme.titleSmall,
        ),
      );
}

class _EntryTile extends StatelessWidget {
  const _EntryTile({required this.entry, required this.onCopy});

  final LogEntry entry;
  final VoidCallback onCopy;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final (icon, color) = switch (entry.level) {
      LogLevel.info => (Icons.check_circle_outline, theme.colorScheme.outline),
      LogLevel.warning => (Icons.warning_amber_outlined, theme.colorScheme.tertiary),
      LogLevel.error => (Icons.error_outline, theme.colorScheme.error),
    };
    final source = entry.source == LogSource.api ? 'API' : 'App';
    return ExpansionTile(
      leading: Icon(icon, color: color),
      title: Text(entry.message, maxLines: 3, overflow: TextOverflow.ellipsis, style: theme.textTheme.bodyMedium),
      subtitle: Text('${DateFormat('HH:mm:ss').format(entry.at)} · $source'),
      childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
      expandedCrossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SelectableText(entry.details ?? 'Sem detalhes.',
            style: theme.textTheme.bodySmall?.copyWith(fontFamily: 'monospace')),
        TextButton.icon(onPressed: onCopy, icon: const Icon(Icons.copy, size: 18), label: const Text('Copiar')),
      ],
    );
  }
}
