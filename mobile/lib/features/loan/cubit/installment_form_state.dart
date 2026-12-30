part of 'installment_form_cubit.dart';

enum InstallmentFormMode { pay, editPayment, editSchedule }

class InstallmentFormState extends Equatable {
  const InstallmentFormState({
    required this.installment,
    required this.mode,
    required this.amount,
    required this.date,
    this.paymentType,
    this.status = FormStatus.editing,
    this.error,
  });

  final LoanInstallmentResponse installment;
  final InstallmentFormMode mode;

  /// Paid or scheduled amount, depending on [mode].
  final Money? amount;

  /// When it was paid, or the due date, depending on [mode].
  final DateTime date;
  final PaymentType? paymentType;
  final FormStatus status;
  final ApiException? error;

  bool get canSave => amount != null && amount!.cents > 0 && status != FormStatus.saving;

  /// Interest saved by paying [amount]; null when not dealing with a payment.
  Money? get saved =>
      mode == InstallmentFormMode.editSchedule || amount == null ? null : installment.scheduledAmount - amount!;

  InstallmentFormState copyWith({
    Money? Function()? amount,
    DateTime? date,
    PaymentType? Function()? paymentType,
    FormStatus? status,
    ApiException? Function()? error,
  }) =>
      InstallmentFormState(
        installment: installment,
        mode: mode,
        amount: amount == null ? this.amount : amount(),
        date: date ?? this.date,
        paymentType: paymentType == null ? this.paymentType : paymentType(),
        status: status ?? this.status,
        error: error == null ? this.error : error(),
      );

  @override
  List<Object?> get props => [installment, mode, amount, date, paymentType, status, error];
}
