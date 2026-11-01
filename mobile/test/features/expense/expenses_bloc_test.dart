import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/expense/bloc/expenses_bloc.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const october = YearMonth(2026, 10);
  const categories = [CategoryResponse(id: 1, name: 'Mercado'), CategoryResponse(id: 2, name: 'Transporte')];
  final coffee = ExpenseResponse(
      id: 1, amount: const Money(800), description: 'Café', paidAt: DateTime(2026, 10, 2, 8), categoryId: 1);
  final groceries = ExpenseResponse(
      id: 2, amount: const Money(25000), location: 'Supermercado', paidAt: DateTime(2026, 10, 5, 19), categoryId: 1);
  final bus = ExpenseResponse(id: 3, amount: const Money(450), description: 'Ônibus', paidAt: DateTime(2026, 10, 5, 7),
      categoryId: 2);
  const linkedToLoan = ApiException(
      status: 409, code: ApiErrorCode.expenseLinkedToLoan, detail: 'reopens installment 2', properties: {'loanId': 5});

  late MockExpenseRepository expenses;
  late MockCategoryRepository categoryRepository;

  setUpAll(registerFallbacks);

  setUp(() {
    expenses = MockExpenseRepository();
    categoryRepository = MockCategoryRepository();
    when(() => categoryRepository.findAll()).thenAnswer((_) async => categories);
    when(() => expenses.findByPeriod(october, october)).thenAnswer((_) async => [coffee, groceries, bus]);
  });

  ExpensesBloc build() => ExpensesBloc(expenses: expenses, categories: categoryRepository, initialMonth: october);

  final loaded = ExpensesState(
    status: ExpensesStatus.success,
    month: october,
    expenses: [coffee, groceries, bus],
    categories: categories,
  );

  blocTest<ExpensesBloc, ExpensesState>(
    'loads the month with categories',
    build: build,
    act: (bloc) => bloc.add(const ExpensesStarted()),
    expect: () => [
      const ExpensesState(month: october, status: ExpensesStatus.loading),
      loaded,
    ],
  );

  test('lists newest first, grouped by day with day totals', () {
    final groups = loaded.days;

    expect(groups.map((g) => g.day), [DateTime(2026, 10, 5), DateTime(2026, 10, 2)]);
    expect(groups.first.expenses, [groceries, bus]);
    expect(groups.first.total, const Money(25450));
    expect(loaded.total, const Money(26250));
  });

  test('search and category filter narrow the list and its total', () {
    expect(loaded.copyWith(query: 'super').visible, [groceries]);
    expect(loaded.copyWith(query: 'ônibus').visible, [bus]);
    expect(loaded.copyWith(categoryFilter: () => 2).visible, [bus]);
    expect(loaded.copyWith(categoryFilter: () => 1).total, const Money(25800));
  });

  blocTest<ExpensesBloc, ExpensesState>(
    'changing month reloads that month',
    build: build,
    seed: () => loaded,
    setUp: () => when(() => expenses.findByPeriod(october.next, october.next)).thenAnswer((_) async => []),
    act: (bloc) => bloc.add(ExpensesMonthChanged(october.next)),
    expect: () => [
      loaded.copyWith(month: october.next, status: ExpensesStatus.loading),
      loaded.copyWith(month: october.next, expenses: const []),
    ],
  );

  blocTest<ExpensesBloc, ExpensesState>(
    'a failed load keeps the error from the contract',
    build: build,
    setUp: () => when(() => expenses.findByPeriod(any(), any())).thenThrow(ApiException.network()),
    act: (bloc) => bloc.add(const ExpensesStarted()),
    expect: () => [
      const ExpensesState(month: october, status: ExpensesStatus.loading),
      ExpensesState(month: october, status: ExpensesStatus.failure, error: ApiException.network()),
    ],
  );

  blocTest<ExpensesBloc, ExpensesState>(
    'deletes an expense',
    build: build,
    seed: () => loaded,
    setUp: () => when(() => expenses.delete(3)).thenAnswer((_) async {}),
    act: (bloc) => bloc.add(ExpenseDeleteRequested(bus)),
    expect: () => [loaded.copyWith(expenses: [coffee, groceries])],
  );

  blocTest<ExpensesBloc, ExpensesState>(
    'deleting a loan installment expense asks for confirmation, then cascades',
    build: build,
    seed: () => loaded,
    setUp: () {
      when(() => expenses.delete(3)).thenThrow(linkedToLoan);
      when(() => expenses.delete(3, cascade: true)).thenAnswer((_) async {});
    },
    act: (bloc) async {
      bloc.add(ExpenseDeleteRequested(bus));
      await Future<void>.delayed(Duration.zero);
      bloc.add(ExpenseDeleteRequested(bus, cascade: true));
    },
    expect: () => [
      loaded.copyWith(pendingCascade: () => CascadeConfirmation(bus, linkedToLoan)),
      loaded.copyWith(expenses: [coffee, groceries]),
    ],
  );

  blocTest<ExpensesBloc, ExpensesState>(
    'dismissing the confirmation keeps the expense',
    build: build,
    seed: () => loaded.copyWith(pendingCascade: () => CascadeConfirmation(bus, linkedToLoan)),
    act: (bloc) => bloc.add(const ExpenseCascadeDismissed()),
    expect: () => [loaded],
  );
}
