import 'dart:async';

import 'package:bloc_test/bloc_test.dart';
import 'package:bookkeeper/core/network/api_exception.dart';
import 'package:bookkeeper/features/auth/cubit/auth_cubit.dart';
import 'package:bookkeeper/features/auth/data/dto/auth_dto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import '../../support/mocks.dart';

void main() {
  const user = UserResponse(id: 1, name: 'Danilo', email: 'd@x.com');
  const invalidCredentials = ApiException(status: 401, code: ApiErrorCode.invalidCredentials);

  late MockAuthRepository repository;
  late StreamController<void> expired;

  setUp(() {
    repository = MockAuthRepository();
    expired = StreamController<void>.broadcast();
    when(() => repository.sessionExpired).thenAnswer((_) => expired.stream);
    when(() => repository.me()).thenAnswer((_) async => user);
    when(() => repository.logout()).thenAnswer((_) async {});
  });

  tearDown(() => expired.close());

  blocTest<AuthCubit, AuthState>(
    'restores a previous session',
    build: () => AuthCubit(repository),
    setUp: () => when(() => repository.hasSession()).thenAnswer((_) async => true),
    act: (cubit) => cubit.start(),
    expect: () => [const AuthState.authenticated(user)],
  );

  blocTest<AuthCubit, AuthState>(
    'asks for login when there is no session',
    build: () => AuthCubit(repository),
    setUp: () => when(() => repository.hasSession()).thenAnswer((_) async => false),
    act: (cubit) => cubit.start(),
    expect: () => [const AuthState.unauthenticated()],
  );

  blocTest<AuthCubit, AuthState>(
    'stays in an offline session when the server cannot be reached on start',
    build: () => AuthCubit(repository),
    setUp: () {
      when(() => repository.hasSession()).thenAnswer((_) async => true);
      when(() => repository.me()).thenThrow(ApiException.network());
    },
    act: (cubit) => cubit.start(),
    expect: () => [const AuthState.authenticated(null)],
  );

  blocTest<AuthCubit, AuthState>(
    'logs in',
    build: () => AuthCubit(repository),
    seed: () => const AuthState.unauthenticated(),
    setUp: () => when(() => repository.login(email: 'd@x.com', password: 'pw')).thenAnswer((_) async {}),
    act: (cubit) => cubit.login(email: ' d@x.com ', password: 'pw'),
    expect: () => [
      const AuthState.unauthenticated().copyWith(submitting: true),
      const AuthState.authenticated(user),
    ],
  );

  blocTest<AuthCubit, AuthState>(
    'reports wrong credentials and stays logged out',
    build: () => AuthCubit(repository),
    seed: () => const AuthState.unauthenticated(),
    setUp: () => when(() => repository.login(email: any(named: 'email'), password: any(named: 'password')))
        .thenThrow(invalidCredentials),
    act: (cubit) => cubit.login(email: 'd@x.com', password: 'bad'),
    expect: () => [
      const AuthState.unauthenticated().copyWith(submitting: true),
      const AuthState.unauthenticated(error: invalidCredentials),
    ],
  );

  blocTest<AuthCubit, AuthState>(
    'registers and enters the app',
    build: () => AuthCubit(repository),
    seed: () => const AuthState.unauthenticated(),
    setUp: () => when(() => repository.register(name: 'Danilo', email: 'd@x.com', password: 'pw'))
        .thenAnswer((_) async {}),
    act: (cubit) => cubit.register(name: 'Danilo', email: 'd@x.com', password: 'pw'),
    expect: () => [
      const AuthState.unauthenticated().copyWith(submitting: true),
      const AuthState.authenticated(user),
    ],
  );

  blocTest<AuthCubit, AuthState>(
    'an expired session sends the user back to login',
    build: () => AuthCubit(repository),
    seed: () => const AuthState.authenticated(user),
    act: (_) => expired.add(null),
    expect: () => [const AuthState.unauthenticated()],
  );

  blocTest<AuthCubit, AuthState>(
    'logs out',
    build: () => AuthCubit(repository),
    seed: () => const AuthState.authenticated(user),
    act: (cubit) => cubit.logout(),
    expect: () => [const AuthState.unauthenticated()],
    verify: (_) => verify(() => repository.logout()).called(1),
  );

  test('opening the app while the server is failing keeps the session', () async {
    final repository = MockAuthRepository();
    when(() => repository.sessionExpired).thenAnswer((_) => const Stream.empty());
    when(() => repository.hasSession()).thenAnswer((_) async => true);
    when(() => repository.me()).thenThrow(const ApiException(status: 503, code: ApiErrorCode.unknown));
    final cubit = AuthCubit(repository);
    addTearDown(cubit.close);
    await cubit.start();

    expect(cubit.state, const AuthState.authenticated(null));
  });
}
