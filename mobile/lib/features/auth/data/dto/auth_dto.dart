import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';

/// Mirrors `auth.dto.LoginRequest`.
class LoginRequest implements RequestDto {
  const LoginRequest({required this.email, required this.password});

  final String email;
  final String password;

  @override
  JsonMap toJson() => {'email': email, 'password': password};
}

/// Mirrors `auth.dto.RefreshRequest` and `auth.dto.LogoutRequest` (same shape).
class RefreshTokenRequest implements RequestDto {
  const RefreshTokenRequest(this.refreshToken);

  final String refreshToken;

  @override
  JsonMap toJson() => {'refreshToken': refreshToken};
}

/// Mirrors `auth.dto.TokenResponse`.
class TokenResponse extends Equatable {
  const TokenResponse({
    required this.accessToken,
    required this.refreshToken,
    required this.tokenType,
    required this.expiresIn,
  });

  factory TokenResponse.fromJson(JsonMap json) => TokenResponse(
        accessToken: json['accessToken'] as String,
        refreshToken: json['refreshToken'] as String,
        tokenType: json['tokenType'] as String,
        expiresIn: Duration(seconds: (json['expiresIn'] as num).toInt()),
      );

  final String accessToken;
  final String refreshToken;
  final String tokenType;
  final Duration expiresIn;

  @override
  List<Object?> get props => [accessToken, refreshToken, tokenType, expiresIn];
}

/// Mirrors `user.dto.CreateUserRequest`.
class CreateUserRequest implements RequestDto {
  const CreateUserRequest({required this.name, required this.email, required this.password});

  final String name;
  final String email;
  final String password;

  @override
  JsonMap toJson() => {'name': name, 'email': email, 'password': password};
}

/// Mirrors `user.dto.UserResponse`.
class UserResponse extends Equatable {
  const UserResponse({required this.id, required this.name, required this.email});

  factory UserResponse.fromJson(JsonMap json) => UserResponse(
        id: (json['id'] as num).toInt(),
        name: json['name'] as String? ?? '',
        email: json['email'] as String,
      );

  final int id;
  final String name;
  final String email;

  @override
  List<Object?> get props => [id, name, email];
}
