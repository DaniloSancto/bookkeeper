import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/core/ui/error_messages.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('explains the restrictions of the production server in Portuguese', () {
    expect(describeError(const ApiException(status: 403, code: 'REGISTRATION_CLOSED', detail: 'Registration is closed')),
        'Este servidor não está aceitando novas contas.');
    expect(describeError(const ApiException(status: 429, code: 'TOO_MANY_LOGIN_ATTEMPTS', detail: 'Too many')),
        'Muitas tentativas de login. Aguarde alguns minutos e tente de novo.');
  });
}
