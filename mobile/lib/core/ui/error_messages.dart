import '../network/api_exception.dart';

/// User-facing text for an API problem, chosen by its stable `code`.
String describeError(ApiException error) => switch (error.code) {
      ApiErrorCode.network => 'Sem conexão com o servidor. Verifique sua internet e tente novamente.',
      ApiErrorCode.invalidCredentials => 'E-mail ou senha incorretos.',
      ApiErrorCode.tooManyLoginAttempts => 'Muitas tentativas de login. Aguarde alguns minutos e tente de novo.',
      ApiErrorCode.registrationClosed => 'Este servidor não está aceitando novas contas.',
      ApiErrorCode.emailInUse => 'Já existe uma conta com este e-mail.',
      ApiErrorCode.categoryNameInUse => 'Você já tem uma categoria com esse nome.',
      ApiErrorCode.categoryNotFound => 'Essa categoria não existe mais.',
      ApiErrorCode.expenseNotFound => 'Esse gasto não existe mais.',
      ApiErrorCode.expenseLinkedToLoan =>
        'Valor e data deste gasto vêm de uma parcela de empréstimo e só podem ser alterados pelo empréstimo.',
      ApiErrorCode.incomeNotFound => 'Essa receita não existe mais.',
      ApiErrorCode.incomeLinkedToLoan =>
        'Valor e data desta receita vêm de um empréstimo e só podem ser alterados pelo empréstimo.',
      ApiErrorCode.loanNotFound => 'Esse empréstimo não existe mais.',
      ApiErrorCode.installmentNotFound => 'Essa parcela não existe mais.',
      ApiErrorCode.installmentAlreadyPaid => 'Essa parcela já foi paga.',
      ApiErrorCode.installmentNotPaid => 'Essa parcela ainda não foi paga.',
      ApiErrorCode.invalidLoan => 'Confira os dados do empréstimo: valores, datas e taxa.',
      ApiErrorCode.statementPasswordRequired => 'Este PDF é protegido por senha.',
      ApiErrorCode.statementPasswordInvalid => 'Senha incorreta para este PDF.',
      ApiErrorCode.statementUnrecognized =>
        'Não reconhecemos este PDF. Por enquanto lemos extratos de conta e faturas de cartão do Nubank e do Santander, '
            'exportados em PDF pelo app ou internet banking (não foto nem digitalização).',
      ApiErrorCode.statementUnreadable => 'O arquivo não é um PDF válido.',
      _ when error.status >= 500 => 'O servidor encontrou um problema. Tente novamente em instantes.',
      _ => error.detail ?? 'Algo deu errado.',
    };
