import 'dart:async';

import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/expense/cubit/expense_form_cubit.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  final now = DateTime(2026, 10, 31, 12, 30);
  const categories = [CategoryResponse(id: 1, name: 'Mercado')];
  final original = ExpenseResponse(
    id: 9,
    amount: const Money(4590),
    paymentType: PaymentType.debit,
    description: 'Feira',
    location: 'Centro',
    paidAt: DateTime(2026, 10, 30, 8),
    categoryId: 1,
  );

  late MockExpenseRepository expenses;
  late MockCategoryRepository categoryRepository;

  setUpAll(registerFallbacks);

  setUp(() {
    expenses = MockExpenseRepository();
    categoryRepository = MockCategoryRepository();
    when(() => expenses.create(any())).thenAnswer((_) async => const ExpenseResponse(id: 1));
    when(() => expenses.update(any(), any())).thenAnswer((_) async => const ExpenseResponse(id: 9));
  });

  ExpenseFormCubit build({ExpenseResponse? editing}) => ExpenseFormCubit(
        expenses: expenses,
        categories: categoryRepository,
        availableCategories: categories,
        original: editing,
        now: () => now,
      );

  test('a new expense starts now, paid by Pix, and needs an amount to be saved', () {
    final state = build().state;

    expect(state.paidAt, now);
    expect(state.paymentType, PaymentType.pix);
    expect(state.canSave, isFalse);
    expect(state.isEditing, isFalse);
  });

  blocTest<ExpenseFormCubit, ExpenseFormState>(
    'creates with every field, blank text sent as null',
    build: build,
    act: (cubit) => cubit
      ..amountChanged(const Money(1250))
      ..paymentTypeChanged(PaymentType.credit)
      ..descriptionChanged('  Almoço ')
      ..locationChanged('   ')
      ..categoryChanged(1)
      ..save(),
    skip: 5,
    expect: () => [
      isA<ExpenseFormState>().having((s) => s.status, 'status', FormStatus.saving),
      isA<ExpenseFormState>().having((s) => s.status, 'status', FormStatus.saved),
    ],
    verify: (_) {
      final request = verify(() => expenses.create(captureAny())).captured.single as CreateExpenseRequest;
      expect(request.toJson(), {
        'amount': 12.5,
        'paymentType': 'CREDIT',
        'fees': null,
        'location': null,
        'description': 'Almoço',
        'paidAt': '2026-10-31T12:30:00',
        'categoryId': 1,
      });
    },
  );

  blocTest<ExpenseFormCubit, ExpenseFormState>(
    'editing sends only what changed, so linked fields stay untouched',
    build: () => build(editing: original),
    act: (cubit) => cubit
      ..descriptionChanged('')
      ..categoryChanged(null)
      ..locationChanged('Centro')
      ..save(),
    verify: (_) {
      final captured = verify(() => expenses.update(9, captureAny())).captured.single as UpdateExpenseRequest;
      expect(captured.toJson(), {'description': null, 'categoryId': null});
    },
  );

  blocTest<ExpenseFormCubit, ExpenseFormState>(
    'saving an untouched edit makes no call',
    build: () => build(editing: original),
    act: (cubit) => cubit.save(),
    expect: () => [isA<ExpenseFormState>().having((s) => s.status, 'status', FormStatus.saved)],
    verify: (_) => verifyNever(() => expenses.update(any(), any())),
  );

  blocTest<ExpenseFormCubit, ExpenseFormState>(
    'a rejected save keeps the draft and exposes the problem',
    build: () => build(editing: original),
    setUp: () => when(() => expenses.update(any(), any())).thenThrow(
        const ApiException(status: 409, code: ApiErrorCode.expenseLinkedToLoan, detail: 'edit through the loan')),
    act: (cubit) => cubit
      ..amountChanged(const Money(1))
      ..save(),
    skip: 2,
    expect: () => [
      isA<ExpenseFormState>()
          .having((s) => s.status, 'status', FormStatus.failure)
          .having((s) => s.error?.code, 'code', ApiErrorCode.expenseLinkedToLoan)
          .having((s) => s.amount, 'amount', const Money(1)),
    ],
  );

  blocTest<ExpenseFormCubit, ExpenseFormState>(
    'creates a category inline and selects it',
    build: build,
    setUp: () => when(() => categoryRepository.create('Farmácia'))
        .thenAnswer((_) async => const CategoryResponse(id: 2, name: 'Farmácia')),
    act: (cubit) => cubit.createCategory(' Farmácia '),
    expect: () => [
      isA<ExpenseFormState>()
          .having((s) => s.categories.map((c) => c.name), 'categories', ['Farmácia', 'Mercado'])
          .having((s) => s.categoryId, 'categoryId', 2),
    ],
  );

  test('answers arriving after the sheet closed are ignored', () async {
    final category = Completer<CategoryResponse>();
    final saved = Completer<ExpenseResponse>();
    when(() => categoryRepository.create(any())).thenAnswer((_) => category.future);
    when(() => expenses.create(any())).thenAnswer((_) => saved.future);
    final cubit = build()..amountChanged(const Money(100));
    final pending = [cubit.createCategory('Mercado'), cubit.save()];
    await cubit.close();
    category.complete(const CategoryResponse(id: 9, name: 'Mercado'));
    saved.complete(const ExpenseResponse(id: 1));

    await expectLater(Future.wait(pending), completes);
  });
}
