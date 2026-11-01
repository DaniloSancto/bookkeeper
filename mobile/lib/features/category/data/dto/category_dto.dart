import 'package:equatable/equatable.dart';

import '../../../../core/contract/contract.dart';

/// Mirrors `category.dto.CategoryRequest` (used for both create and PUT).
class CategoryRequest implements RequestDto {
  const CategoryRequest(this.name);

  final String name;

  @override
  JsonMap toJson() => {'name': name};
}

/// Mirrors `category.dto.CategoryResponse`.
class CategoryResponse extends Equatable {
  const CategoryResponse({required this.id, required this.name});

  factory CategoryResponse.fromJson(JsonMap json) =>
      CategoryResponse(id: (json['id'] as num).toInt(), name: json['name'] as String);

  final int id;
  final String name;

  @override
  List<Object?> get props => [id, name];
}
