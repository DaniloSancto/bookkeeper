import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../core/period/year_month.dart';
import '../features/dashboard/cubit/dashboard_cubit.dart';
import '../features/dashboard/view/dashboard_page.dart';
import '../features/expense/bloc/expenses_bloc.dart';
import '../features/expense/view/expenses_page.dart';
import '../features/income/cubit/incomes_cubit.dart';
import '../features/income/view/incomes_page.dart';
import '../features/loan/cubit/loans_cubit.dart';
import '../features/loan/view/loans_page.dart';

class HomeShell extends StatefulWidget {
  const HomeShell({super.key});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _index = 0;

  /// What one tab does shows up in the others (an import creates expenses and
  /// incomes, deleting a loan's income removes expenses), so each reloads on arrival.
  void _open(BuildContext context, int index) {
    if (index == _index) return;
    switch (index) {
      case 0:
        context.read<ExpensesBloc>().add(const ExpensesRefreshed());
      case 1:
        context.read<IncomesCubit>().load();
      case 2:
        context.read<LoansCubit>().load();
      case 3:
        context.read<DashboardCubit>().load();
    }
    setState(() => _index = index);
  }

  @override
  Widget build(BuildContext context) {
    final month = YearMonth.now();
    return MultiBlocProvider(
      providers: [
        BlocProvider(
          create: (context) =>
              ExpensesBloc(expenses: context.read(), categories: context.read(), initialMonth: month)
                ..add(const ExpensesStarted()),
        ),
        BlocProvider(
          create: (context) =>
              IncomesCubit(incomes: context.read(), categories: context.read(), initialMonth: month),
        ),
        BlocProvider(create: (context) => LoansCubit(context.read())),
        BlocProvider(
          create: (context) => DashboardCubit(
            expenses: context.read(),
            incomes: context.read(),
            categories: context.read(),
            initialMonth: month,
          )..load(),
        ),
      ],
      child: Builder(
        builder: (context) => Scaffold(
          body: IndexedStack(index: _index, children: const [ExpensesPage(), IncomesPage(), LoansPage(), DashboardPage()]),
          bottomNavigationBar: NavigationBar(
            selectedIndex: _index,
            onDestinationSelected: (index) => _open(context, index),
            destinations: const [
              NavigationDestination(
                icon: Icon(Icons.receipt_long_outlined),
                selectedIcon: Icon(Icons.receipt_long),
                label: 'Gastos',
              ),
              NavigationDestination(
                icon: Icon(Icons.savings_outlined),
                selectedIcon: Icon(Icons.savings),
                label: 'Receitas',
              ),
              NavigationDestination(
                icon: Icon(Icons.account_balance_outlined),
                selectedIcon: Icon(Icons.account_balance),
                label: 'Empréstimos',
              ),
              NavigationDestination(
                icon: Icon(Icons.insights_outlined),
                selectedIcon: Icon(Icons.insights),
                label: 'Dashboard',
              ),
            ],
          ),
        ),
      ),
    );
  }
}
