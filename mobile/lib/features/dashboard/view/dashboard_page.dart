import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/ui/month_switcher.dart';
import '../../../core/ui/status_views.dart';
import '../../auth/view/account_menu_button.dart';
import '../cubit/dashboard_cubit.dart';
import '../domain/dashboard_summary.dart';
import 'widgets/category_breakdown.dart';
import 'widgets/daily_chart.dart';
import 'widgets/kpis.dart';
import 'widgets/payment_breakdown.dart';
import 'widgets/section.dart';
import 'widgets/top_expenses.dart';
import 'widgets/trend_chart.dart';

class DashboardPage extends StatelessWidget {
  const DashboardPage({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Dashboard'), actions: const [AccountMenuButton()]),
      body: BlocBuilder<DashboardCubit, DashboardState>(
        builder: (context, state) {
          final cubit = context.read<DashboardCubit>();
          final summary = state.summary;
          return RefreshIndicator(
            onRefresh: cubit.load,
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.only(bottom: 24),
              children: [
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 8),
                  child: MonthSwitcher(month: state.month, onChanged: cubit.changeMonth),
                ),
                state.status == DashboardStatus.loading
                    ? const LinearProgressIndicator(minHeight: 2)
                    : const SizedBox(height: 2),
                if (summary == null && state.status == DashboardStatus.failure)
                  Padding(
                    padding: const EdgeInsets.only(top: 64),
                    child: ErrorView(error: state.error, onRetry: cubit.load),
                  )
                else if (summary == null)
                  const Padding(padding: EdgeInsets.only(top: 120), child: Center(child: CircularProgressIndicator()))
                else
                  ..._content(context, summary),
              ],
            ),
          );
        },
      ),
    );
  }

  List<Widget> _content(BuildContext context, DashboardSummary summary) {
    final month = summary.month.label();
    return [
      HeroSpendCard(summary: summary),
      KpiGrid(summary: summary),
      if (summary.expenseCount == 0)
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 24),
          child: EmptyView(
            icon: Icons.donut_large_outlined,
            title: 'Sem gastos em $month',
            body: 'Os gráficos do mês aparecem assim que houver gastos registrados.',
          ),
        )
      else ...[
        DashboardSection(
          title: 'Por categoria',
          subtitle: 'Toque numa fatia para ver o valor',
          child: CategoryBreakdown(summary: summary),
        ),
        DashboardSection(
          title: 'Gasto por dia',
          child: DailyChart(summary: summary),
        ),
      ],
      DashboardSection(
        title: 'Últimos ${DashboardSummary.trendMonths} meses',
        child: TrendChart(trend: summary.trend),
      ),
      if (summary.expenseCount > 0) ...[
        DashboardSection(
          title: 'Formas de pagamento',
          child: PaymentBreakdown(slices: summary.byPaymentType),
        ),
        DashboardSection(
          title: 'Maiores gastos',
          child: TopExpenses(expenses: summary.topExpenses),
        ),
      ],
    ];
  }
}
