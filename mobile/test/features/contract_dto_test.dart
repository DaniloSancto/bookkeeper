import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/contract/patch.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/auth/data/dto/auth_dto.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:flutter_test/flutter_test.dart';

/// Each DTO mirrors a backend record. These tests pin the JSON shape, so a
/// rename on either side shows up here first.
void main() {
  group('expense', () {
    test('ExpenseResponse reads every field', () {
      final expense = ExpenseResponse.fromJson({
        'id': 10,
        'amount': 150.75,
        'paymentType': 'PIX',
        'fees': 2.5,
        'location': 'Supermercado Central',
        'description': 'Compras do mês',
        'paidAt': '2026-10-12T14:35:20',
        'categoryId': 3,
      });

      expect(expense.id, 10);
      expect(expense.amount, const Money(15075));
      expect(expense.paymentType, PaymentType.pix);
      expect(expense.fees, const Money(250));
      expect(expense.location, 'Supermercado Central');
      expect(expense.description, 'Compras do mês');
      expect(expense.paidAt, DateTime(2026, 10, 12, 14, 35, 20));
      expect(expense.categoryId, 3);
    });

    test('ExpenseResponse tolerates an incomplete expense', () {
      final expense = ExpenseResponse.fromJson({
        'id': 1,
        'amount': null,
        'paymentType': null,
        'fees': null,
        'location': null,
        'description': null,
        'paidAt': null,
        'categoryId': null,
      });

      expect(expense.amount, isNull);
      expect(expense.paymentType, isNull);
      expect(expense.paidAt, isNull);
    });

    test('CreateExpenseRequest writes the backend field names', () {
      final request = CreateExpenseRequest(
        amount: const Money(1250),
        paymentType: PaymentType.credit,
        paidAt: DateTime(2026, 10, 31, 23, 30),
        categoryId: 4,
      );

      expect(request.toJson(), {
        'amount': 12.5,
        'paymentType': 'CREDIT',
        'fees': null,
        'location': null,
        'description': null,
        'paidAt': '2026-10-31T23:30:00',
        'categoryId': 4,
      });
    });

    test('UpdateExpenseRequest only sends touched fields, explicit null clears', () {
      final request = UpdateExpenseRequest(
        description: const Patch.set(null),
        categoryId: const Patch.set(7),
        amount: const Patch.set(Money(990)),
      );

      expect(request.toJson(), {'amount': 9.9, 'description': null, 'categoryId': 7});
      expect(UpdateExpenseRequest().isEmpty, isTrue);
    });
  });

  test('IncomeResponse reads every field', () {
    final income = IncomeResponse.fromJson({
      'id': 2,
      'amount': 5400,
      'source': 'Empresa X',
      'receivedOn': '2026-10-05',
      'categoryId': null,
      'loanId': 9,
    });

    expect(income.amount, const Money(540000));
    expect(income.receivedOn, DateTime(2026, 10, 5));
    expect(income.isLoan, isTrue);
  });

  test('category request and response', () {
    expect(const CategoryRequest('Mercado').toJson(), {'name': 'Mercado'});
    expect(CategoryResponse.fromJson({'id': 1, 'name': 'Mercado'}), const CategoryResponse(id: 1, name: 'Mercado'));
  });

  test('auth requests and token response', () {
    expect(const LoginRequest(email: 'a@b.c', password: 'x').toJson(), {'email': 'a@b.c', 'password': 'x'});
    expect(const RefreshTokenRequest('r').toJson(), {'refreshToken': 'r'});
    expect(const CreateUserRequest(name: 'A', email: 'a@b.c', password: 'x').toJson(),
        {'name': 'A', 'email': 'a@b.c', 'password': 'x'});

    final tokens = TokenResponse.fromJson({
      'accessToken': 'a',
      'refreshToken': 'r',
      'tokenType': 'Bearer',
      'expiresIn': 900,
    });
    expect(tokens.expiresIn, const Duration(seconds: 900));
  });

  group('YearMonth', () {
    test('is a closed range of calendar days for the period filter', () {
      expect(const YearMonth(2026, 2).toQuery(), {'from': '2026-02-01', 'to': '2026-02-28'});
      expect(const YearMonth(2028, 2).lastDay, DateTime(2028, 2, 29));
    });

    test('navigates across years', () {
      expect(const YearMonth(2026, 1).previous, const YearMonth(2025, 12));
      expect(const YearMonth(2026, 12).next, const YearMonth(2027, 1));
      expect(const YearMonth(2026, 3).minus(5), const YearMonth(2025, 10));
    });

    test('knows which dates it contains', () {
      expect(const YearMonth(2026, 10).contains(DateTime(2026, 10, 31, 23, 59)), isTrue);
      expect(const YearMonth(2026, 10).contains(DateTime(2026, 11, 1)), isFalse);
    });
  });
}
