import 'package:equatable/equatable.dart';

import '../../../core/contract/money.dart';
import '../../../core/period/year_month.dart';
import '../../category/data/dto/category_dto.dart';
import '../../expense/data/dto/expense_dto.dart';
import '../../income/data/dto/income_dto.dart';

class CategorySlice extends Equatable {
  const CategorySlice({required this.categoryId, required this.label, required this.total, required this.share});

  /// Null for uncategorized spending.
  final int? categoryId;
  final String label;
  final Money total;

  /// Fraction of the month's spending, 0..1.
  final double share;

  @override
  List<Object?> get props => [categoryId, label, total, share];
}

class PaymentSlice extends Equatable {
  const PaymentSlice({required this.type, required this.total, required this.share});

  final PaymentType? type;
  final Money total;
  final double share;

  String get label => type?.label ?? 'Não informado';

  @override
  List<Object?> get props => [type, total, share];
}

class MonthTotal extends Equatable {
  const MonthTotal(this.month, this.total);

  final YearMonth month;
  final Money total;

  @override
  List<Object?> get props => [month, total];
}

/// Everything the dashboard shows for one month, derived from the records the
/// user entered. Pure: no I/O, so it is tested without mocks.
class DashboardSummary extends Equatable {
  const DashboardSummary({
    required this.month,
    required this.spent,
    required this.fees,
    required this.income,
    required this.expenseCount,
    required this.dailyAverage,
    required this.previousSpent,
    required this.byCategory,
    required this.byPaymentType,
    required this.trend,
    required this.daily,
    required this.topExpenses,
    required this.categoryIds,
  });

  static const trendMonths = 6;
  static const topCount = 5;

  /// [expenses] must cover the trend window ([trendMonths] up to [month]);
  /// [incomes] must cover [month]. Loan money is not counted as income.
  factory DashboardSummary.compute({
    required YearMonth month,
    required List<ExpenseResponse> expenses,
    required List<IncomeResponse> incomes,
    required List<CategoryResponse> categories,
    required DateTime today,
  }) {
    Money sum(Iterable<Money?> values) => values.fold(Money.zero, (total, value) => total + (value ?? Money.zero));

    List<ExpenseResponse> inMonth(YearMonth m) =>
        [for (final e in expenses) if (e.paidAt != null && m.contains(e.paidAt!)) e];

    final current = inMonth(month);
    final spent = sum(current.map((e) => e.amount));
    double shareOf(Money part) => spent.isZero ? 0 : part.cents / spent.cents;

    final names = {for (final c in categories) c.id: c.name};
    final perCategory = <int?, Money>{};
    final perType = <PaymentType?, Money>{};
    final daily = List.filled(month.dayCount, Money.zero);
    for (final e in current) {
      final amount = e.amount ?? Money.zero;
      perCategory.update(e.categoryId, (t) => t + amount, ifAbsent: () => amount);
      perType.update(e.paymentType, (t) => t + amount, ifAbsent: () => amount);
      daily[e.paidAt!.day - 1] += amount;
    }

    final byCategory = [
      for (final entry in perCategory.entries)
        CategorySlice(
          categoryId: entry.key,
          label: entry.key == null ? 'Sem categoria' : names[entry.key] ?? 'Categoria removida',
          total: entry.value,
          share: shareOf(entry.value),
        ),
    ]..sort((a, b) => b.total.compareTo(a.total));

    final byPaymentType = [
      for (final entry in perType.entries) PaymentSlice(type: entry.key, total: entry.value, share: shareOf(entry.value)),
    ]..sort((a, b) => b.total.compareTo(a.total));

    final elapsedDays = YearMonth.of(today) == month ? today.day : month.dayCount;

    final topExpenses = [for (final e in current) if (e.amount != null) e]
      ..sort((a, b) => b.amount!.compareTo(a.amount!));

    return DashboardSummary(
      month: month,
      spent: spent,
      fees: sum(current.map((e) => e.fees)),
      income: sum([
        for (final i in incomes)
          if (!i.isLoan && i.receivedOn != null && month.contains(i.receivedOn!)) i.amount,
      ]),
      expenseCount: current.length,
      dailyAverage: Money((spent.cents / elapsedDays).round()),
      previousSpent: sum(inMonth(month.previous).map((e) => e.amount)),
      byCategory: byCategory,
      byPaymentType: byPaymentType,
      trend: [
        for (var back = trendMonths - 1; back >= 0; back--)
          MonthTotal(month.minus(back), sum(inMonth(month.minus(back)).map((e) => e.amount))),
      ],
      daily: daily,
      topExpenses: topExpenses.take(topCount).toList(),
      categoryIds: [for (final c in categories) c.id]..sort(),
    );
  }

  final YearMonth month;
  final Money spent;
  final Money fees;
  final Money income;
  final int expenseCount;
  final Money dailyAverage;
  final Money previousSpent;
  final List<CategorySlice> byCategory;
  final List<PaymentSlice> byPaymentType;

  /// Oldest first, ending at [month].
  final List<MonthTotal> trend;

  /// Index 0 is the 1st of the month.
  final List<Money> daily;
  final List<ExpenseResponse> topExpenses;

  /// Every category of the user, by id: what chart colors are assigned from.
  final List<int> categoryIds;

  Money get balance => income - spent;

  /// Relative change of [spent] against the previous month; null when there is nothing to compare with.
  double? get changeVsPrevious =>
      previousSpent.isZero ? null : (spent.cents - previousSpent.cents) / previousSpent.cents;

  bool get isEmpty => expenseCount == 0 && income.isZero;

  @override
  List<Object?> get props => [
        month,
        spent,
        fees,
        income,
        expenseCount,
        dailyAverage,
        previousSpent,
        byCategory,
        byPaymentType,
        trend,
        daily,
        topExpenses,
        categoryIds,
      ];
}
