import 'dart:async';

import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/income/cubit/income_form_cubit.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const categories = [CategoryResponse(id: 1, name: 'Trabalho')];
  final original = IncomeResponse(
      id: 9, amount: const Money(250000), source: 'Salário', receivedOn: DateTime(2026, 9, 1), categoryId: 1);

  late MockIncomeRepository incomes;
  late MockCategoryRepository categoryRepository;

  setUpAll(registerFallbacks);

  setUp(() {
    incomes = MockIncomeRepository();
    categoryRepository = MockCategoryRepository();
    when(() => incomes.create(any())).thenAnswer((_) async => const IncomeResponse(id: 1));
    when(() => incomes.update(any(), any())).thenAnswer((_) async => const IncomeResponse(id: 9));
  });

  IncomeFormCubit build({IncomeResponse? editing}) => IncomeFormCubit(
        incomes: incomes,
        categories: categoryRepository,
        availableCategories: categories,
        original: editing,
        now: () => DateTime(2026, 10, 31, 12, 30),
      );

  test('a new income is received today and needs an amount', () {
    final state = build().state;

    expect(state.receivedOn, DateTime(2026, 10, 31));
    expect(state.canSave, isFalse);
  });

  blocTest<IncomeFormCubit, IncomeFormState>(
    'creates with every field',
    build: build,
    act: (cubit) => cubit
      ..amountChanged(const Money(250050))
      ..sourceChanged(' Salário ')
      ..categoryChanged(1)
      ..save(),
    skip: 3,
    expect: () => [
      isA<IncomeFormState>().having((s) => s.status, 'status', FormStatus.saving),
      isA<IncomeFormState>().having((s) => s.status, 'status', FormStatus.saved),
    ],
    verify: (_) {
      final request = verify(() => incomes.create(captureAny())).captured.single as CreateIncomeRequest;
      expect(request.toJson(),
          {'amount': 2500.5, 'source': 'Salário', 'receivedOn': '2026-10-31', 'categoryId': 1});
    },
  );

  blocTest<IncomeFormCubit, IncomeFormState>(
    'editing sends only what changed',
    build: () => build(editing: original),
    act: (cubit) => cubit
      ..sourceChanged('')
      ..receivedOnChanged(DateTime(2026, 9, 2))
      ..save(),
    verify: (_) {
      final request = verify(() => incomes.update(9, captureAny())).captured.single as UpdateIncomeRequest;
      expect(request.toJson(), {'source': null, 'receivedOn': '2026-09-02'});
    },
  );

  blocTest<IncomeFormCubit, IncomeFormState>(
    'an income without a date is not silently dated today by an unrelated edit',
    build: () => build(editing: const IncomeResponse(id: 9, amount: Money(100))),
    act: (cubit) => cubit
      ..sourceChanged('Venda')
      ..save(),
    verify: (_) {
      final request = verify(() => incomes.update(9, captureAny())).captured.single as UpdateIncomeRequest;
      expect(request.toJson(), {'source': 'Venda'});
    },
  );

  blocTest<IncomeFormCubit, IncomeFormState>(
    'saving an untouched edit makes no call',
    build: () => build(editing: original),
    act: (cubit) => cubit.save(),
    expect: () => [isA<IncomeFormState>().having((s) => s.status, 'status', FormStatus.saved)],
    verify: (_) => verifyNever(() => incomes.update(any(), any())),
  );

  blocTest<IncomeFormCubit, IncomeFormState>(
    'a rejected save keeps the draft and exposes the problem',
    build: build,
    setUp: () => when(() => incomes.create(any())).thenThrow(ApiException.network()),
    act: (cubit) => cubit
      ..amountChanged(const Money(1))
      ..save(),
    skip: 2,
    expect: () => [
      isA<IncomeFormState>()
          .having((s) => s.status, 'status', FormStatus.failure)
          .having((s) => s.error, 'error', ApiException.network())
          .having((s) => s.amount, 'amount', const Money(1)),
    ],
  );

  blocTest<IncomeFormCubit, IncomeFormState>(
    'creates a category inline and selects it',
    build: build,
    setUp: () => when(() => categoryRepository.create('Extra'))
        .thenAnswer((_) async => const CategoryResponse(id: 2, name: 'Extra')),
    act: (cubit) => cubit.createCategory(' Extra '),
    expect: () => [
      isA<IncomeFormState>()
          .having((s) => s.categories.map((c) => c.name), 'categories', ['Extra', 'Trabalho'])
          .having((s) => s.categoryId, 'categoryId', 2),
    ],
  );

  test('answers arriving after the sheet closed are ignored', () async {
    final category = Completer<CategoryResponse>();
    final saved = Completer<IncomeResponse>();
    when(() => categoryRepository.create(any())).thenAnswer((_) => category.future);
    when(() => incomes.create(any())).thenAnswer((_) => saved.future);
    final cubit = build()..amountChanged(const Money(100));
    final pending = [cubit.createCategory('Mercado'), cubit.save()];
    await cubit.close();
    category.complete(const CategoryResponse(id: 9, name: 'Mercado'));
    saved.complete(const IncomeResponse(id: 1));

    await expectLater(Future.wait(pending), completes);
  });
}
