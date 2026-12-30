import '../../../core/network/api_client.dart';
import 'dto/loan_dto.dart';

abstract interface class LoanRepository {
  Future<List<LoanResponse>> findAll();

  Future<LoanResponse> findById(int id);

  /// The Price table the backend would generate for [request]; saves nothing.
  Future<LoanPreviewResponse> preview(CreateLoanRequest request);

  /// Also records the received money as an income.
  Future<LoanResponse> create(CreateLoanRequest request);

  /// Without [cascade], fails with a cascade conflict when there are paid
  /// installments: their expenses go with the loan.
  Future<void> delete(int id, {bool cascade = false});

  /// Also records the expense.
  Future<LoanInstallmentResponse> pay(int loanId, int number, PayInstallmentRequest request);

  /// Changes to the payment are mirrored on its expense.
  Future<LoanInstallmentResponse> updateInstallment(int loanId, int number, UpdateInstallmentRequest request);

  /// Reopens the installment and removes its expense.
  Future<void> undoPayment(int loanId, int number);
}

class ApiLoanRepository implements LoanRepository {
  ApiLoanRepository(this._client);

  final ApiClient _client;

  @override
  Future<List<LoanResponse>> findAll() => _client.getList('/loans', decode: LoanResponse.fromJson);

  @override
  Future<LoanResponse> findById(int id) => _client.get('/loans/$id', decode: LoanResponse.fromJson);

  @override
  Future<LoanPreviewResponse> preview(CreateLoanRequest request) =>
      _client.post('/loans/preview', request, decode: LoanPreviewResponse.fromJson);

  @override
  Future<LoanResponse> create(CreateLoanRequest request) =>
      _client.post('/loans', request, decode: LoanResponse.fromJson);

  @override
  Future<void> delete(int id, {bool cascade = false}) =>
      _client.delete('/loans/$id', query: cascade ? {'cascade': 'true'} : null);

  @override
  Future<LoanInstallmentResponse> pay(int loanId, int number, PayInstallmentRequest request) =>
      _client.post('/loans/$loanId/installments/$number/payment', request, decode: LoanInstallmentResponse.fromJson);

  @override
  Future<LoanInstallmentResponse> updateInstallment(int loanId, int number, UpdateInstallmentRequest request) =>
      _client.patch('/loans/$loanId/installments/$number', request, decode: LoanInstallmentResponse.fromJson);

  @override
  Future<void> undoPayment(int loanId, int number) => _client.delete('/loans/$loanId/installments/$number/payment');
}
