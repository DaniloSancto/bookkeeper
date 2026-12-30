import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/contract/patch.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/auth/data/dto/auth_dto.dart';
import 'package:bookkeeper/features/category/data/dto/category_dto.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:bookkeeper/features/loan/data/dto/loan_dto.dart';
import 'package:bookkeeper/features/statement/data/dto/statement_dto.dart';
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

  group('loan', () {
    test('LoanResponse reads every field', () {
      final loan = LoanResponse.fromJson({
        'id': 7,
        'lender': 'Banco X',
        'principal': 1000,
        'monthlyRate': 1.99,
        'installmentsCount': 2,
        'contractedOn': '2026-01-10',
        'incomeId': 50,
        'totalScheduled': 1101.4,
        'totalPaid': 540.1,
        'interestSaved': 10,
        'remainingBalance': 551.3,
        'installments': [
          {
            'number': 1,
            'dueOn': '2026-02-10',
            'scheduledAmount': 550.1,
            'paidAmount': 540.1,
            'paidAt': '2026-02-09T09:15:00',
            'interestSaved': 10,
            'expenseId': 101,
          },
          {
            'number': 2,
            'dueOn': '2026-03-10',
            'scheduledAmount': 551.3,
            'paidAmount': null,
            'paidAt': null,
            'interestSaved': null,
            'expenseId': null,
          },
        ],
      });

      expect(
          loan,
          LoanResponse(
            id: 7,
            lender: 'Banco X',
            principal: const Money(100000),
            monthlyRate: 1.99,
            installmentsCount: 2,
            contractedOn: DateTime(2026, 1, 10),
            incomeId: 50,
            totalScheduled: const Money(110140),
            totalPaid: const Money(54010),
            interestSaved: const Money(1000),
            remainingBalance: const Money(55130),
            installments: [
              LoanInstallmentResponse(
                number: 1,
                dueOn: DateTime(2026, 2, 10),
                scheduledAmount: const Money(55010),
                paidAmount: const Money(54010),
                paidAt: DateTime(2026, 2, 9, 9, 15),
                interestSaved: const Money(1000),
                expenseId: 101,
              ),
              LoanInstallmentResponse(
                  number: 2, dueOn: DateTime(2026, 3, 10), scheduledAmount: const Money(55130)),
            ],
          ));
      expect(loan.paidCount, 1);
      expect(loan.isSettled, isFalse);
      expect(loan.next?.number, 2);
      expect(loan.next?.isOverdue(DateTime(2026, 3, 10, 22)), isFalse);
      expect(loan.next?.isOverdue(DateTime(2026, 3, 11)), isTrue);
    });

    test('CreateLoanRequest writes the table, or asks for one', () {
      final request = CreateLoanRequest(
        lender: 'Banco X',
        principal: const Money(100000),
        monthlyRate: 1.99,
        contractedOn: DateTime(2026, 1, 10),
        installments: [InstallmentRequest(dueOn: DateTime(2026, 2, 10), amount: const Money(55010))],
      );

      expect(request.toJson(), {
        'lender': 'Banco X',
        'principal': 1000,
        'monthlyRate': 1.99,
        'installmentsCount': null,
        'contractedOn': '2026-01-10',
        'installments': [
          {'dueOn': '2026-02-10', 'amount': 550.1},
        ],
      });
      expect(const CreateLoanRequest(installmentsCount: 3).toJson()['installments'], isNull);
    });

    test('LoanPreviewResponse reads the generated table', () {
      final preview = LoanPreviewResponse.fromJson({
        'installments': [
          {'dueOn': '2026-02-10', 'amount': 550.1},
        ],
      });

      expect(preview.installments, [InstallmentRequest(dueOn: DateTime(2026, 2, 10), amount: const Money(55010))]);
    });

    test('installment payment and correction', () {
      final paidAt = DateTime(2026, 2, 9, 9, 15);

      expect(PayInstallmentRequest(amount: const Money(54010), paidAt: paidAt, paymentType: PaymentType.pix).toJson(),
          {'amount': 540.1, 'paidAt': '2026-02-09T09:15:00', 'paymentType': 'PIX'});
      expect(UpdateInstallmentRequest(paidAmount: const Patch.set(Money(100)), paidAt: Patch.set(paidAt)).toJson(),
          {'paidAmount': 1, 'paidAt': '2026-02-09T09:15:00'});
      expect(
          UpdateInstallmentRequest(
              dueOn: Patch.set(DateTime(2026, 2, 11)), scheduledAmount: const Patch.set(Money(200))).toJson(),
          {'dueOn': '2026-02-11', 'scheduledAmount': 2});
      expect(UpdateInstallmentRequest().isEmpty, isTrue);
    });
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

  group('statement', () {
    test('StatementPreviewResponse reads the preview and its lines', () {
      final preview = StatementPreviewResponse.fromJson({
        'bank': 'SANTANDER',
        'periodStart': '2026-09-01',
        'periodEnd': '2026-09-30',
        'reconciled': true,
        'statementIn': 3000.51,
        'statementOut': 1333.27,
        'parsedIn': 3000.51,
        'parsedOut': 1333.27,
        'lines': [
          {
            'fingerprint': 'f1',
            'date': '2026-08-31',
            'type': 'EXPENSE',
            'amount': 100.0,
            'description': 'POSTO FICTICIO',
            'counterparty': 'POSTO FICTICIO',
            'paymentType': 'DEBIT',
            'kind': 'REGULAR',
            'duplicate': false,
            'possibleDuplicate': true,
            'merchantKey': 'POSTO FICTICIO',
            'suggestedCategoryId': 3,
          },
          {
            'fingerprint': 'f2',
            'date': '2026-09-08',
            'type': 'INCOME',
            'amount': 500,
            'description': 'PIX RECEBIDO - Maria',
            'counterparty': null,
            'paymentType': null,
            'kind': 'OWN_TRANSFER',
            'duplicate': true,
          },
        ],
      });

      expect(preview.bank, Bank.santander);
      expect(preview.periodStart, DateTime(2026, 9, 1));
      expect(preview.periodEnd, DateTime(2026, 9, 30));
      expect(preview.reconciled, isTrue);
      expect(preview.statementIn, const Money(300051));
      expect(preview.parsedOut, const Money(133327));
      expect(preview.lines.first, StatementLineResponse(
        fingerprint: 'f1',
        date: DateTime(2026, 8, 31),
        type: StatementLineType.expense,
        amount: const Money(10000),
        description: 'POSTO FICTICIO',
        counterparty: 'POSTO FICTICIO',
        paymentType: PaymentType.debit,
        kind: StatementLineKind.regular,
        duplicate: false,
        possibleDuplicate: true,
        merchantKey: 'POSTO FICTICIO',
        suggestedCategoryId: 3,
      ));
      expect(preview.lines.last.type, StatementLineType.income);
      expect(preview.lines.last.kind, StatementLineKind.ownTransfer);
      expect(preview.lines.last.duplicate, isTrue);
    });

    test('StatementPreviewResponse tolerates totals the bank does not print', () {
      final preview = StatementPreviewResponse.fromJson({
        'bank': 'NUBANK',
        'periodStart': null,
        'periodEnd': null,
        'reconciled': false,
        'statementIn': null,
        'statementOut': null,
        'parsedIn': 0,
        'parsedOut': 0,
        'lines': <Object?>[],
      });

      expect(preview.bank, Bank.nubank);
      expect(preview.statementIn, isNull);
      expect(preview.lines, isEmpty);
    });

    test('ImportStatementRequest writes the confirmed lines', () {
      final request = ImportStatementRequest([
        ImportStatementLineRequest(
          fingerprint: 'f1',
          type: StatementLineType.expense,
          date: DateTime(2026, 8, 31),
          amount: const Money(10050),
          description: 'Posto',
          paymentType: PaymentType.debit,
          categoryId: 3,
          merchantKey: 'POSTO',
        ),
        ImportStatementLineRequest(
          fingerprint: 'f2',
          type: StatementLineType.income,
          date: DateTime(2026, 9, 8),
          amount: const Money(50000),
        ),
      ]);

      expect(request.toJson(), {
        'lines': [
          {
            'fingerprint': 'f1',
            'type': 'EXPENSE',
            'date': '2026-08-31',
            'amount': 100.5,
            'description': 'Posto',
            'paymentType': 'DEBIT',
            'categoryId': 3,
            'merchantKey': 'POSTO',
          },
          {
            'fingerprint': 'f2',
            'type': 'INCOME',
            'date': '2026-09-08',
            'amount': 500,
            'description': null,
            'paymentType': null,
            'categoryId': null,
            'merchantKey': null,
          },
        ],
      });
    });

    test('ImportStatementResponse reads the counts', () {
      expect(ImportStatementResponse.fromJson({'expensesCreated': 7, 'incomesCreated': 2}),
          const ImportStatementResponse(expensesCreated: 7, incomesCreated: 2));
    });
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
