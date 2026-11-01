/// One field of a PATCH body. The backend tells "not sent" (leave untouched)
/// apart from an explicit `null` (clear it), so a request must too: [keep]
/// omits the key, [set] writes it, even when the value is null.
class Patch<T> {
  const Patch.keep()
      : isSet = false,
        _value = null;

  const Patch.set(T value)
      : isSet = true,
        _value = value;

  final bool isSet;
  final T? _value;

  T get value => _value as T;

  void writeTo(Map<String, Object?> json, String key, [Object? Function(T value)? encode]) {
    if (!isSet) return;
    json[key] = encode == null || _value == null ? _value : encode(_value as T);
  }
}
