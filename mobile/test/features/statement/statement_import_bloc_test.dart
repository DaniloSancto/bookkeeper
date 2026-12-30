import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/contract.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/statement/bloc/statement_import_bloc.dart';
import 'package:bookkeeper/features/statement/data/dto/statement_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const pdf = UploadFile(bytes: [1, 2, 3], filename: 'extrato.pdf');
  const categories = [CategoryResponse(id: 1, name: 'Mercado'), CategoryResponse(id: 2, name: 'Salário')];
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
  final salary = StatementLineResponse(
    fingerprint: 'salary',
    date: DateTime(2026, 9, 1),
    type: StatementLineType.income,
    amount: const Money(250000),
    description: 'LIQUIDO DE VENCIMENTO',
    kind: StatementLineKind.regular,
    duplicate: false,
  );
  final ownTransfer = StatementLineResponse(
    fingerprint: 'own',
    date: DateTime(2026, 9, 1),
    type: StatementLineType.expense,
    amount: const Money(100000),
    description: 'PIX ENVIADO - Maria',
    paymentType: PaymentType.pix,
    kind: StatementLineKind.ownTransfer,
    duplicate: false,
  );
  final alreadyImported = StatementLineResponse(
    fingerprint: 'dup',
    date: DateTime(2026, 9, 2),
    type: StatementLineType.expense,
    amount: const Money(990),
    kind: StatementLineKind.regular,
    duplicate: true,
  );
  final preview = StatementPreviewResponse(
    bank: Bank.santander,
    periodStart: DateTime(2026, 9, 1),
    periodEnd: DateTime(2026, 9, 30),
    reconciled: true,
    parsedIn: const Money(250000),
    parsedOut: const Money(103990),
    lines: [groceries, salary, ownTransfer, alreadyImported],
  );
  const passwordRequired = ApiException(status: 422, code: ApiErrorCode.statementPasswordRequired);
  const passwordInvalid = ApiException(status: 422, code: ApiErrorCode.statementPasswordInvalid);
  const unrecognized = ApiException(status: 422, code: ApiErrorCode.statementUnrecognized);

  late MockStatementRepository statements;
  late MockCategoryRepository categoryRepository;

  setUpAll(registerFallbacks);

  setUp(() {
    statements = MockStatementRepository();
    categoryRepository = MockCategoryRepository();
    when(() => categoryRepository.findAll()).thenAnswer((_) async => categories);
    when(() => statements.preview(pdf)).thenAnswer((_) async => preview);
  });

  StatementImportBloc build() => StatementImportBloc(statements: statements, categories: categoryRepository, pdf: pdf);

  final ready = StatementImportState(
    status: StatementImportStatus.ready,
    preview: preview,
    categories: categories,
    lines: [
      ReviewLine(line: groceries, selected: true, description: 'MERCADO EXEMPLO'),
      ReviewLine(line: salary, selected: true, description: 'LIQUIDO DE VENCIMENTO'),
      ReviewLine(line: ownTransfer, selected: false, description: 'PIX ENVIADO - Maria'),
      ReviewLine(line: alreadyImported, selected: false, description: ''),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'reads the statement and pre-selects only regular lines not imported before',
    build: build,
    act: (bloc) => bloc.add(const StatementImportStarted()),
    expect: () => [
      const StatementImportState(status: StatementImportStatus.loading),
      ready,
    ],
  );

  test('a suggested category starts filled in, until the user changes it', () {
    final line = ReviewLine.from(StatementLineResponse(
      fingerprint: 'f',
      date: DateTime(2026, 9, 6),
      type: StatementLineType.expense,
      amount: const Money(3000),
      kind: StatementLineKind.regular,
      duplicate: false,
      merchantKey: 'MERCADO EXEMPLO',
      suggestedCategoryId: 1,
    ));

    expect(line.categoryId, 1);
    expect(line.isSuggestion, isTrue);
    expect(line.toRequest().categoryId, 1);
    expect(line.toRequest().merchantKey, 'MERCADO EXEMPLO');
    expect(line.copyWith(categoryId: () => 2).isSuggestion, isFalse);
    expect(line.copyWith(categoryId: () => null).isSuggestion, isFalse);
  });

  test('a line that seems typed in already starts unselected', () {
    final line = ReviewLine.from(StatementLineResponse(
      fingerprint: 'f',
      date: DateTime(2026, 9, 1),
      type: StatementLineType.income,
      amount: const Money(250000),
      kind: StatementLineKind.regular,
      duplicate: false,
      possibleDuplicate: true,
    ));

    expect(line.selected, isFalse);
  });

  test('totals only the selected lines, per direction', () {
    expect(ready.selectedCount, 2);
    expect(ready.selectedExpenses, const Money(3000));
    expect(ready.selectedIncomes, const Money(250000));
  });

  blocTest<StatementImportBloc, StatementImportState>(
    'asks for the password of a protected PDF',
    build: build,
    setUp: () => when(() => statements.preview(pdf)).thenThrow(passwordRequired),
    act: (bloc) => bloc.add(const StatementImportStarted()),
    expect: () => [
      const StatementImportState(status: StatementImportStatus.loading),
      const StatementImportState(status: StatementImportStatus.needsPassword, categories: categories),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'a wrong password asks again; the right one opens the statement',
    build: build,
    seed: () => const StatementImportState(status: StatementImportStatus.needsPassword, categories: categories),
    setUp: () {
      when(() => statements.preview(pdf, password: '000')).thenThrow(passwordInvalid);
      when(() => statements.preview(pdf, password: '123')).thenAnswer((_) async => preview);
    },
    act: (bloc) => bloc
      ..add(const StatementPasswordSubmitted('000'))
      ..add(const StatementPasswordSubmitted('123')),
    expect: () => [
      const StatementImportState(status: StatementImportStatus.loading, categories: categories),
      const StatementImportState(
          status: StatementImportStatus.needsPassword, categories: categories, wrongPassword: true),
      const StatementImportState(status: StatementImportStatus.loading, categories: categories),
      ready,
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'an unknown layout is a failure carrying the problem',
    build: build,
    setUp: () => when(() => statements.preview(pdf)).thenThrow(unrecognized),
    act: (bloc) => bloc.add(const StatementImportStarted()),
    expect: () => [
      const StatementImportState(status: StatementImportStatus.loading),
      const StatementImportState(status: StatementImportStatus.failure, categories: categories, error: unrecognized),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'lines can be toggled, categorized and renamed one by one',
    build: build,
    seed: () => ready,
    act: (bloc) => bloc
      ..add(const StatementLineToggled('own'))
      ..add(const StatementLineCategoryChanged('groceries', 1))
      ..add(const StatementLineDescriptionChanged('groceries', 'Mercado do bairro')),
    skip: 2,
    expect: () => [
      ready.copyWith(lines: [
        ReviewLine(line: groceries, selected: true, categoryId: 1, description: 'Mercado do bairro'),
        ready.lines[1],
        ReviewLine(line: ownTransfer, selected: true, description: 'PIX ENVIADO - Maria'),
        ready.lines[3],
      ]),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'a category can be applied to every selected line at once',
    build: build,
    seed: () => ready,
    act: (bloc) => bloc.add(const StatementSelectedCategorized(2)),
    expect: () => [
      ready.copyWith(lines: [
        ready.lines[0].copyWith(categoryId: () => 2),
        ready.lines[1].copyWith(categoryId: () => 2),
        ready.lines[2],
        ready.lines[3],
      ]),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'imports only the selected lines, with the user edits',
    build: build,
    seed: () => ready.copyWith(lines: [
      ready.lines[0].copyWith(categoryId: () => 1, description: 'Mercado do bairro'),
      ready.lines[1].copyWith(description: '  '),
      ready.lines[2],
      ready.lines[3],
    ]),
    setUp: () => when(() => statements.importLines(any()))
        .thenAnswer((_) async => const ImportStatementResponse(expensesCreated: 1, incomesCreated: 1)),
    act: (bloc) => bloc.add(const StatementImportSubmitted()),
    verify: (_) => verify(() => statements.importLines(ImportStatementRequest([
          ImportStatementLineRequest(
            fingerprint: 'groceries',
            type: StatementLineType.expense,
            date: DateTime(2026, 9, 6),
            amount: const Money(3000),
            description: 'Mercado do bairro',
            paymentType: PaymentType.debit,
            categoryId: 1,
          ),
          ImportStatementLineRequest(
            fingerprint: 'salary',
            type: StatementLineType.income,
            date: DateTime(2026, 9, 1),
            amount: const Money(250000),
          ),
        ]))).called(1),
    expect: () => [
      isA<StatementImportState>().having((s) => s.status, 'status', StatementImportStatus.importing),
      isA<StatementImportState>()
          .having((s) => s.status, 'status', StatementImportStatus.done)
          .having((s) => s.result, 'result', const ImportStatementResponse(expensesCreated: 1, incomesCreated: 1)),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'a failed import keeps the review so the user can retry',
    build: build,
    seed: () => ready,
    setUp: () => when(() => statements.importLines(any())).thenThrow(ApiException.network()),
    act: (bloc) => bloc.add(const StatementImportSubmitted()),
    expect: () => [
      ready.copyWith(status: StatementImportStatus.importing),
      ready.copyWith(actionError: () => ApiException.network()),
    ],
  );

  blocTest<StatementImportBloc, StatementImportState>(
    'nothing selected, nothing sent',
    build: build,
    seed: () => ready.copyWith(lines: [for (final l in ready.lines) l.copyWith(selected: false)]),
    act: (bloc) => bloc.add(const StatementImportSubmitted()),
    expect: () => <StatementImportState>[],
    verify: (_) => verifyNever(() => statements.importLines(any())),
  );
}
