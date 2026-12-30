import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';
import '../../../../core/contract/json.dart';
import '../../../../core/contract/money.dart';
import '../../../expense/data/dto/expense_dto.dart';

/// Mirrors `statement.service.parser.Bank`.
enum Bank {
  nubank('NUBANK', 'Nubank'),
  santander('SANTANDER', 'Santander');

  const Bank(this.wire, this.label);

  final String wire;
  final String label;

  static Bank fromJson(Object? value) => Bank.values.firstWhere((bank) => bank.wire == value);
}

/// Mirrors `statement.service.parser.LineType`: money out becomes an expense, money in an income.
enum StatementLineType {
  expense('EXPENSE'),
  income('INCOME');

  const StatementLineType(this.wire);

  final String wire;

  static StatementLineType fromJson(Object? value) =>
      StatementLineType.values.firstWhere((type) => type.wire == value);
}

/// Mirrors `statement.service.parser.LineKind`. Only [regular] lines are real
/// spending/income; the others move money the user already owns, so importing
/// them would count it twice.
enum StatementLineKind {
  regular('REGULAR', null),
  ownTransfer('OWN_TRANSFER', 'Entre suas contas'),
  investment('INVESTMENT', 'Investimento'),
  cardBill('CARD_BILL', 'Pagamento de fatura');

  const StatementLineKind(this.wire, this.label);

  final String wire;

  /// Badge shown on the line; null for regular lines.
  final String? label;

  static StatementLineKind fromJson(Object? value) =>
      StatementLineKind.values.firstWhere((kind) => kind.wire == value);
}

/// Mirrors `statement.dto.StatementLineResponse`.
class StatementLineResponse extends Equatable {
  const StatementLineResponse({
    required this.fingerprint,
    required this.date,
    required this.type,
    required this.amount,
    this.description,
    this.counterparty,
    this.paymentType,
    required this.kind,
    required this.duplicate,
    this.possibleDuplicate = false,
    this.merchantKey,
    this.suggestedCategoryId,
  });

  factory StatementLineResponse.fromJson(JsonMap json) => StatementLineResponse(
        fingerprint: json['fingerprint'] as String,
        date: readLocalDate(json['date'])!,
        type: StatementLineType.fromJson(json['type']),
        amount: readMoney(json['amount'])!,
        description: json['description'] as String?,
        counterparty: json['counterparty'] as String?,
        paymentType: PaymentType.fromJson(json['paymentType']),
        kind: StatementLineKind.fromJson(json['kind']),
        duplicate: json['duplicate'] as bool,
        possibleDuplicate: json['possibleDuplicate'] as bool? ?? false,
        merchantKey: json['merchantKey'] as String?,
        suggestedCategoryId: (json['suggestedCategoryId'] as num?)?.toInt(),
      );

  /// Identifies the line across overlapping statements; sent back on import.
  final String fingerprint;
  final DateTime date;
  final StatementLineType type;

  /// Always positive; [type] carries the direction.
  final Money amount;
  final String? description;
  final String? counterparty;
  final PaymentType? paymentType;
  final StatementLineKind kind;

  /// Already imported, and its expense/income still exists.
  final bool duplicate;

  /// The user seems to have recorded it by hand: same amount, close date.
  final bool possibleDuplicate;

  /// Identifies the merchant for future suggestions; sent back on import.
  final String? merchantKey;

  /// The category the user last gave to this merchant.
  final int? suggestedCategoryId;

  @override
  List<Object?> get props =>
      [
        fingerprint, date, type, amount, description, counterparty, paymentType, kind, duplicate,
        possibleDuplicate, merchantKey, suggestedCategoryId,
      ];
}

/// Mirrors `statement.dto.StatementPreviewResponse`.
class StatementPreviewResponse extends Equatable {
  const StatementPreviewResponse({
    required this.bank,
    this.periodStart,
    this.periodEnd,
    required this.reconciled,
    this.statementIn,
    this.statementOut,
    required this.parsedIn,
    required this.parsedOut,
    required this.lines,
  });

  factory StatementPreviewResponse.fromJson(JsonMap json) => StatementPreviewResponse(
        bank: Bank.fromJson(json['bank']),
        periodStart: readLocalDate(json['periodStart']),
        periodEnd: readLocalDate(json['periodEnd']),
        reconciled: json['reconciled'] as bool,
        statementIn: readMoney(json['statementIn']),
        statementOut: readMoney(json['statementOut']),
        parsedIn: readMoney(json['parsedIn'])!,
        parsedOut: readMoney(json['parsedOut'])!,
        lines: [
          for (final line in json['lines'] as List) StatementLineResponse.fromJson(Map<String, Object?>.from(line as Map)),
        ],
      );

  final Bank bank;
  final DateTime? periodStart;
  final DateTime? periodEnd;

  /// The lines add up to the bank's own totals; false means something was missed or misread.
  final bool reconciled;
  final Money? statementIn;
  final Money? statementOut;
  final Money parsedIn;
  final Money parsedOut;
  final List<StatementLineResponse> lines;

  @override
  List<Object?> get props =>
      [bank, periodStart, periodEnd, reconciled, statementIn, statementOut, parsedIn, parsedOut, lines];
}

/// Mirrors `statement.dto.ImportStatementLineRequest`.
class ImportStatementLineRequest extends Equatable implements RequestDto {
  const ImportStatementLineRequest({
    required this.fingerprint,
    required this.type,
    required this.date,
    required this.amount,
    this.description,
    this.paymentType,
    this.categoryId,
    this.merchantKey,
  });

  final String fingerprint;
  final StatementLineType type;
  final DateTime date;
  final Money amount;
  final String? description;
  final PaymentType? paymentType;
  final int? categoryId;
  final String? merchantKey;

  @override
  JsonMap toJson() => {
        'fingerprint': fingerprint,
        'type': type.wire,
        'date': writeLocalDate(date),
        'amount': amount.toJson(),
        'description': description,
        'paymentType': paymentType?.wire,
        'categoryId': categoryId,
        'merchantKey': merchantKey,
      };

  @override
  List<Object?> get props => [fingerprint, type, date, amount, description, paymentType, categoryId, merchantKey];
}

/// Mirrors `statement.dto.ImportStatementRequest`.
class ImportStatementRequest extends Equatable implements RequestDto {
  const ImportStatementRequest(this.lines);

  final List<ImportStatementLineRequest> lines;

  @override
  JsonMap toJson() => {'lines': [for (final line in lines) line.toJson()]};

  @override
  List<Object?> get props => [lines];
}

/// Mirrors `statement.dto.ImportStatementResponse`.
class ImportStatementResponse extends Equatable {
  const ImportStatementResponse({required this.expensesCreated, required this.incomesCreated});

  factory ImportStatementResponse.fromJson(JsonMap json) => ImportStatementResponse(
        expensesCreated: (json['expensesCreated'] as num).toInt(),
        incomesCreated: (json['incomesCreated'] as num).toInt(),
      );

  final int expensesCreated;
  final int incomesCreated;

  @override
  List<Object?> get props => [expensesCreated, incomesCreated];
}
