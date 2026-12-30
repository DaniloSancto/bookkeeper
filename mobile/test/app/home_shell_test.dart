import 'package:bookkeeper/app/home_shell.dart';
import 'package:bookkeeper/app/theme.dart';
import 'package:bookkeeper/features/auth/cubit/auth_cubit.dart';
import 'package:bookkeeper/features/category/data/category_repository.dart';
import 'package:bookkeeper/features/expense/data/expense_repository.dart';
import 'package:bookkeeper/features/income/data/income_repository.dart';
import 'package:bookkeeper/features/loan/data/loan_repository.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:mocktail/mocktail.dart';

import '../support/mocks.dart';

void main() {
  setUpAll(() async {
    registerFallbacks();
    await initializeDateFormatting('pt_BR');
  });

  testWidgets('each tab reloads on arrival, so it reflects what the others did', (tester) async {
    tester.view.physicalSize = const Size(1080, 2340);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final expenses = MockExpenseRepository();
    final incomes = MockIncomeRepository();
    final loans = MockLoanRepository();
    final categories = MockCategoryRepository();
    final auth = MockAuthRepository();
    when(() => expenses.findByPeriod(any(), any())).thenAnswer((_) async => []);
    when(() => incomes.findByPeriod(any(), any())).thenAnswer((_) async => []);
    when(() => loans.findAll()).thenAnswer((_) async => []);
    when(() => categories.findAll()).thenAnswer((_) async => []);
    when(() => auth.sessionExpired).thenAnswer((_) => const Stream.empty());
    await tester.pumpWidget(MultiRepositoryProvider(
      providers: [
        RepositoryProvider<ExpenseRepository>.value(value: expenses),
        RepositoryProvider<IncomeRepository>.value(value: incomes),
        RepositoryProvider<LoanRepository>.value(value: loans),
        RepositoryProvider<CategoryRepository>.value(value: categories),
      ],
      child: BlocProvider(
        create: (_) => AuthCubit(auth),
        child: MaterialApp(
          theme: AppTheme.light,
          locale: const Locale('pt', 'BR'),
          supportedLocales: const [Locale('pt', 'BR')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: const HomeShell(),
        ),
      ),
    ));
    await tester.pumpAndSettle();
    clearInteractions(expenses);
    clearInteractions(incomes);

    await tester.tap(find.widgetWithText(NavigationDestination, 'Receitas'));
    await tester.pumpAndSettle();
    expect(find.text('Nenhuma receita neste mês'), findsOneWidget);
    verify(() => incomes.findByPeriod(any(), any())).called(1);

    await tester.tap(find.widgetWithText(NavigationDestination, 'Empréstimos'));
    await tester.pumpAndSettle();
    expect(find.text('Nenhum empréstimo'), findsOneWidget);
    verify(() => loans.findAll()).called(1);

    await tester.tap(find.widgetWithText(NavigationDestination, 'Gastos'));
    await tester.pumpAndSettle();
    verify(() => expenses.findByPeriod(any(), any())).called(1);

    // Every tab's floating button is mounted: opening a route must not clash their hero tags.
    await tester.tap(find.text('Novo gasto'));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
}
