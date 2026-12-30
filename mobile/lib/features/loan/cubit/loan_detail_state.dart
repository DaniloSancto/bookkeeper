part of 'loan_detail_cubit.dart';

class LoanDetailState extends Equatable {
  const LoanDetailState({
    required this.loan,
    this.busy = false,
    this.error,
    this.pendingCascade,
    this.deleted = false,
  });

  final LoanResponse loan;
  final bool busy;

  /// Why the last action failed (shown once, the loan stays as it was).
  final ApiException? error;

  /// Set when deleting needs confirmation: the paid installments whose expenses would go too.
  final List<int>? pendingCascade;
  final bool deleted;

  @override
  List<Object?> get props => [loan, busy, error, pendingCascade, deleted];
}
