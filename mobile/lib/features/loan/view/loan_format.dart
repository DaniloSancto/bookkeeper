import 'package:intl/intl.dart';

import '../../../core/contract/money.dart';
import '../data/dto/loan_dto.dart';

String loanTitle(LoanResponse loan) => loan.lender ?? 'Empréstimo sem nome';

String shortDate(DateTime date) => DateFormat("d 'de' MMM 'de' y", 'pt_BR').format(date);

String formatRate(num rate) => '${NumberFormat('0.00##', 'pt_BR').format(rate)}% a.m.';

/// Paying late costs more than scheduled, so the "saving" may be negative.
String describeSaved(Money saved) => switch (saved.cents) {
      0 => 'Igual ao previsto pelo banco',
      < 0 => '${Money(-saved.cents).format()} a mais que o previsto',
      _ => '${saved.format()} de juros economizados',
    };
