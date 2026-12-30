part of 'loans_cubit.dart';

enum LoansStatus { initial, loading, success, failure }

class LoansState extends Equatable {
  const LoansState({this.status = LoansStatus.initial, this.loans = const [], this.error});

  final LoansStatus status;

  /// As returned by the API.
  final List<LoanResponse> loans;
  final ApiException? error;

  /// Open loans by next due date, then the settled ones, newest first.
  List<LoanResponse> get sorted => [
        ...loans.where((l) => !l.isSettled).toList()..sort((a, b) => a.next!.dueOn.compareTo(b.next!.dueOn)),
        ...loans.where((l) => l.isSettled).toList()..sort((a, b) => b.contractedOn.compareTo(a.contractedOn)),
      ];

  Money get remaining => loans.fold(Money.zero, (sum, l) => sum + l.remainingBalance);

  Money get interestSaved => loans.fold(Money.zero, (sum, l) => sum + l.interestSaved);

  LoansState copyWith({LoansStatus? status, List<LoanResponse>? loans, ApiException? Function()? error}) => LoansState(
        status: status ?? this.status,
        loans: loans ?? this.loans,
        error: error == null ? this.error : error(),
      );

  @override
  List<Object?> get props => [status, loans, error];
}
