import 'package:dio/dio.dart';
import 'package:bookkeeper/core/contract/contract.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/contract/patch.dart';
import 'package:bookkeeper/core/network/api_client.dart';
import 'package:bookkeeper/core/network/token_storage.dart';
import 'package:bookkeeper/core/period/year_month.dart';
import 'package:bookkeeper/features/auth/data/auth_repository.dart';
import 'package:bookkeeper/features/expense/data/dto/expense_dto.dart';
import 'package:bookkeeper/features/expense/data/expense_repository.dart';
import 'package:bookkeeper/features/income/data/dto/income_dto.dart';
import 'package:bookkeeper/features/income/data/income_repository.dart';
import 'package:bookkeeper/features/loan/data/dto/loan_dto.dart';
import 'package:bookkeeper/features/loan/data/loan_repository.dart';
import 'package:bookkeeper/features/statement/data/dto/statement_dto.dart';
import 'package:bookkeeper/features/statement/data/statement_repository.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/fake_adapter.dart';

void main() {
  late FakeAdapter adapter;
  late InMemoryTokenStorage tokens;
  late ApiClient client;

  setUp(() {
    adapter = FakeAdapter();
    tokens = InMemoryTokenStorage(const AuthTokens(accessToken: 'a', refreshToken: 'r'));
    client = ApiClient(baseUrl: 'http://api.test', tokens: tokens, adapter: adapter);
  });

  group('ApiLoanRepository', () {
    const installment = {'number': 2, 'dueOn': '2026-03-10', 'scheduledAmount': 400};

    test('pays, corrects and reopens an installment by its number', () async {
      final loans = ApiLoanRepository(client);
      adapter.handler = (options) => options.method == 'DELETE' ? json(null, 204) : json(installment, 200);

      await loans.pay(7, 2, PayInstallmentRequest(amount: const Money(38000), paidAt: DateTime(2026, 3, 9)));
      await loans.updateInstallment(7, 2, UpdateInstallmentRequest(scheduledAmount: const Patch.set(Money(40000))));
      await loans.undoPayment(7, 2);

      expect([for (final r in adapter.requests) '${r.method} ${r.uri.path}'], [
        'POST /loans/7/installments/2/payment',
        'PATCH /loans/7/installments/2',
        'DELETE /loans/7/installments/2/payment',
      ]);
    });

    test('previews the table without creating the loan', () async {
      adapter.handler = (_) => json({'installments': []}, 200);

      await ApiLoanRepository(client).preview(const CreateLoanRequest(installmentsCount: 3));

      expect(adapter.requests.single.method, 'POST');
      expect(adapter.requests.single.uri.path, '/loans/preview');
    });

    test('delete carries the cascade confirmation', () async {
      adapter.handler = (_) => json(null, 204);

      await ApiLoanRepository(client).delete(7, cascade: true);

      expect(adapter.requests.single.uri.toString(), 'http://api.test/loans/7?cascade=true');
    });
  });

  group('ApiExpenseRepository', () {
    test('lists a period through the from/to filter', () async {
      adapter.handler = (_) => json([
            {'id': 1, 'amount': 10, 'paidAt': '2026-09-03T10:00:00'},
          ], 200);

      final expenses = await ApiExpenseRepository(client).findByPeriod(const YearMonth(2026, 9), const YearMonth(2026, 10));

      expect(expenses.single.amount, const Money(1000));
      expect(adapter.requests.single.uri.path, '/expenses');
      expect(adapter.requests.single.uri.queryParameters, {'from': '2026-09-01', 'to': '2026-10-31'});
    });

    test('patches only the sent fields', () async {
      adapter.handler = (_) => json({'id': 5}, 200);

      await ApiExpenseRepository(client).update(5, UpdateExpenseRequest(description: const Patch.set('Café')));

      expect(adapter.requests.single.method, 'PATCH');
      expect(adapter.requests.single.uri.path, '/expenses/5');
      expect(adapter.requests.single.data, {'description': 'Café'});
    });

    test('delete carries the cascade confirmation', () async {
      adapter.handler = (_) => json(null, 204);

      await ApiExpenseRepository(client).delete(5, cascade: true);

      expect(adapter.requests.single.method, 'DELETE');
      expect(adapter.requests.single.uri.queryParameters, {'cascade': 'true'});
    });
  });

  test('ApiIncomeRepository lists a period', () async {
    adapter.handler = (_) => json([
          {'id': 1, 'amount': 100, 'receivedOn': '2026-10-05', 'loanId': null},
        ], 200);

    final incomes = await ApiIncomeRepository(client).findByPeriod(const YearMonth(2026, 10), const YearMonth(2026, 10));

    expect(incomes.single.receivedOn, DateTime(2026, 10, 5));
    expect(adapter.requests.single.uri.queryParameters, {'from': '2026-10-01', 'to': '2026-10-31'});
  });

  test('ApiIncomeRepository creates, patches and deletes', () async {
    adapter.handler = (options) => options.method == 'DELETE' ? json(null, 204) : json({'id': 5}, 200);
    final repository = ApiIncomeRepository(client);

    await repository.create(CreateIncomeRequest(amount: const Money(100), receivedOn: DateTime(2026, 9, 1)));
    await repository.update(5, UpdateIncomeRequest(categoryId: const Patch.set(null)));
    await repository.delete(5);
    await repository.delete(5, cascade: true);

    expect(adapter.requests.map((r) => '${r.method} ${r.uri.path}'),
        ['POST /incomes', 'PATCH /incomes/5', 'DELETE /incomes/5', 'DELETE /incomes/5']);
    expect(adapter.requests[0].data, {'amount': 1, 'source': null, 'receivedOn': '2026-09-01', 'categoryId': null});
    expect(adapter.requests[1].data, {'categoryId': null});
    expect(adapter.requests[2].uri.queryParameters, isEmpty);
    expect(adapter.requests[3].uri.queryParameters, {'cascade': 'true'});
  });

  group('ApiAuthRepository', () {
    test('login stores the issued pair without sending a stale bearer', () async {
      adapter.handler = (_) => json({'accessToken': 'new-a', 'refreshToken': 'new-r', 'tokenType': 'Bearer', 'expiresIn': 900}, 200);

      await ApiAuthRepository(client, tokens).login(email: 'a@b.c', password: 'x');

      expect(adapter.requests.single.uri.path, '/auth/login');
      expect(adapter.requests.single.headers.containsKey('Authorization'), isFalse);
      expect(await tokens.read(), const AuthTokens(accessToken: 'new-a', refreshToken: 'new-r'));
    });

    test('logout revokes the refresh token and forgets the session even if the call fails', () async {
      adapter.handler = (_) => json(null, 500);

      await ApiAuthRepository(client, tokens).logout();

      expect(adapter.requests.single.uri.path, '/auth/logout');
      expect(adapter.requests.single.data, {'refreshToken': 'r'});
      expect(await tokens.read(), isNull);
    });
  });

  group('ApiStatementRepository', () {
    test('previews a PDF as multipart with its password', () async {
      adapter.handler = (_) => json({
            'bank': 'NUBANK',
            'reconciled': true,
            'parsedIn': 0,
            'parsedOut': 0,
            'lines': <Object?>[],
          }, 200);

      final preview = await ApiStatementRepository(client)
          .preview(const UploadFile(bytes: [1, 2, 3], filename: 'extrato.pdf'), password: '12345');

      expect(preview.bank, Bank.nubank);
      final request = adapter.requests.single;
      expect(request.uri.path, '/statements/preview');
      final form = request.data as FormData;
      expect(form.fields.map((f) => '${f.key}=${f.value}'), ['password=12345']);
      expect(form.files.single.value.filename, 'extrato.pdf');
    });

    test('imports the confirmed lines', () async {
      adapter.handler = (_) => json({'expensesCreated': 1, 'incomesCreated': 0}, 200);
      final line = ImportStatementLineRequest(
          fingerprint: 'f', type: StatementLineType.expense, date: DateTime(2026, 9, 1), amount: const Money(500));

      final result = await ApiStatementRepository(client).importLines(ImportStatementRequest([line]));

      expect(result, const ImportStatementResponse(expensesCreated: 1, incomesCreated: 0));
      expect(adapter.requests.single.method, 'POST');
      expect(adapter.requests.single.uri.path, '/statements/import');
      expect(adapter.requests.single.data, {
        'lines': [line.toJson()],
      });
    });
  });
}
