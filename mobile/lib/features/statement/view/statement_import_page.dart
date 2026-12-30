import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:intl/intl.dart';

import '../../../core/contract/contract.dart';
import '../../../core/contract/money.dart';
import '../../../core/ui/error_messages.dart';
import '../../../core/ui/status_views.dart';
import '../../category/data/dto/category_dto.dart';
import '../bloc/statement_import_bloc.dart';
import '../data/dto/statement_dto.dart';

/// Confirmation shown after an import, e.g. "Importado: 7 gastos e 2 receitas".
String importSummary(ImportStatementResponse result) {
  String count(int n, String singular, String plural) => '$n ${n == 1 ? singular : plural}';
  final parts = [
    if (result.expensesCreated > 0) count(result.expensesCreated, 'gasto', 'gastos'),
    if (result.incomesCreated > 0) count(result.incomesCreated, 'receita', 'receitas'),
  ];
  return 'Importado: ${parts.join(' e ')}';
}

/// Review of a bank statement or card bill PDF: the user confirms which lines become
/// expenses/incomes. Pops with the [ImportStatementResponse] once imported.
class StatementImportPage extends StatelessWidget {
  const StatementImportPage({super.key});

  static Route<ImportStatementResponse> route(UploadFile pdf) => MaterialPageRoute(
        builder: (context) => BlocProvider(
          create: (context) => StatementImportBloc(statements: context.read(), categories: context.read(), pdf: pdf)
            ..add(const StatementImportStarted()),
          child: const StatementImportPage(),
        ),
      );

  @override
  Widget build(BuildContext context) {
    return BlocConsumer<StatementImportBloc, StatementImportState>(
      listenWhen: (previous, current) =>
          (current.status == StatementImportStatus.done && previous.status != StatementImportStatus.done) ||
          (current.actionError != null && current.actionError != previous.actionError),
      listener: (context, state) {
        if (state.status == StatementImportStatus.done) {
          Navigator.pop(context, state.result);
        } else {
          ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(describeError(state.actionError!))));
        }
      },
      builder: (context, state) => Scaffold(
        appBar: AppBar(title: const Text('Revisar importação')),
        body: switch (state.status) {
          StatementImportStatus.initial || StatementImportStatus.loading => const _Reading(),
          StatementImportStatus.needsPassword => _PasswordForm(wrongPassword: state.wrongPassword),
          StatementImportStatus.failure => EmptyView(
              icon: Icons.description_outlined,
              title: 'Não foi possível ler o arquivo',
              body: state.error == null ? 'Algo deu errado.' : describeError(state.error!),
              action: FilledButton.tonal(
                onPressed: () => Navigator.pop(context),
                child: const Text('Escolher outro arquivo'),
              ),
            ),
          _ => _Review(state: state),
        },
        bottomNavigationBar: switch (state.status) {
          StatementImportStatus.ready || StatementImportStatus.importing || StatementImportStatus.done =>
            _ImportBar(state: state),
          _ => null,
        },
      ),
    );
  }
}

class _Reading extends StatelessWidget {
  const _Reading();

  @override
  Widget build(BuildContext context) => const Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [CircularProgressIndicator(), SizedBox(height: 16), Text('Lendo o PDF…')],
        ),
      );
}

class _PasswordForm extends StatefulWidget {
  const _PasswordForm({required this.wrongPassword});

  final bool wrongPassword;

  @override
  State<_PasswordForm> createState() => _PasswordFormState();
}

class _PasswordFormState extends State<_PasswordForm> {
  final _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _submit() {
    if (_controller.text.isEmpty) return;
    context.read<StatementImportBloc>().add(StatementPasswordSubmitted(_controller.text));
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return ListView(
      padding: const EdgeInsets.all(24),
      children: [
        Icon(Icons.lock_outline, size: 56, color: theme.colorScheme.outline),
        const SizedBox(height: 16),
        Text('Este PDF é protegido por senha', style: theme.textTheme.titleMedium, textAlign: TextAlign.center),
        const SizedBox(height: 8),
        Text(
          'Bancos costumam usar parte do CPF do titular. A senha só é usada para abrir o arquivo e não é guardada.',
          style: theme.textTheme.bodyMedium?.copyWith(color: theme.colorScheme.onSurfaceVariant),
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 24),
        TextField(
          controller: _controller,
          obscureText: true,
          autofocus: true,
          onSubmitted: (_) => _submit(),
          decoration: InputDecoration(
            labelText: 'Senha do PDF',
            errorText: widget.wrongPassword ? 'Senha incorreta' : null,
          ),
        ),
        const SizedBox(height: 16),
        FilledButton(onPressed: _submit, child: const Text('Abrir')),
      ],
    );
  }
}

class _Review extends StatelessWidget {
  const _Review({required this.state});

  final StatementImportState state;

  /// Statement order is posting order; the user thinks in purchase dates.
  List<(DateTime, List<ReviewLine>)> get _days {
    final indexed = state.lines.indexed.toList()
      ..sort((a, b) {
        final byDate = a.$2.line.date.compareTo(b.$2.line.date);
        return byDate != 0 ? byDate : a.$1.compareTo(b.$1);
      });
    final days = <(DateTime, List<ReviewLine>)>[];
    for (final (_, line) in indexed) {
      if (days.isEmpty || days.last.$1 != line.line.date) days.add((line.line.date, []));
      days.last.$2.add(line);
    }
    return days;
  }

  @override
  Widget build(BuildContext context) {
    final preview = state.preview!;
    return CustomScrollView(
      slivers: [
        SliverToBoxAdapter(child: _Header(preview: preview, state: state)),
        if (state.lines.isEmpty)
          const SliverFillRemaining(
            hasScrollBody: false,
            child: EmptyView(
              icon: Icons.inbox_outlined,
              title: 'Nenhuma movimentação',
              body: 'Este PDF não tem lançamentos no período.',
            ),
          )
        else
          for (final (day, lines) in _days) ...[
            SliverToBoxAdapter(child: _DayHeader(day: day)),
            SliverList.list(children: [
              for (final line in lines) _LineTile(line: line, categories: state.categories),
            ]),
          ],
        const SliverToBoxAdapter(child: SizedBox(height: 24)),
      ],
    );
  }
}

class _Header extends StatelessWidget {
  const _Header({required this.preview, required this.state});

  final StatementPreviewResponse preview;
  final StatementImportState state;

  String? get _period {
    final start = preview.periodStart;
    final end = preview.periodEnd;
    if (start == null || end == null) return null;
    final full = DateFormat("d 'de' MMMM 'de' y", 'pt_BR');
    return '${DateFormat("d 'de' MMMM", 'pt_BR').format(start)} a ${full.format(end)}';
  }

  Future<void> _categorizeSelected(BuildContext context) async {
    final bloc = context.read<StatementImportBloc>();
    final choice = await showModalBottomSheet<_CategoryChoice>(
      context: context,
      showDragHandle: true,
      builder: (context) => _CategoryList(categories: state.categories, title: 'Categoria dos selecionados'),
    );
    if (choice != null) bloc.add(StatementSelectedCategorized(choice.id));
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.textTheme.bodyMedium?.copyWith(color: theme.colorScheme.onSurfaceVariant);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(preview.bank.label, style: theme.textTheme.titleLarge),
          if (_period != null) Text(_period!, style: muted),
          const SizedBox(height: 4),
          Text('Marque o que deve virar gasto ou receita. Transferências entre suas contas, investimentos e '
              'pagamentos de fatura vêm desmarcados para não contar o mesmo dinheiro duas vezes.', style: muted),
          if (state.suggestedCount > 0) ...[
            const SizedBox(height: 8),
            Text(
              '${state.suggestedCount == 1 ? '1 categoria sugerida' : '${state.suggestedCount} categorias sugeridas'} '
              'pelo seu histórico. Confira antes de importar.',
              style: muted,
            ),
          ],
          if (!preview.reconciled) ...[
            const SizedBox(height: 12),
            _ReconciliationWarning(preview: preview),
          ],
          const SizedBox(height: 4),
          Align(
            alignment: Alignment.centerLeft,
            child: TextButton.icon(
              onPressed: state.selectedCount == 0 || state.categories.isEmpty
                  ? null
                  : () => _categorizeSelected(context),
              icon: const Icon(Icons.sell_outlined),
              label: const Text('Categoria dos selecionados'),
            ),
          ),
        ],
      ),
    );
  }
}

class _ReconciliationWarning extends StatelessWidget {
  const _ReconciliationWarning({required this.preview});

  final StatementPreviewResponse preview;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    String pair(Money parsed, Money? printed) =>
        printed == null ? parsed.format() : '${parsed.format()} de ${printed.format()}';
    return Card(
      color: scheme.errorContainer,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(Icons.warning_amber_rounded, color: scheme.onErrorContainer),
            const SizedBox(width: 12),
            Expanded(
              child: Text(
                'Os valores lidos não batem com os totais do banco '
                '(saídas ${pair(preview.parsedOut, preview.statementOut)}, '
                'entradas ${pair(preview.parsedIn, preview.statementIn)}). '
                'Alguma linha pode ter ficado de fora: confira antes de importar.',
                style: TextStyle(color: scheme.onErrorContainer),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _DayHeader extends StatelessWidget {
  const _DayHeader({required this.day});

  final DateTime day;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
      child: Text(
        toBeginningOfSentenceCase(DateFormat("EEEE, d 'de' MMMM", 'pt_BR').format(day)),
        style: theme.textTheme.labelLarge?.copyWith(color: theme.colorScheme.onSurfaceVariant),
      ),
    );
  }
}

class _LineTile extends StatelessWidget {
  const _LineTile({required this.line, required this.categories});

  final ReviewLine line;
  final List<CategoryResponse> categories;

  Future<void> _adjust(BuildContext context) async {
    final bloc = context.read<StatementImportBloc>();
    final fingerprint = line.line.fingerprint;
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (_) => BlocProvider.value(
        value: bloc,
        child: _AdjustSheet(fingerprint: fingerprint, categories: categories),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final bloc = context.read<StatementImportBloc>();
    final statement = line.line;
    final income = statement.type == StatementLineType.income;
    final category = categories.where((c) => c.id == line.categoryId).firstOrNull;
    final title = line.description.trim().isEmpty ? 'Sem descrição' : line.description;

    return Opacity(
      opacity: line.selected ? 1 : 0.6,
      child: ListTile(
        onTap: () => bloc.add(StatementLineToggled(statement.fingerprint)),
        leading: Checkbox(
          value: line.selected,
          onChanged: (_) => bloc.add(StatementLineToggled(statement.fingerprint)),
        ),
        title: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis),
        subtitle: Padding(
          padding: const EdgeInsets.only(top: 4),
          child: Wrap(
            spacing: 6,
            runSpacing: 4,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              _Pill(
                icon: line.isSuggestion && category != null ? Icons.auto_awesome_outlined : Icons.edit_outlined,
                label: category?.name ?? (income ? 'Receita' : statement.paymentType?.label ?? 'Gasto'),
                onTap: () => _adjust(context),
              ),
              if (statement.kind.label != null) _Badge(statement.kind.label!),
              if (statement.duplicate) const _Badge('Já importado'),
              if (statement.possibleDuplicate) const _Badge('Parece já lançado'),
            ],
          ),
        ),
        trailing: Text(
          '${income ? '+' : '−'} ${statement.amount.format()}',
          style: theme.textTheme.titleSmall?.copyWith(
            fontWeight: FontWeight.w600,
            color: income ? theme.colorScheme.primary : theme.colorScheme.onSurface,
          ),
        ),
      ),
    );
  }
}

class _Pill extends StatelessWidget {
  const _Pill({required this.icon, required this.label, required this.onTap});

  final IconData icon;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(12),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
        decoration: BoxDecoration(
          border: Border.all(color: theme.colorScheme.outlineVariant),
          borderRadius: BorderRadius.circular(12),
        ),
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          Icon(icon, size: 14, color: theme.colorScheme.onSurfaceVariant),
          const SizedBox(width: 4),
          Flexible(
            child: Text(label, overflow: TextOverflow.ellipsis, style: theme.textTheme.labelMedium),
          ),
        ]),
      ),
    );
  }
}

class _Badge extends StatelessWidget {
  const _Badge(this.label);

  final String label;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: theme.colorScheme.secondaryContainer,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Text(label,
          style: theme.textTheme.labelMedium?.copyWith(color: theme.colorScheme.onSecondaryContainer)),
    );
  }
}

/// Edits one line's description and category; changes apply as they are made.
class _AdjustSheet extends StatefulWidget {
  const _AdjustSheet({required this.fingerprint, required this.categories});

  final String fingerprint;
  final List<CategoryResponse> categories;

  @override
  State<_AdjustSheet> createState() => _AdjustSheetState();
}

class _AdjustSheetState extends State<_AdjustSheet> {
  late final TextEditingController _description;

  ReviewLine _line(StatementImportState state) =>
      state.lines.firstWhere((l) => l.line.fingerprint == widget.fingerprint);

  @override
  void initState() {
    super.initState();
    _description = TextEditingController(text: _line(context.read<StatementImportBloc>().state).description);
  }

  @override
  void dispose() {
    _description.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final bloc = context.read<StatementImportBloc>();
    final line = _line(context.watch<StatementImportBloc>().state);
    final statement = line.line;
    return Padding(
      padding: EdgeInsets.fromLTRB(16, 0, 16, 16 + MediaQuery.viewInsetsOf(context).bottom),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('Ajustar lançamento', style: Theme.of(context).textTheme.titleMedium),
          if (statement.counterparty != null || statement.description != null)
            Text('No PDF: ${statement.description ?? statement.counterparty}',
                style: Theme.of(context).textTheme.bodySmall),
          const SizedBox(height: 16),
          TextField(
            controller: _description,
            decoration: const InputDecoration(labelText: 'Descrição'),
            textCapitalization: TextCapitalization.sentences,
            onChanged: (text) => bloc.add(StatementLineDescriptionChanged(widget.fingerprint, text)),
          ),
          const SizedBox(height: 16),
          Text('Categoria', style: Theme.of(context).textTheme.labelLarge),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              ChoiceChip(
                label: const Text('Sem categoria'),
                selected: line.categoryId == null,
                onSelected: (_) => bloc.add(StatementLineCategoryChanged(widget.fingerprint, null)),
              ),
              for (final category in widget.categories)
                ChoiceChip(
                  label: Text(category.name),
                  selected: line.categoryId == category.id,
                  onSelected: (_) => bloc.add(StatementLineCategoryChanged(widget.fingerprint, category.id)),
                ),
            ],
          ),
          const SizedBox(height: 16),
          FilledButton(onPressed: () => Navigator.pop(context), child: const Text('Pronto')),
        ],
      ),
    );
  }
}

/// The picked category; [id] null means "no category".
class _CategoryChoice {
  const _CategoryChoice(this.id);

  final int? id;
}

class _CategoryList extends StatelessWidget {
  const _CategoryList({required this.categories, required this.title});

  final List<CategoryResponse> categories;
  final String title;

  @override
  Widget build(BuildContext context) => SafeArea(
        child: ListView(
          shrinkWrap: true,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
              child: Text(title, style: Theme.of(context).textTheme.titleMedium),
            ),
            ListTile(
              leading: const Icon(Icons.block),
              title: const Text('Sem categoria'),
              onTap: () => Navigator.pop(context, const _CategoryChoice(null)),
            ),
            for (final category in categories)
              ListTile(
                leading: const Icon(Icons.sell_outlined),
                title: Text(category.name),
                onTap: () => Navigator.pop(context, _CategoryChoice(category.id)),
              ),
          ],
        ),
      );
}

class _ImportBar extends StatelessWidget {
  const _ImportBar({required this.state});

  final StatementImportState state;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final importing = state.status != StatementImportStatus.ready;
    final count = state.selectedCount;
    return Material(
      elevation: 3,
      color: theme.colorScheme.surfaceContainer,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Saídas ${state.selectedExpenses.format()}', style: theme.textTheme.bodyMedium),
                    Text('Entradas ${state.selectedIncomes.format()}',
                        style: theme.textTheme.bodyMedium?.copyWith(color: theme.colorScheme.primary)),
                  ],
                ),
              ),
              FilledButton.icon(
                onPressed: count == 0 || importing
                    ? null
                    : () => context.read<StatementImportBloc>().add(const StatementImportSubmitted()),
                icon: importing
                    ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                    : const Icon(Icons.download_done),
                label: Text('Importar $count'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
