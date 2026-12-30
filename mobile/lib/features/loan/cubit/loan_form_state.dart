part of 'loan_form_cubit.dart';

class LoanFormState extends Equatable {
  const LoanFormState({
    required this.contractedOn,
    this.lender = '',
    this.principal,
    this.count,
    this.installmentAmount,
    this.monthlyRate,
    this.chosenFirstDueOn,
    this.table,
    this.tableEdited = false,
    this.status = FormStatus.editing,
    this.error,
    this.created,
  });

  static const maxInstallments = 480;

  final DateTime contractedOn;
  final String lender;
  final Money? principal;
  final int? count;
  final Money? installmentAmount;
  final num? monthlyRate;

  /// Null until the user picks one.
  final DateTime? chosenFirstDueOn;

  /// The second step's table; null during the first.
  final List<InstallmentRequest>? table;

  /// The user corrected a row, which going back would lose.
  final bool tableEdited;
  final FormStatus status;
  final ApiException? error;

  /// Set once saved.
  final LoanResponse? created;

  /// A month after the contract unless chosen.
  DateTime get firstDueOn => chosenFirstDueOn ?? addMonths(contractedOn, 1);

  bool get hasInstallmentAmount => (installmentAmount?.cents ?? 0) > 0;

  /// The table's amounts came from the rate, not from the bank.
  bool get isEstimate => table != null && !hasInstallmentAmount;

  bool get canContinue =>
      (principal?.cents ?? 0) > 0 &&
      count != null &&
      count! >= 1 &&
      count! <= maxInstallments &&
      (hasInstallmentAmount || monthlyRate != null) &&
      status != FormStatus.saving;

  Money get total => (table ?? const []).fold(Money.zero, (sum, row) => sum + row.amount);

  LoanFormState copyWith({
    DateTime? contractedOn,
    String? lender,
    Money? Function()? principal,
    int? Function()? count,
    Money? Function()? installmentAmount,
    num? Function()? monthlyRate,
    DateTime? chosenFirstDueOn,
    List<InstallmentRequest>? Function()? table,
    bool? tableEdited,
    FormStatus? status,
    ApiException? Function()? error,
    LoanResponse? created,
  }) =>
      LoanFormState(
        contractedOn: contractedOn ?? this.contractedOn,
        lender: lender ?? this.lender,
        principal: principal == null ? this.principal : principal(),
        count: count == null ? this.count : count(),
        installmentAmount: installmentAmount == null ? this.installmentAmount : installmentAmount(),
        monthlyRate: monthlyRate == null ? this.monthlyRate : monthlyRate(),
        chosenFirstDueOn: chosenFirstDueOn ?? this.chosenFirstDueOn,
        table: table == null ? this.table : table(),
        tableEdited: tableEdited ?? this.tableEdited,
        status: status ?? this.status,
        error: error == null ? this.error : error(),
        created: created ?? this.created,
      );

  @override
  List<Object?> get props => [
        contractedOn, lender, principal, count, installmentAmount, monthlyRate, chosenFirstDueOn, table, tableEdited,
        status, error, created,
      ];
}
