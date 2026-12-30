import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/contract/money.dart';
import '../../../core/form/form_status.dart';
import '../../../core/network/api_exception.dart';
import '../../../core/period/add_months.dart';
import '../data/dto/loan_dto.dart';
import '../data/loan_repository.dart';

export '../../../core/form/form_status.dart';

part 'loan_form_state.dart';

/// Creates a loan in two steps: its data, then the installment table, which
/// starts filled in and is corrected until it matches the bank's.
class LoanFormCubit extends Cubit<LoanFormState> {
  LoanFormCubit({required this._loans, DateTime Function() now = DateTime.now})
      : super(LoanFormState(contractedOn: _day(now())));

  final LoanRepository _loans;

  static DateTime _day(DateTime t) => DateTime(t.year, t.month, t.day);

  void lenderChanged(String lender) => emit(state.copyWith(lender: lender));

  void principalChanged(Money? principal) => emit(state.copyWith(principal: () => principal));

  void contractedOnChanged(DateTime date) => emit(state.copyWith(contractedOn: _day(date)));

  void countChanged(int? count) => emit(state.copyWith(count: () => count));

  void installmentAmountChanged(Money? amount) => emit(state.copyWith(installmentAmount: () => amount));

  void rateChanged(num? rate) => emit(state.copyWith(monthlyRate: () => rate));

  void firstDueOnChanged(DateTime date) => emit(state.copyWith(chosenFirstDueOn: _day(date)));

  /// Opens the second step. The bank's installment amount is used as is; only
  /// without it does the backend estimate one from the rate.
  Future<void> buildTable() async {
    if (!state.canContinue) return;
    final amount = state.installmentAmount;
    if (state.hasInstallmentAmount) {
      return emit(state.copyWith(
          table: () => _monthly(List.filled(state.count!, amount!)), error: () => null, tableEdited: false));
    }
    await _submit(() async {
      final preview = await _loans.preview(_request());
      return state.copyWith(
          status: FormStatus.editing,
          table: () => _monthly([for (final row in preview.installments) row.amount]),
          tableEdited: false);
    });
  }

  List<InstallmentRequest> _monthly(List<Money> amounts) => [
        for (final (i, amount) in amounts.indexed)
          InstallmentRequest(dueOn: addMonths(state.firstDueOn, i), amount: amount),
      ];

  /// Replaces a row. With [andFollowing], what changed in it (amount, due day
  /// or both) also applies to every row after it.
  void rowChanged(int index, InstallmentRequest row, {bool andFollowing = false}) {
    final before = state.table![index];
    emit(state.copyWith(
      tableEdited: true,
      table: () => [
        for (final (i, old) in state.table!.indexed)
          if (i == index)
            row
          else if (i > index && andFollowing)
            InstallmentRequest(
              dueOn: row.dueOn == before.dueOn ? old.dueOn : addMonths(row.dueOn, i - index),
              amount: row.amount == before.amount ? old.amount : row.amount,
            )
          else
            old,
      ],
    ));
  }

  void backToData() =>
      emit(state.copyWith(table: () => null, tableEdited: false, status: FormStatus.editing, error: () => null));

  Future<void> save() async {
    if (state.table == null || state.status == FormStatus.saving) return;
    await _submit(() async {
      final created = await _loans.create(_request(table: state.table));
      return state.copyWith(status: FormStatus.saved, created: created);
    });
  }

  CreateLoanRequest _request({List<InstallmentRequest>? table}) => CreateLoanRequest(
        lender: state.lender.trim().isEmpty ? null : state.lender.trim(),
        principal: state.principal,
        monthlyRate: state.monthlyRate,
        installmentsCount: state.count,
        contractedOn: state.contractedOn,
        installments: table,
      );

  Future<void> _submit(Future<LoanFormState> Function() send) async {
    emit(state.copyWith(status: FormStatus.saving, error: () => null));
    try {
      final next = await send();
      if (!isClosed) emit(next);
    } on ApiException catch (e) {
      if (!isClosed) emit(state.copyWith(status: FormStatus.failure, error: () => e));
    }
  }
}
