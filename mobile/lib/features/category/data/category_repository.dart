import '../../../core/network/api_client.dart';
import 'dto/category_dto.dart';

abstract interface class CategoryRepository {
  Future<List<CategoryResponse>> findAll();

  Future<CategoryResponse> create(String name);
}

class ApiCategoryRepository implements CategoryRepository {
  ApiCategoryRepository(this._client);

  final ApiClient _client;

  @override
  Future<List<CategoryResponse>> findAll() => _client.getList('/categories', decode: CategoryResponse.fromJson);

  @override
  Future<CategoryResponse> create(String name) =>
      _client.post('/categories', CategoryRequest(name), decode: CategoryResponse.fromJson);
}
