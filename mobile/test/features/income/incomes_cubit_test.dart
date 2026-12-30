import 'dart:async';

import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/income/cubit/incomes_cubit.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const month = YearMonth(2026, 9);
  const categories = [CategoryResponse(id: 1, name: 'Salário')];
  final salary =
      IncomeResponse(id: 1, amount: const Money(250000), source: 'Salário', receivedOn: DateTime(2026, 9, 1), categoryId: 1);
  final freelance = IncomeResponse(id: 2, amount: const Money(30000), receivedOn: DateTime(2026, 9, 20));
  final loan = IncomeResponse(id: 3, amount: const Money(1000000), receivedOn: DateTime(2026, 9, 10), loanId: 7);
  const linked = ApiException(status: 409, code: ApiErrorCode.incomeLinkedToLoan, properties: {'loanId': 7});

  late MockIncomeRepository incomes;
  late MockCategoryRepository categoryRepository;

  setUpAll(registerFallbacks);

  setUp(() {
    incomes = MockIncomeRepository();
    categoryRepository = MockCategoryRepository();
    when(() => incomes.findByPeriod(month, month)).thenAnswer((_) async => [salary, loan, freelance]);
    when(() => categoryRepository.findAll()).thenAnswer((_) async => categories);
  });

  IncomesCubit build() => IncomesCubit(incomes: incomes, categories: categoryRepository, initialMonth: month);
  final loaded = IncomesState(
      month: month, status: IncomesStatus.success, incomes: [salary, loan, freelance], categories: categories);

  blocTest<IncomesCubit, IncomesState>(
    'loads the month',
    build: build,
    act: (cubit) => cubit.load(),
    expect: () => [const IncomesState(month: month, status: IncomesStatus.loading), loaded],
  );

  test('lists newest first and keeps loan money out of the total', () {
    expect(loaded.sorted, [freelance, loan, salary]);
    expect(loaded.total, const Money(280000));
    expect(loaded.loanTotal, const Money(1000000));
    expect(loaded.categoryOf(salary), categories.single);
  });

  test('ignores a slow answer for a month the user already left', () async {
    const october = YearMonth(2026, 10);
    final slow = Completer<List<IncomeResponse>>();
    when(() => incomes.findByPeriod(month, month)).thenAnswer((_) => slow.future);
    when(() => incomes.findByPeriod(october, october)).thenAnswer((_) async => [freelance]);
    final cubit = build();

    final first = cubit.load();
    await cubit.changeMonth(october);
    slow.complete([salary]);
    await first;

    expect(cubit.state.month, october);
    expect(cubit.state.incomes, [freelance]);
    await cubit.close();
  });

  blocTest<IncomesCubit, IncomesState>(
    'reports why the month could not be loaded',
    build: build,
    setUp: () => when(() => incomes.findByPeriod(month, month)).thenThrow(ApiException.network()),
    act: (cubit) => cubit.load(),
    skip: 1,
    expect: () => [IncomesState(month: month, status: IncomesStatus.failure, error: ApiException.network())],
  );

  blocTest<IncomesCubit, IncomesState>(
    'deletes an income',
    build: build,
    seed: () => loaded,
    setUp: () => when(() => incomes.delete(1)).thenAnswer((_) async {}),
    act: (cubit) => cubit.delete(salary),
    expect: () => [loaded.copyWith(incomes: [loan, freelance])],
  );

  blocTest<IncomesCubit, IncomesState>(
    'deleting loan money asks first, because the whole loan goes with it',
    build: build,
    seed: () => loaded,
    setUp: () {
      when(() => incomes.delete(3)).thenThrow(linked);
      when(() => incomes.delete(3, cascade: true)).thenAnswer((_) async {});
    },
    act: (cubit) async {
      await cubit.delete(loan);
      await cubit.delete(loan, cascade: true);
    },
    expect: () => [
      loaded.copyWith(pendingCascade: () => loan),
      loaded.copyWith(incomes: [salary, freelance]),
    ],
  );

  blocTest<IncomesCubit, IncomesState>(
    'a failed delete is reported every time and keeps the list',
    build: build,
    seed: () => loaded,
    setUp: () => when(() => incomes.delete(1)).thenThrow(ApiException.network()),
    act: (cubit) async {
      await cubit.delete(salary);
      await cubit.delete(salary);
    },
    expect: () => [
      loaded.copyWith(actionError: () => ApiException.network()),
      loaded,
      loaded.copyWith(actionError: () => ApiException.network()),
    ],
  );
}
