import 'dart:async';

import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/dashboard/cubit/dashboard_cubit.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const october = YearMonth(2026, 10);

  late MockExpenseRepository expenses;
  late MockIncomeRepository incomes;
  late MockCategoryRepository categories;

  setUpAll(registerFallbacks);

  setUp(() {
    expenses = MockExpenseRepository();
    incomes = MockIncomeRepository();
    categories = MockCategoryRepository();
    when(() => categories.findAll()).thenAnswer((_) async => const []);
  });

  DashboardCubit build() => DashboardCubit(
        expenses: expenses,
        incomes: incomes,
        categories: categories,
        initialMonth: october,
        now: () => DateTime(2026, 11, 1),
      );

  blocTest<DashboardCubit, DashboardState>(
    'fetches the trend window of expenses and the month of incomes, then summarizes',
    build: build,
    setUp: () {
      when(() => expenses.findByPeriod(const YearMonth(2026, 5), october))
          .thenAnswer((_) async => [ExpenseResponse(id: 1, amount: const Money(1000), paidAt: DateTime(2026, 10, 3))]);
      when(() => incomes.findByPeriod(october, october))
          .thenAnswer((_) async => [IncomeResponse(id: 1, amount: const Money(5000), receivedOn: DateTime(2026, 10, 1))]);
    },
    act: (cubit) => cubit.load(),
    expect: () => [
      isA<DashboardState>().having((s) => s.status, 'status', DashboardStatus.loading),
      isA<DashboardState>()
          .having((s) => s.status, 'status', DashboardStatus.success)
          .having((s) => s.summary?.spent, 'spent', const Money(1000))
          .having((s) => s.summary?.balance, 'balance', const Money(4000)),
    ],
  );

  blocTest<DashboardCubit, DashboardState>(
    'switching month loads the new one',
    build: build,
    setUp: () {
      when(() => expenses.findByPeriod(any(), any())).thenAnswer((_) async => []);
      when(() => incomes.findByPeriod(any(), any())).thenAnswer((_) async => []);
    },
    act: (cubit) => cubit.changeMonth(october.previous),
    verify: (_) => verify(() => expenses.findByPeriod(const YearMonth(2026, 4), october.previous)).called(1),
  );

  blocTest<DashboardCubit, DashboardState>(
    'a failure keeps the previous summary visible',
    build: build,
    setUp: () => when(() => expenses.findByPeriod(any(), any())).thenThrow(ApiException.network()),
    act: (cubit) => cubit.load(),
    skip: 1,
    expect: () => [
      isA<DashboardState>()
          .having((s) => s.status, 'status', DashboardStatus.failure)
          .having((s) => s.error, 'error', ApiException.network()),
    ],
  );

  for (final fails in [false, true]) {
    test('an answer (failure: $fails) arriving after the screen closed is ignored', () async {
      final slow = Completer<List<ExpenseResponse>>();
      when(() => expenses.findByPeriod(any(), any())).thenAnswer((_) => slow.future);
      when(() => incomes.findByPeriod(any(), any())).thenAnswer((_) async => []);
      final cubit = build();
      final loading = cubit.load();
      await cubit.close();
      fails ? slow.completeError(ApiException.network()) : slow.complete([]);

      await expectLater(loading, completes);
    });
  }
}
