import '../../../core/contract/contract.dart';
import '../../../core/network/api_client.dart';
import 'dto/statement_dto.dart';

abstract interface class StatementRepository {
  /// Reads a statement PDF without saving anything. Fails with
  /// `STATEMENT_PASSWORD_REQUIRED` / `STATEMENT_PASSWORD_INVALID` when the PDF
  /// is protected and [password] is missing / wrong.
  Future<StatementPreviewResponse> preview(UploadFile pdf, {String? password});

  /// Creates the confirmed lines as expenses/incomes, all or nothing.
  Future<ImportStatementResponse> importLines(ImportStatementRequest request);
}

class ApiStatementRepository implements StatementRepository {
  ApiStatementRepository(this._client);

  final ApiClient _client;

  @override
  Future<StatementPreviewResponse> preview(UploadFile pdf, {String? password}) => _client.upload(
        '/statements/preview',
        file: pdf,
        fields: {'password': password},
        decode: StatementPreviewResponse.fromJson,
      );

  @override
  Future<ImportStatementResponse> importLines(ImportStatementRequest request) =>
      _client.post('/statements/import', request, decode: ImportStatementResponse.fromJson);
}
