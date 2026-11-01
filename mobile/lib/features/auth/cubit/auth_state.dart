part of 'auth_cubit.dart';

enum AuthStatus { unknown, unauthenticated, authenticated }

class AuthState extends Equatable {
  const AuthState._({required this.status, this.user, this.submitting = false, this.error});

  const AuthState.unknown() : this._(status: AuthStatus.unknown);

  const AuthState.unauthenticated({ApiException? error}) : this._(status: AuthStatus.unauthenticated, error: error);

  /// [user] is null when the session exists but the server couldn't be reached.
  const AuthState.authenticated(UserResponse? user) : this._(status: AuthStatus.authenticated, user: user);

  final AuthStatus status;
  final UserResponse? user;

  /// A login/registration request is in flight.
  final bool submitting;
  final ApiException? error;

  AuthState copyWith({bool? submitting, ApiException? Function()? error}) => AuthState._(
        status: status,
        user: user,
        submitting: submitting ?? this.submitting,
        error: error == null ? this.error : error(),
      );

  @override
  List<Object?> get props => [status, user, submitting, error];
}
