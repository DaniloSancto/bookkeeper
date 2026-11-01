import '../../../core/network/api_client.dart';
import '../../../core/network/token_storage.dart';
import 'dto/auth_dto.dart';

abstract interface class AuthRepository {
  /// Whether a session (refresh token) survived from a previous run.
  Future<bool> hasSession();

  Future<void> login({required String email, required String password});

  /// Creates the account and logs into it.
  Future<void> register({required String name, required String email, required String password});

  Future<UserResponse> me();

  Future<void> logout();

  /// The refresh token was rejected: the user must log in again.
  Stream<void> get sessionExpired;
}

class ApiAuthRepository implements AuthRepository {
  ApiAuthRepository(this._client, this._tokens);

  final ApiClient _client;
  final TokenStorage _tokens;

  @override
  Stream<void> get sessionExpired => _client.sessionExpired;

  @override
  Future<bool> hasSession() async => await _tokens.read() != null;

  @override
  Future<void> login({required String email, required String password}) async {
    final tokens = await _client.post('/auth/login', LoginRequest(email: email, password: password),
        decode: TokenResponse.fromJson, authenticated: false);
    await _tokens.save(AuthTokens(accessToken: tokens.accessToken, refreshToken: tokens.refreshToken));
  }

  @override
  Future<void> register({required String name, required String email, required String password}) async {
    await _client.postVoid('/users', CreateUserRequest(name: name, email: email, password: password),
        authenticated: false);
    await login(email: email, password: password);
  }

  @override
  Future<UserResponse> me() => _client.get('/users/me', decode: UserResponse.fromJson);

  /// Revoking server-side is best effort; locally the session always ends.
  @override
  Future<void> logout() async {
    final tokens = await _tokens.read();
    try {
      if (tokens != null) {
        await _client.postVoid('/auth/logout', RefreshTokenRequest(tokens.refreshToken), authenticated: false);
      }
    } catch (_) {
      // Unreachable server or already-revoked token: nothing left to undo.
    } finally {
      await _tokens.clear();
    }
  }
}
