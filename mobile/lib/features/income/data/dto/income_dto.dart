import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';
import '../../../../core/contract/json.dart';
import '../../../../core/contract/money.dart';
import '../../../../core/contract/patch.dart';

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

/// Mirrors `income.dto.CreateIncomeRequest`.
class CreateIncomeRequest implements RequestDto {
  const CreateIncomeRequest({this.amount, this.source, this.receivedOn, this.categoryId});

  final Money? amount;
  final String? source;
  final DateTime? receivedOn;
  final int? categoryId;

  @override
  JsonMap toJson() => {
        'amount': amount?.toJson(),
        'source': source,
        'receivedOn': receivedOn == null ? null : writeLocalDate(receivedOn!),
        'categoryId': categoryId,
      };
}

/// Mirrors `income.dto.UpdateIncomeRequest` (PATCH): untouched fields are
/// omitted, `Patch.set(null)` clears a field.
class UpdateIncomeRequest implements RequestDto {
  UpdateIncomeRequest({
    this.amount = const Patch.keep(),
    this.source = const Patch.keep(),
    this.receivedOn = const Patch.keep(),
    this.categoryId = const Patch.keep(),
  });

  final Patch<Money?> amount;
  final Patch<String?> source;
  final Patch<DateTime?> receivedOn;
  final Patch<int?> categoryId;

  bool get isEmpty => toJson().isEmpty;

  @override
  JsonMap toJson() {
    final json = <String, Object?>{};
    amount.writeTo(json, 'amount', (v) => v!.toJson());
    source.writeTo(json, 'source');
    receivedOn.writeTo(json, 'receivedOn', (v) => writeLocalDate(v!));
    categoryId.writeTo(json, 'categoryId');
    return json;
  }
}
