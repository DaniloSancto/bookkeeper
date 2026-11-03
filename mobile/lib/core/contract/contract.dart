/// The data contract between the app and the API.
///
/// Every DTO in `features/*/data/dto` mirrors one backend record field by field
/// (same names, same JSON types): requests implement [RequestDto], responses
/// expose a `fromJson` factory usable as a [Decoder]. Errors never travel as
/// DTOs: they always arrive as a problem (`application/problem+json`) and are
/// surfaced as `ApiException` by the `ApiClient`.
library;

typedef JsonMap = Map<String, Object?>;

/// Builds a typed response from one JSON object of the API.
typedef Decoder<T> = T Function(JsonMap json);

/// A body the app sends to the API.
abstract interface class RequestDto {
  JsonMap toJson();
}

/// A file sent as one part of a `multipart/form-data` request.
class UploadFile {
  const UploadFile({required this.bytes, required this.filename});

  final List<int> bytes;
  final String filename;
}
