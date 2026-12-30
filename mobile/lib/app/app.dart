import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import '../features/auth/cubit/auth_cubit.dart';
import '../features/auth/data/auth_repository.dart';
import '../features/auth/view/login_page.dart';
import '../features/category/data/category_repository.dart';
import '../features/expense/data/expense_repository.dart';
import '../features/income/data/income_repository.dart';
import '../features/loan/data/loan_repository.dart';
import '../features/statement/data/statement_repository.dart';
import 'home_shell.dart';
import 'theme.dart';

class BookkeeperApp extends StatelessWidget {
  const BookkeeperApp({
    super.key,
    required this.auth,
    required this.expenses,
    required this.incomes,
    required this.categories,
    required this.loans,
    required this.statements,
    this.navigatorKey,
  });

  final AuthRepository auth;
  final ExpenseRepository expenses;
  final IncomeRepository incomes;
  final CategoryRepository categories;
  final LoanRepository loans;
  final StatementRepository statements;
  final GlobalKey<NavigatorState>? navigatorKey;

  @override
  Widget build(BuildContext context) {
    return MultiRepositoryProvider(
      providers: [
        RepositoryProvider<AuthRepository>.value(value: auth),
        RepositoryProvider<ExpenseRepository>.value(value: expenses),
        RepositoryProvider<IncomeRepository>.value(value: incomes),
        RepositoryProvider<CategoryRepository>.value(value: categories),
        RepositoryProvider<LoanRepository>.value(value: loans),
        RepositoryProvider<StatementRepository>.value(value: statements),
      ],
      child: BlocProvider(
        create: (_) => AuthCubit(auth)..start(),
        child: MaterialApp(
          navigatorKey: navigatorKey,
          title: 'Bookkeeper',
          debugShowCheckedModeBanner: false,
          theme: AppTheme.light,
          darkTheme: AppTheme.dark,
          locale: const Locale('pt', 'BR'),
          supportedLocales: const [Locale('pt', 'BR')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: BlocBuilder<AuthCubit, AuthState>(
            buildWhen: (previous, current) => previous.status != current.status,
            builder: (context, state) => switch (state.status) {
              AuthStatus.unknown => const Scaffold(body: Center(child: CircularProgressIndicator())),
              AuthStatus.unauthenticated => const LoginPage(),
              // A fresh shell per session, so no data outlives a logout.
              AuthStatus.authenticated => HomeShell(key: UniqueKey()),
            },
          ),
        ),
      ),
    );
  }
}
