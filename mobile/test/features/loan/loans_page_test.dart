import 'package:bookkeeper/app/theme.dart';
import 'package:bookkeeper/core/contract/money.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/auth/cubit/auth_cubit.dart';
import 'package:bookkeeper/features/loan/cubit/loans_cubit.dart';
import 'package:bookkeeper/features/loan/data/dto/loan_dto.dart';
import 'package:bookkeeper/features/loan/data/loan_repository.dart';
import 'package:bookkeeper/features/loan/view/loans_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/loans.dart';
import '../../support/mocks.dart';

void main() {
  late MockLoanRepository loans;
  late MockAuthRepository auth;

  setUpAll(() async {
    registerFallbacks();
    await initializeDateFormatting('pt_BR');
  });

  setUp(() {
    loans = MockLoanRepository();
    auth = MockAuthRepository();
    when(() => loans.findAll()).thenAnswer((_) async => [sampleLoan()]);
    when(() => loans.findById(7)).thenAnswer((_) async => sampleLoan());
    when(() => auth.sessionExpired).thenAnswer((_) => const Stream.empty());
  });

  Future<void> open(WidgetTester tester, {double textScale = 1}) async {
    tester.view.physicalSize = const Size(1080, 2340);
    tester.view.devicePixelRatio = 3;
    tester.platformDispatcher.textScaleFactorTestValue = textScale;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await tester.pumpWidget(RepositoryProvider<LoanRepository>.value(
      value: loans,
      child: MultiBlocProvider(
        providers: [
          BlocProvider(create: (_) => AuthCubit(auth)),
          BlocProvider(create: (_) => LoansCubit(loans)..load()),
        ],
        child: MaterialApp(
          theme: AppTheme.light,
          locale: const Locale('pt', 'BR'),
          supportedLocales: const [Locale('pt', 'BR')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: const LoansPage(),
        ),
      ),
    ));
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    // Lists only build the rows near the screen.
    if (finder.evaluate().isEmpty) {
      await tester.scrollUntilVisible(finder, 200, scrollable: find.byType(Scrollable).last);
    }
    await tester.ensureVisible(finder);
    await tester.pumpAndSettle();
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  Finder field(String label) => find.widgetWithText(TextField, label);

  testWidgets('shows what is still owed and what was saved', (tester) async {
    await open(tester);

    expect(find.text('Banco X'), findsOneWidget);
    expect(find.text('1 de 3 pagas'), findsOneWidget);
    expect(find.text(const Money(80000).format()), findsWidgets);
    expect(find.textContaining('${const Money(2000).format()} de juros economizados'), findsOneWidget);
  });

  testWidgets('explains the screen when there is no loan', (tester) async {
    when(() => loans.findAll()).thenAnswer((_) async => []);
    await open(tester);

    expect(find.text('Nenhum empréstimo'), findsOneWidget);
  });

  testWidgets('pays an installment early and reloads the totals', (tester) async {
    when(() => loans.pay(any(), any(), any())).thenAnswer((_) async => sampleLoan(paid: 2).installments[1]);
    await open(tester);
    await tap(tester, find.text('Banco X'));
    when(() => loans.findById(7)).thenAnswer((_) async => sampleLoan(paid: 2));

    await tap(tester, find.text('Parcela 2'));
    await tester.enterText(field('Valor pago'), '37550');
    await tester.pump();
    expect(find.text('${const Money(2450).format()} de juros economizados'), findsOneWidget);
    await tap(tester, find.text('Pix'));
    await tap(tester, find.text('Registrar pagamento'));

    final request = verify(() => loans.pay(7, 2, captureAny())).captured.single as PayInstallmentRequest;
    expect(request.toJson(), containsPair('amount', 375.5));
    expect(request.toJson(), containsPair('paymentType', 'PIX'));
    expect(find.text('2 de 3 pagas'), findsOneWidget);
  });

  testWidgets('undoes a payment after a confirmation', (tester) async {
    when(() => loans.undoPayment(7, 1)).thenAnswer((_) async {});
    await open(tester);
    await tap(tester, find.text('Banco X'));
    await tap(tester, find.text('Parcela 1'));
    await tap(tester, find.text('Desfazer pagamento'));
    expect(find.textContaining('gasto'), findsWidgets);
    verifyNever(() => loans.undoPayment(any(), any()));

    await tap(tester, find.widgetWithText(FilledButton, 'Desfazer'));
    verify(() => loans.undoPayment(7, 1)).called(1);
  });

  testWidgets("corrects a row of the bank's table", (tester) async {
    when(() => loans.updateInstallment(any(), any(), any())).thenAnswer((_) async => sampleLoan().installments[1]);
    await open(tester);
    await tap(tester, find.text('Banco X'));
    await tap(tester, find.text('Parcela 2'));
    await tap(tester, find.text('Corrigir valor ou vencimento'));
    await tester.enterText(field('Valor da parcela'), '40150');
    await tester.pump();
    await tap(tester, find.text('Salvar alterações'));

    final request =
        verify(() => loans.updateInstallment(7, 2, captureAny())).captured.single as UpdateInstallmentRequest;
    expect(request.toJson(), {'scheduledAmount': 401.5});
  });

  testWidgets('deleting names the payments that go with the loan', (tester) async {
    when(() => loans.delete(7)).thenThrow(const ApiException(
        status: 409, code: ApiErrorCode.loanHasPaidInstallments, properties: {'loanId': 7, 'paidInstallments': [1]}));
    when(() => loans.delete(7, cascade: true)).thenAnswer((_) async {});
    await open(tester);
    await tap(tester, find.text('Banco X'));
    await tap(tester, find.byTooltip('Excluir empréstimo'));
    await tap(tester, find.widgetWithText(FilledButton, 'Excluir'));
    expect(find.textContaining('parcela 1'), findsOneWidget);
    when(() => loans.findAll()).thenAnswer((_) async => []);
    await tap(tester, find.text('Excluir tudo'));

    verify(() => loans.delete(7, cascade: true)).called(1);
    expect(find.text('Nenhum empréstimo'), findsOneWidget);
    expect(find.text('Empréstimo excluído'), findsOneWidget);
  });

  testWidgets('creates a loan, correcting the last installment', (tester) async {
    when(() => loans.create(any())).thenAnswer((_) async => sampleLoan());
    await open(tester);
    await tap(tester, find.text('Novo empréstimo'));
    await tester.enterText(field('Valor recebido'), '100000');
    await tester.enterText(field('Banco ou credor'), 'Banco X');
    await tester.enterText(field('Parcelas'), '3');
    await tester.enterText(field('Valor da parcela'), '40000');
    await tester.pump();
    await tap(tester, find.text('Conferir parcelas'));

    expect(find.text(const Money(120000).format()), findsOneWidget);
    await tap(tester, find.text('Parcela 3'));
    expect(find.textContaining('seguintes'), findsNothing);
    await tester.enterText(field('Valor da parcela'), '39990');
    await tap(tester, find.text('Aplicar'));

    // The correction would be lost, so going back asks first.
    await tap(tester, find.byType(BackButton));
    expect(find.text('Descartar as correções?'), findsOneWidget);
    await tap(tester, find.text('Continuar aqui'));

    await tap(tester, find.text('Criar empréstimo'));
    final request = verify(() => loans.create(captureAny())).captured.single as CreateLoanRequest;
    expect(request.lender, 'Banco X');
    expect([for (final i in request.installments!) i.amount.cents], [40000, 40000, 39990]);
    expect(find.byType(LoansPage), findsOneWidget);
    verify(() => loans.findAll()).called(2);
  });

  testWidgets('fits a small phone with large text', (tester) async {
    await open(tester, textScale: 1.5);
    await tap(tester, find.text('Banco X'));
    await tap(tester, find.text('Parcela 2'));

    expect(tester.takeException(), isNull);
  });
}
