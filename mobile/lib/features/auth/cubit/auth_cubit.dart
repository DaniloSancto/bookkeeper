import 'dart:async';

import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/network/api_exception.dart';
import '../data/auth_repository.dart';
import '../data/dto/auth_dto.dart';

part 'auth_state.dart';

/// App-wide session: decides between the login page and the app.
class AuthCubit extends Cubit<AuthState> {
  AuthCubit(this._repository) : super(const AuthState.unknown()) {
    _expired = _repository.sessionExpired.listen((_) => emit(const AuthState.unauthenticated()));
  }

  final AuthRepository _repository;
  late final StreamSubscription<void> _expired;

  Future<void> start() async {
    if (!await _repository.hasSession()) {
      return emit(const AuthState.unauthenticated());
    }
    try {
      emit(AuthState.authenticated(await _repository.me()));
    } on ApiException catch (e) {
      // Offline: keep the session, the pages show their own connection errors.
      // Anything else means the session is unusable.
      emit(e.code == ApiErrorCode.network ? const AuthState.authenticated(null) : const AuthState.unauthenticated());
    }
  }

  Future<void> login({required String email, required String password}) =>
      _submit(() => _repository.login(email: email.trim(), password: password));

  Future<void> register({required String name, required String email, required String password}) =>
      _submit(() => _repository.register(name: name.trim(), email: email.trim(), password: password));

  Future<void> logout() async {
    await _repository.logout();
    emit(const AuthState.unauthenticated());
  }

  Future<void> _submit(Future<void> Function() action) async {
    emit(state.copyWith(submitting: true, error: () => null));
    try {
      await action();
    } on ApiException catch (e) {
      return emit(AuthState.unauthenticated(error: e));
    }
    try {
      emit(AuthState.authenticated(await _repository.me()));
    } on ApiException {
      emit(const AuthState.authenticated(null));
    }
  }

  @override
  Future<void> close() async {
    await _expired.cancel();
    return super.close();
  }
}
