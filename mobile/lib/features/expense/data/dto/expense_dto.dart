import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';
import '../../../../core/contract/json.dart';
import '../../../../core/contract/money.dart';
import '../../../../core/contract/patch.dart';

/// Mirrors `expense.entity.PaymentType`.
enum PaymentType {
  debit('DEBIT', 'Débito'),
  credit('CREDIT', 'Crédito'),
  pix('PIX', 'Pix');

  const PaymentType(this.wire, this.label);

  final String wire;
  final String label;

  static PaymentType? fromJson(Object? value) =>
      value == null ? null : PaymentType.values.firstWhere((type) => type.wire == value);
}

/// Mirrors `expense.dto.ExpenseResponse`. Every field but `id` may be null:
/// the backend accepts incomplete expenses to be filled in later.
class ExpenseResponse extends Equatable {
  const ExpenseResponse({
    required this.id,
    this.amount,
    this.paymentType,
    this.fees,
    this.location,
    this.description,
    this.paidAt,
    this.categoryId,
  });

  factory ExpenseResponse.fromJson(JsonMap json) => ExpenseResponse(
        id: (json['id'] as num).toInt(),
        amount: readMoney(json['amount']),
        paymentType: PaymentType.fromJson(json['paymentType']),
        fees: readMoney(json['fees']),
        location: json['location'] as String?,
        description: json['description'] as String?,
        paidAt: readLocalDateTime(json['paidAt']),
        categoryId: (json['categoryId'] as num?)?.toInt(),
      );

  final int id;
  final Money? amount;
  final PaymentType? paymentType;
  final Money? fees;
  final String? location;
  final String? description;
  final DateTime? paidAt;
  final int? categoryId;

  @override
  List<Object?> get props => [id, amount, paymentType, fees, location, description, paidAt, categoryId];
}

/// Mirrors `expense.dto.CreateExpenseRequest`.
class CreateExpenseRequest implements RequestDto {
  const CreateExpenseRequest({
    this.amount,
    this.paymentType,
    this.fees,
    this.location,
    this.description,
    this.paidAt,
    this.categoryId,
  });

  final Money? amount;
  final PaymentType? paymentType;
  final Money? fees;
  final String? location;
  final String? description;
  final DateTime? paidAt;
  final int? categoryId;

  @override
  JsonMap toJson() => {
        'amount': amount?.toJson(),
        'paymentType': paymentType?.wire,
        'fees': fees?.toJson(),
        'location': location,
        'description': description,
        'paidAt': paidAt == null ? null : writeLocalDateTime(paidAt!),
        'categoryId': categoryId,
      };
}

/// Mirrors `expense.dto.UpdateExpenseRequest` (PATCH): untouched fields are
/// omitted, `Patch.set(null)` clears a field.
class UpdateExpenseRequest implements RequestDto {
  UpdateExpenseRequest({
    this.amount = const Patch.keep(),
    this.paymentType = const Patch.keep(),
    this.fees = const Patch.keep(),
    this.location = const Patch.keep(),
    this.description = const Patch.keep(),
    this.paidAt = const Patch.keep(),
    this.categoryId = const Patch.keep(),
  });

  final Patch<Money?> amount;
  final Patch<PaymentType?> paymentType;
  final Patch<Money?> fees;
  final Patch<String?> location;
  final Patch<String?> description;
  final Patch<DateTime?> paidAt;
  final Patch<int?> categoryId;

  bool get isEmpty => toJson().isEmpty;

  @override
  JsonMap toJson() {
    final json = <String, Object?>{};
    amount.writeTo(json, 'amount', (v) => v!.toJson());
    paymentType.writeTo(json, 'paymentType', (v) => v!.wire);
    fees.writeTo(json, 'fees', (v) => v!.toJson());
    location.writeTo(json, 'location');
    description.writeTo(json, 'description');
    paidAt.writeTo(json, 'paidAt', (v) => writeLocalDateTime(v!));
    categoryId.writeTo(json, 'categoryId');
    return json;
  }
}
