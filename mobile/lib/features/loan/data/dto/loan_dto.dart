import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';
import '../../../../core/contract/json.dart';
import '../../../../core/contract/money.dart';
import '../../../../core/contract/patch.dart';
import '../../../expense/data/dto/expense_dto.dart';

/// Mirrors `loan.dto.LoanResponse`. Totals come from the backend, which only
/// sums recorded values.
class LoanResponse extends Equatable {
  const LoanResponse({
    required this.id,
    this.lender,
    required this.principal,
    this.monthlyRate,
    required this.installmentsCount,
    required this.contractedOn,
    this.incomeId,
    required this.totalScheduled,
    required this.totalPaid,
    required this.interestSaved,
    required this.remainingBalance,
    required this.installments,
  });

  factory LoanResponse.fromJson(JsonMap json) => LoanResponse(
        id: (json['id'] as num).toInt(),
        lender: json['lender'] as String?,
        principal: readMoney(json['principal'])!,
        monthlyRate: json['monthlyRate'] as num?,
        installmentsCount: (json['installmentsCount'] as num).toInt(),
        contractedOn: readLocalDate(json['contractedOn'])!,
        incomeId: (json['incomeId'] as num?)?.toInt(),
        totalScheduled: readMoney(json['totalScheduled'])!,
        totalPaid: readMoney(json['totalPaid'])!,
        interestSaved: readMoney(json['interestSaved'])!,
        remainingBalance: readMoney(json['remainingBalance'])!,
        installments: [
          for (final item in json['installments'] as List)
            LoanInstallmentResponse.fromJson(Map<String, Object?>.from(item as Map)),
        ],
      );

  final int id;
  final String? lender;

  /// The money received.
  final Money principal;

  /// As a percentage: 1.99 means 1,99% a.m.
  final num? monthlyRate;
  final int installmentsCount;
  final DateTime contractedOn;
  final int? incomeId;
  final Money totalScheduled;
  final Money totalPaid;

  /// Scheduled − paid over the paid installments; negative when late fees cost more.
  final Money interestSaved;

  /// Scheduled amount of the unpaid installments.
  final Money remainingBalance;
  final List<LoanInstallmentResponse> installments;

  int get paidCount => installments.where((i) => i.isPaid).length;

  bool get isSettled => next == null;

  /// The first unpaid installment.
  LoanInstallmentResponse? get next => installments.where((i) => !i.isPaid).firstOrNull;

  @override
  List<Object?> get props => [
        id, lender, principal, monthlyRate, installmentsCount, contractedOn, incomeId, totalScheduled, totalPaid,
        interestSaved, remainingBalance, installments,
      ];
}

/// Mirrors `loan.dto.LoanInstallmentResponse`.
class LoanInstallmentResponse extends Equatable {
  const LoanInstallmentResponse({
    required this.number,
    required this.dueOn,
    required this.scheduledAmount,
    this.paidAmount,
    this.paidAt,
    this.interestSaved,
    this.expenseId,
  });

  factory LoanInstallmentResponse.fromJson(JsonMap json) => LoanInstallmentResponse(
        number: (json['number'] as num).toInt(),
        dueOn: readLocalDate(json['dueOn'])!,
        scheduledAmount: readMoney(json['scheduledAmount'])!,
        paidAmount: readMoney(json['paidAmount']),
        paidAt: readLocalDateTime(json['paidAt']),
        interestSaved: readMoney(json['interestSaved']),
        expenseId: (json['expenseId'] as num?)?.toInt(),
      );

  final int number;
  final DateTime dueOn;

  /// What the bank's table says.
  final Money scheduledAmount;

  /// What was really paid; null while unpaid, like the fields below.
  final Money? paidAmount;
  final DateTime? paidAt;
  final Money? interestSaved;
  final int? expenseId;

  bool get isPaid => paidAt != null;

  /// Still on time on the due date itself.
  bool isOverdue(DateTime now) => !isPaid && dueOn.isBefore(DateTime(now.year, now.month, now.day));

  @override
  List<Object?> get props => [number, dueOn, scheduledAmount, paidAmount, paidAt, interestSaved, expenseId];
}

/// Mirrors `loan.dto.InstallmentRequest`, a row of the bank's table.
class InstallmentRequest extends Equatable implements RequestDto {
  const InstallmentRequest({required this.dueOn, required this.amount});

  factory InstallmentRequest.fromJson(JsonMap json) =>
      InstallmentRequest(dueOn: readLocalDate(json['dueOn'])!, amount: readMoney(json['amount'])!);

  final DateTime dueOn;
  final Money amount;

  @override
  JsonMap toJson() => {'dueOn': writeLocalDate(dueOn), 'amount': amount.toJson()};

  @override
  List<Object?> get props => [dueOn, amount];
}

/// Mirrors `loan.dto.CreateLoanRequest`. Without [installments] the backend
/// generates a Price table from [monthlyRate] and [installmentsCount].
class CreateLoanRequest implements RequestDto {
  const CreateLoanRequest({
    this.lender,
    this.principal,
    this.monthlyRate,
    this.installmentsCount,
    this.contractedOn,
    this.installments,
  });

  final String? lender;
  final Money? principal;
  final num? monthlyRate;
  final int? installmentsCount;
  final DateTime? contractedOn;
  final List<InstallmentRequest>? installments;

  @override
  JsonMap toJson() => {
        'lender': lender,
        'principal': principal?.toJson(),
        'monthlyRate': monthlyRate,
        'installmentsCount': installmentsCount,
        'contractedOn': contractedOn == null ? null : writeLocalDate(contractedOn!),
        'installments': installments?.map((i) => i.toJson()).toList(),
      };
}

/// Mirrors `loan.dto.LoanPreviewResponse`.
class LoanPreviewResponse {
  const LoanPreviewResponse(this.installments);

  factory LoanPreviewResponse.fromJson(JsonMap json) => LoanPreviewResponse([
        for (final item in json['installments'] as List)
          InstallmentRequest.fromJson(Map<String, Object?>.from(item as Map)),
      ]);

  final List<InstallmentRequest> installments;
}

/// Mirrors `loan.dto.PayInstallmentRequest`.
class PayInstallmentRequest implements RequestDto {
  const PayInstallmentRequest({this.amount, this.paidAt, this.paymentType});

  final Money? amount;
  final DateTime? paidAt;
  final PaymentType? paymentType;

  @override
  JsonMap toJson() => {
        'amount': amount?.toJson(),
        'paidAt': paidAt == null ? null : writeLocalDateTime(paidAt!),
        'paymentType': paymentType?.wire,
      };
}

/// Mirrors `loan.dto.UpdateInstallmentRequest` (PATCH). No field can be
/// cleared: undoing a payment is a delete.
class UpdateInstallmentRequest implements RequestDto {
  UpdateInstallmentRequest({
    this.dueOn = const Patch.keep(),
    this.scheduledAmount = const Patch.keep(),
    this.paidAmount = const Patch.keep(),
    this.paidAt = const Patch.keep(),
  });

  final Patch<DateTime> dueOn;
  final Patch<Money> scheduledAmount;
  final Patch<Money> paidAmount;
  final Patch<DateTime> paidAt;

  bool get isEmpty => toJson().isEmpty;

  @override
  JsonMap toJson() {
    final json = <String, Object?>{};
    dueOn.writeTo(json, 'dueOn', writeLocalDate);
    scheduledAmount.writeTo(json, 'scheduledAmount', (v) => v.toJson());
    paidAmount.writeTo(json, 'paidAmount', (v) => v.toJson());
    paidAt.writeTo(json, 'paidAt', writeLocalDateTime);
    return json;
  }
}
