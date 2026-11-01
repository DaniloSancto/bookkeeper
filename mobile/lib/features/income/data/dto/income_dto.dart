import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';
import '../../../../core/contract/json.dart';
import '../../../../core/contract/money.dart';

/// Mirrors `income.dto.IncomeResponse`.
class IncomeResponse extends Equatable {
  const IncomeResponse({
    required this.id,
    this.amount,
    this.source,
    this.receivedOn,
    this.categoryId,
    this.loanId,
  });

  factory IncomeResponse.fromJson(JsonMap json) => IncomeResponse(
        id: (json['id'] as num).toInt(),
        amount: readMoney(json['amount']),
        source: json['source'] as String?,
        receivedOn: readLocalDate(json['receivedOn']),
        categoryId: (json['categoryId'] as num?)?.toInt(),
        loanId: (json['loanId'] as num?)?.toInt(),
      );

  final int id;
  final Money? amount;
  final String? source;
  final DateTime? receivedOn;
  final int? categoryId;

  /// Set when this is money received from a loan, which is not real income.
  final int? loanId;

  bool get isLoan => loanId != null;

  @override
  List<Object?> get props => [id, amount, source, receivedOn, categoryId, loanId];
}
