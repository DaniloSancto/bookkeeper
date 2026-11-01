import 'package:bookkeeper/app/theme.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/auth/cubit/auth_cubit.dart';
import 'package:bookkeeper/features/auth/data/auth_repository.dart';
import 'package:bookkeeper/features/category/data/category_repository.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/dashboard/cubit/dashboard_cubit.dart';
import 'package:bookkeeper/features/dashboard/view/dashboard_page.dart';
import 'package:bookkeeper/features/expense/bloc/expenses_bloc.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/expense/data/expense_repository.dart';
import 'package:bookkeeper/features/expense/view/expenses_page.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:bookkeeper/features/income/data/income_repository.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:mocktail/mocktail.dart';

import '../support/mocks.dart';

void main() {
  final month = YearMonth.now();
  DateTime day(int d, [int h = 12]) => DateTime(month.year, month.month, d, h);
  const categories = [CategoryResponse(id: 1, name: 'Mercado'), CategoryResponse(id: 2, name: 'Transporte')];
  final expenses = [
    ExpenseResponse(id: 1, amount: const Money(25000), description: 'Compras', paidAt: day(1), categoryId: 1,
        paymentType: PaymentType.debit),
    ExpenseResponse(id: 2, amount: const Money(450), description: 'Ônibus', paidAt: day(1, 7), categoryId: 2,
        paymentType: PaymentType.pix),
    ExpenseResponse(id: 3, amount: const Money(1990), location: 'Farmácia', paidAt: day(1, 9),
        fees: const Money(100)),
  ];

  late MockExpenseRepository expenseRepository;
  late MockCategoryRepository categoryRepository;
  late MockIncomeRepository incomeRepository;
  late MockAuthRepository authRepository;

  setUpAll(() async {
    registerFallbacks();
    await initializeDateFormatting('pt_BR');
  });

  setUp(() {
    expenseRepository = MockExpenseRepository();
    categoryRepository = MockCategoryRepository();
    incomeRepository = MockIncomeRepository();
    authRepository = MockAuthRepository();
    when(() => expenseRepository.findByPeriod(any(), any())).thenAnswer((_) async => expenses);
    when(() => categoryRepository.findAll()).thenAnswer((_) async => categories);
    when(() => incomeRepository.findByPeriod(any(), any()))
        .thenAnswer((_) async => [IncomeResponse(id: 1, amount: const Money(500000), receivedOn: day(1))]);
    when(() => authRepository.sessionExpired).thenAnswer((_) => const Stream.empty());
  });

  Widget harness(Widget page) => MultiRepositoryProvider(
        providers: [
          RepositoryProvider<ExpenseRepository>.value(value: expenseRepository),
          RepositoryProvider<CategoryRepository>.value(value: categoryRepository),
          RepositoryProvider<IncomeRepository>.value(value: incomeRepository),
          RepositoryProvider<AuthRepository>.value(value: authRepository),
        ],
        child: MultiBlocProvider(
          providers: [
            BlocProvider(create: (_) => AuthCubit(authRepository)),
            BlocProvider(
              create: (_) => ExpensesBloc(
                  expenses: expenseRepository, categories: categoryRepository, initialMonth: month)
                ..add(const ExpensesStarted()),
            ),
            BlocProvider(
              create: (_) => DashboardCubit(
                expenses: expenseRepository,
                incomes: incomeRepository,
                categories: categoryRepository,
                initialMonth: month,
              )..load(),
            ),
          ],
          child: MaterialApp(
            theme: AppTheme.light,
            locale: const Locale('pt', 'BR'),
            supportedLocales: const [Locale('pt', 'BR')],
            localizationsDelegates: GlobalMaterialLocalizations.delegates,
            home: page,
          ),
        ),
      );

  testWidgets('expenses page lists the month with its total and filters by category', (tester) async {
    await tester.pumpWidget(harness(const ExpensesPage()));
    await tester.pumpAndSettle();

    expect(find.text('Compras'), findsOneWidget);
    expect(find.text('Ônibus'), findsOneWidget);
    expect(find.text('Farmácia'), findsOneWidget);
    expect(find.text('3'), findsOneWidget);
    expect(find.text(const Money(27440).format()), findsWidgets);

    await tester.tap(find.widgetWithText(ChoiceChip, 'Transporte'));
    await tester.pumpAndSettle();

    expect(find.text('Compras'), findsNothing);
    expect(find.text('Total filtrado'), findsOneWidget);
    expect(find.text(const Money(450).format()), findsWidgets);
  });

  testWidgets('the new-expense sheet opens with the money keypad field', (tester) async {
    await tester.pumpWidget(harness(const ExpensesPage()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Novo gasto'));
    await tester.pumpAndSettle();

    expect(find.text('Adicionar gasto'), findsOneWidget);
    await tester.enterText(find.widgetWithText(TextField, 'Valor'), '1250');
    await tester.pump();
    expect(find.text('12,50'), findsOneWidget);
  });

  testWidgets('dashboard renders KPIs and every chart on a narrow phone', (tester) async {
    tester.view.physicalSize = const Size(1080, 2340);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(harness(const DashboardPage()));
    await tester.pumpAndSettle();

    expect(find.text('Gasto no mês'), findsOneWidget);
    expect(find.text(const Money(500000).format()), findsOneWidget);
    for (final section in ['Por categoria', 'Sem categoria', 'Gasto por dia', 'Formas de pagamento', 'Maiores gastos']) {
      await tester.scrollUntilVisible(find.text(section), 300);
      expect(find.text(section), findsOneWidget);
    }
    expect(tester.takeException(), isNull);
  });
}
