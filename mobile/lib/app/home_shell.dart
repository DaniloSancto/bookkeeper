import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../core/period/year_month.dart';
import '../features/dashboard/cubit/dashboard_cubit.dart';
import '../features/dashboard/view/dashboard_page.dart';
import '../features/expense/bloc/expenses_bloc.dart';
import '../features/expense/view/expenses_page.dart';

class HomeShell extends StatefulWidget {
  const HomeShell({super.key});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _index = 0;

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
          body: IndexedStack(index: _index, children: const [ExpensesPage(), DashboardPage()]),
          bottomNavigationBar: NavigationBar(
            selectedIndex: _index,
            onDestinationSelected: (index) {
              // Expenses may have changed on the other tab: the dashboard reflects them on arrival.
              if (index == 1 && _index != 1) context.read<DashboardCubit>().load();
              setState(() => _index = index);
            },
            destinations: const [
              NavigationDestination(
                icon: Icon(Icons.receipt_long_outlined),
                selectedIcon: Icon(Icons.receipt_long),
                label: 'Gastos',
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
