import 'package:bookkeeper/app/theme.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/auth/cubit/auth_cubit.dart';
import 'package:bookkeeper/features/category/data/category_repository.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/income/cubit/incomes_cubit.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:bookkeeper/features/income/data/income_repository.dart';
import 'package:bookkeeper/features/income/view/incomes_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  final month = YearMonth.now();
  final salary = IncomeResponse(
      id: 1, amount: const Money(250000), source: 'Salário', receivedOn: DateTime(month.year, month.month, 1), categoryId: 1);
  final loan = IncomeResponse(
      id: 2, amount: const Money(1000000), source: 'Empréstimo X', receivedOn: DateTime(month.year, month.month, 2), loanId: 7);

  late MockIncomeRepository incomes;
  late MockCategoryRepository categories;
  late MockAuthRepository auth;

  setUpAll(() async {
    registerFallbacks();
    await initializeDateFormatting('pt_BR');
  });

  setUp(() {
    incomes = MockIncomeRepository();
    categories = MockCategoryRepository();
    auth = MockAuthRepository();
    when(() => incomes.findByPeriod(any(), any())).thenAnswer((_) async => [salary, loan]);
    when(() => categories.findAll()).thenAnswer((_) async => const [CategoryResponse(id: 1, name: 'Trabalho')]);
    when(() => auth.sessionExpired).thenAnswer((_) => const Stream.empty());
  });

  Future<void> open(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1080, 2340);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MultiRepositoryProvider(
      providers: [
        RepositoryProvider<IncomeRepository>.value(value: incomes),
        RepositoryProvider<CategoryRepository>.value(value: categories),
      ],
      child: MultiBlocProvider(
        providers: [
          BlocProvider(create: (_) => AuthCubit(auth)),
          BlocProvider(
              create: (_) => IncomesCubit(incomes: incomes, categories: categories, initialMonth: month)..load()),
        ],
        child: MaterialApp(
          theme: AppTheme.light,
          locale: const Locale('pt', 'BR'),
          supportedLocales: const [Locale('pt', 'BR')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: const IncomesPage(),
        ),
      ),
    ));
    await tester.pumpAndSettle();
  }

  testWidgets('lists the month and says loan money is not income', (tester) async {
    await open(tester);

    expect(find.text('Salário'), findsOneWidget);
    expect(find.text('Empréstimo X'), findsOneWidget);
    expect(find.text(const Money(250000).format()), findsNWidgets(2));
    expect(find.textContaining('não conta como renda'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('adds an income and reloads the month', (tester) async {
    when(() => incomes.create(any())).thenAnswer((_) async => const IncomeResponse(id: 3));
    await open(tester);

    await tester.tap(find.text('Nova receita'));
    await tester.pumpAndSettle();
    await tester.enterText(find.widgetWithText(TextField, 'Valor'), '150000');
    await tester.enterText(find.widgetWithText(TextField, 'De onde veio'), 'Freela');
    await tester.pump();
    await tester.tap(find.text('Adicionar receita'));
    await tester.pumpAndSettle();

    final request = verify(() => incomes.create(captureAny())).captured.single as CreateIncomeRequest;
    expect(request.amount, const Money(150000));
    expect(request.source, 'Freela');
    verify(() => incomes.findByPeriod(any(), any())).called(2);
  });

  testWidgets('amount and date of loan money are locked', (tester) async {
    await open(tester);

    await tester.tap(find.text('Empréstimo X'));
    await tester.pumpAndSettle();

    expect(tester.widget<TextField>(find.widgetWithText(TextField, 'Valor')).enabled, isFalse);
    expect(find.textContaining('vêm do empréstimo'), findsOneWidget);
  });

  testWidgets('deleting loan money warns that the loan goes with it', (tester) async {
    when(() => incomes.delete(2)).thenThrow(
        const ApiException(status: 409, code: ApiErrorCode.incomeLinkedToLoan, properties: {'loanId': 7}));
    when(() => incomes.delete(2, cascade: true)).thenAnswer((_) async {});
    await open(tester);

    await tester.drag(find.text('Empréstimo X'), const Offset(-500, 0));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Excluir'));
    await tester.pumpAndSettle();
    expect(find.textContaining('empréstimo inteiro'), findsOneWidget);
    await tester.tap(find.text('Excluir empréstimo'));
    await tester.pumpAndSettle();

    verify(() => incomes.delete(2, cascade: true)).called(1);
    expect(find.text('Empréstimo X'), findsNothing);
  });
}
