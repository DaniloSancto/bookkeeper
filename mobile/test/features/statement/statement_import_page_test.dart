import 'package:bookkeeper/app/theme.dart';
import 'package:bookkeeper/core/contract/contract.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/category/data/category_repository.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/statement/data/dto/statement_dto.dart';
import 'package:bookkeeper/features/statement/data/statement_repository.dart';
import 'package:bookkeeper/features/statement/view/statement_import_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const pdf = UploadFile(bytes: [1], filename: 'extrato.pdf');
  const categories = [CategoryResponse(id: 1, name: 'Mercado')];
  final groceries = StatementLineResponse(
    fingerprint: 'groceries',
    date: DateTime(2026, 9, 6),
    type: StatementLineType.expense,
    amount: const Money(3000),
    description: 'MERCADO EXEMPLO',
    paymentType: PaymentType.debit,
    kind: StatementLineKind.regular,
    duplicate: false,
  );
  final ownTransfer = StatementLineResponse(
    fingerprint: 'own',
    date: DateTime(2026, 9, 6),
    type: StatementLineType.income,
    amount: const Money(50000),
    description: 'PIX RECEBIDO - Maria',
    kind: StatementLineKind.ownTransfer,
    duplicate: false,
  );
  final imported = StatementLineResponse(
    fingerprint: 'dup',
    date: DateTime(2026, 9, 7),
    type: StatementLineType.expense,
    amount: const Money(990),
    description: 'PADARIA',
    kind: StatementLineKind.regular,
    duplicate: true,
  );
  final typedIn = StatementLineResponse(
    fingerprint: 'typed',
    date: DateTime(2026, 9, 8),
    type: StatementLineType.income,
    amount: const Money(250000),
    description: 'SALARIO',
    kind: StatementLineKind.regular,
    duplicate: false,
    possibleDuplicate: true,
  );
  StatementPreviewResponse preview({bool reconciled = true}) => StatementPreviewResponse(
        bank: Bank.nubank,
        periodStart: DateTime(2026, 9, 1),
        periodEnd: DateTime(2026, 9, 30),
        reconciled: reconciled,
        statementIn: const Money(50000),
        statementOut: const Money(5000),
        parsedIn: const Money(50000),
        parsedOut: const Money(3990),
        lines: [groceries, ownTransfer, imported, typedIn],
      );

  late MockStatementRepository statements;
  late MockCategoryRepository categoryRepository;

  setUpAll(() async {
    registerFallbacks();
    await initializeDateFormatting('pt_BR');
  });

  setUp(() {
    statements = MockStatementRepository();
    categoryRepository = MockCategoryRepository();
    when(() => categoryRepository.findAll()).thenAnswer((_) async => categories);
    when(() => statements.preview(pdf)).thenAnswer((_) async => preview());
  });

  /// Opens the page from a button, so popping it hands the result back here.
  Future<ValueNotifier<ImportStatementResponse?>> open(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1080, 4000);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final popped = ValueNotifier<ImportStatementResponse?>(null);
    await tester.pumpWidget(MultiRepositoryProvider(
      providers: [
        RepositoryProvider<StatementRepository>.value(value: statements),
        RepositoryProvider<CategoryRepository>.value(value: categoryRepository),
      ],
      child: MaterialApp(
        theme: AppTheme.light,
        locale: const Locale('pt', 'BR'),
        supportedLocales: const [Locale('pt', 'BR')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        home: Builder(
          builder: (context) => TextButton(
            onPressed: () async => popped.value = await Navigator.push(context, StatementImportPage.route(pdf)),
            child: const Text('abrir'),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();
    return popped;
  }

  bool checked(WidgetTester tester, String description) => tester
      .widget<Checkbox>(find.descendant(
          of: find.ancestor(of: find.text(description), matching: find.byType(ListTile)),
          matching: find.byType(Checkbox)))
      .value!;

  testWidgets('shows the lines pre-selected and imports the selection', (tester) async {
    when(() => statements.importLines(any()))
        .thenAnswer((_) async => const ImportStatementResponse(expensesCreated: 1, incomesCreated: 0));
    final popped = await open(tester);

    expect(find.text('Nubank'), findsOneWidget);
    expect(checked(tester, 'MERCADO EXEMPLO'), isTrue);
    expect(checked(tester, 'PIX RECEBIDO - Maria'), isFalse);
    expect(find.text('Entre suas contas'), findsOneWidget);
    expect(checked(tester, 'PADARIA'), isFalse);
    expect(find.text('Já importado'), findsOneWidget);
    expect(checked(tester, 'SALARIO'), isFalse);
    expect(find.text('Parece já lançado'), findsOneWidget);
    expect(find.text('Importar 1'), findsOneWidget);

    await tester.tap(find.text('Importar 1'));
    await tester.pumpAndSettle();

    final sent = verify(() => statements.importLines(captureAny())).captured.single as ImportStatementRequest;
    expect(sent.lines.map((l) => l.fingerprint), ['groceries']);
    expect(popped.value, const ImportStatementResponse(expensesCreated: 1, incomesCreated: 0));
  });

  testWidgets('a card bill leaves the payment of the previous bill unselected', (tester) async {
    StatementLineResponse line(String id, StatementLineType type, StatementLineKind kind, PaymentType? payment) =>
        StatementLineResponse(
          fingerprint: id,
          date: DateTime(2026, 11, 5),
          type: type,
          amount: const Money(10000),
          description: id,
          paymentType: payment,
          kind: kind,
          duplicate: false,
        );
    when(() => statements.preview(pdf)).thenAnswer((_) async => StatementPreviewResponse(
          bank: Bank.nubank,
          reconciled: true,
          parsedIn: const Money(10000),
          parsedOut: const Money(10000),
          lines: [
            line('Escola - Parcela 3/12', StatementLineType.expense, StatementLineKind.regular, PaymentType.credit),
            line('Pagamento em 05 NOV', StatementLineType.income, StatementLineKind.cardBill, null),
          ],
        ));
    await open(tester);

    expect(find.text('Revisar importação'), findsOneWidget);
    expect(checked(tester, 'Escola - Parcela 3/12'), isTrue);
    expect(checked(tester, 'Pagamento em 05 NOV'), isFalse);
    expect(find.text('Pagamento de fatura'), findsOneWidget);
  });

  testWidgets('shows categories suggested from the history', (tester) async {
    when(() => statements.preview(pdf)).thenAnswer((_) async => StatementPreviewResponse(
          bank: Bank.nubank,
          reconciled: true,
          parsedIn: Money.zero,
          parsedOut: const Money(3000),
          lines: [
            StatementLineResponse(
              fingerprint: 'f',
              date: DateTime(2026, 9, 6),
              type: StatementLineType.expense,
              amount: const Money(3000),
              description: 'MERCADO EXEMPLO',
              kind: StatementLineKind.regular,
              duplicate: false,
              suggestedCategoryId: 1,
            ),
          ],
        ));
    await open(tester);

    expect(find.text('Mercado'), findsOneWidget);
    expect(find.text('1 categoria sugerida pelo seu histórico. Confira antes de importar.'), findsOneWidget);
  });

  testWidgets('tapping a line toggles it and the button follows', (tester) async {
    await open(tester);

    await tester.tap(find.text('PIX RECEBIDO - Maria'));
    await tester.pumpAndSettle();

    expect(checked(tester, 'PIX RECEBIDO - Maria'), isTrue);
    expect(find.text('Importar 2'), findsOneWidget);
  });

  testWidgets('warns when the lines do not add up to the statement totals', (tester) async {
    when(() => statements.preview(pdf)).thenAnswer((_) async => preview(reconciled: false));
    await open(tester);

    expect(find.textContaining('não batem com os totais'), findsOneWidget);
  });

  testWidgets('asks for the password of a protected PDF and says when it is wrong', (tester) async {
    when(() => statements.preview(pdf))
        .thenThrow(const ApiException(status: 422, code: ApiErrorCode.statementPasswordRequired));
    when(() => statements.preview(pdf, password: '000'))
        .thenThrow(const ApiException(status: 422, code: ApiErrorCode.statementPasswordInvalid));
    when(() => statements.preview(pdf, password: '123')).thenAnswer((_) async => preview());
    await open(tester);

    await tester.enterText(find.byType(TextField), '000');
    await tester.tap(find.text('Abrir'));
    await tester.pumpAndSettle();
    expect(find.text('Senha incorreta'), findsOneWidget);

    await tester.enterText(find.byType(TextField), '123');
    await tester.tap(find.text('Abrir'));
    await tester.pumpAndSettle();
    expect(find.text('MERCADO EXEMPLO'), findsOneWidget);
  });

  test('summarizes what was imported', () {
    expect(importSummary(const ImportStatementResponse(expensesCreated: 7, incomesCreated: 2)),
        'Importado: 7 gastos e 2 receitas');
    expect(importSummary(const ImportStatementResponse(expensesCreated: 1, incomesCreated: 0)),
        'Importado: 1 gasto');
    expect(importSummary(const ImportStatementResponse(expensesCreated: 0, incomesCreated: 1)),
        'Importado: 1 receita');
  });

  testWidgets('explains an unrecognized statement', (tester) async {
    when(() => statements.preview(pdf))
        .thenThrow(const ApiException(status: 422, code: ApiErrorCode.statementUnrecognized));
    await open(tester);

    expect(find.textContaining('extratos de conta e faturas de cartão'), findsOneWidget);
    expect(find.text('Escolher outro arquivo'), findsOneWidget);
  });
}
