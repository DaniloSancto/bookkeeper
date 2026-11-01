import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/dashboard/domain/dashboard_summary.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:flutter_test/flutter_test.dart';

ExpenseResponse expense(int id, int cents, DateTime paidAt, {int? categoryId, PaymentType? type, int? fees}) =>
    ExpenseResponse(
      id: id,
      amount: Money(cents),
      paidAt: paidAt,
      categoryId: categoryId,
      paymentType: type,
      fees: fees == null ? null : Money(fees),
    );

void main() {
  const october = YearMonth(2026, 10);
  const categories = [CategoryResponse(id: 1, name: 'Mercado'), CategoryResponse(id: 2, name: 'Transporte')];

  final expenses = [
    expense(1, 10000, DateTime(2026, 10, 2, 9), categoryId: 1, type: PaymentType.pix),
    expense(2, 5000, DateTime(2026, 10, 2, 18), categoryId: 2, type: PaymentType.credit, fees: 150),
    expense(3, 2500, DateTime(2026, 10, 20), type: PaymentType.credit),
    expense(4, 30000, DateTime(2026, 10, 25), categoryId: 1),
    const ExpenseResponse(id: 5, paidAt: null),
    expense(6, 8000, DateTime(2026, 9, 15), categoryId: 1),
    expense(7, 4000, DateTime(2026, 5, 1)),
  ];
  final incomes = [
    IncomeResponse(id: 1, amount: const Money(500000), receivedOn: DateTime(2026, 10, 5)),
    IncomeResponse(id: 2, amount: const Money(900000), receivedOn: DateTime(2026, 10, 6), loanId: 3),
  ];

  DashboardSummary summarize({DateTime? today}) => DashboardSummary.compute(
        month: october,
        expenses: expenses,
        incomes: incomes,
        categories: categories,
        today: today ?? DateTime(2026, 11, 1),
      );

  test('totals only the selected month', () {
    final summary = summarize();

    expect(summary.spent, const Money(47500));
    expect(summary.fees, const Money(150));
    expect(summary.expenseCount, 4);
  });

  test('income excludes money received from loans', () {
    final summary = summarize();

    expect(summary.income, const Money(500000));
    expect(summary.balance, const Money(500000 - 47500));
  });

  test('compares with the previous month', () {
    final summary = summarize();

    expect(summary.previousSpent, const Money(8000));
    expect(summary.changeVsPrevious, closeTo((47500 - 8000) / 8000, 1e-9));
  });

  test('daily average uses elapsed days for the current month and all days for a past one', () {
    expect(summarize(today: DateTime(2026, 11, 1)).dailyAverage, Money((47500 / 31).round()));
    expect(summarize(today: DateTime(2026, 10, 10)).dailyAverage, Money((47500 / 10).round()));
  });

  test('breaks spending down by category, largest first, with uncategorized last-resort label', () {
    final slices = summarize().byCategory;

    expect(slices.map((s) => s.label), ['Mercado', 'Transporte', 'Sem categoria']);
    expect(slices.map((s) => s.total), const [Money(40000), Money(5000), Money(2500)]);
    expect(slices.first.share, closeTo(40000 / 47500, 1e-9));
  });

  test('breaks spending down by payment type', () {
    final slices = summarize().byPaymentType;

    expect(slices.map((s) => s.type), [null, PaymentType.pix, PaymentType.credit]);
    expect(slices.map((s) => s.total), const [Money(30000), Money(10000), Money(7500)]);
    expect(slices.first.label, 'Não informado');
  });

  test('six-month trend, oldest first, including empty months', () {
    final trend = summarize().trend;

    expect(trend.map((m) => m.month), [
      const YearMonth(2026, 5),
      const YearMonth(2026, 6),
      const YearMonth(2026, 7),
      const YearMonth(2026, 8),
      const YearMonth(2026, 9),
      october,
    ]);
    expect(trend.map((m) => m.total.cents), [4000, 0, 0, 0, 8000, 47500]);
  });

  test('per-day totals cover every day of the month', () {
    final daily = summarize().daily;

    expect(daily, hasLength(31));
    expect(daily[1], const Money(15000));
    expect(daily[24], const Money(30000));
    expect(daily[0], Money.zero);
  });

  test('top expenses are the largest of the month', () {
    expect(summarize().topExpenses.map((e) => e.id), [4, 1, 2, 3]);
  });

  test('an empty month is all zeros, not an error', () {
    final summary = DashboardSummary.compute(
      month: october,
      expenses: const [],
      incomes: const [],
      categories: const [],
      today: DateTime(2026, 11, 1),
    );

    expect(summary.spent, Money.zero);
    expect(summary.changeVsPrevious, isNull);
    expect(summary.byCategory, isEmpty);
    expect(summary.isEmpty, isTrue);
  });
}
