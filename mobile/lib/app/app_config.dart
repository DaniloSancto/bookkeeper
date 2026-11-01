/// Build-time configuration: `flutter run --dart-define=API_BASE_URL=http://192.168.0.10:8080`.
abstract final class AppConfig {
  /// Defaults to the host machine as seen from the Android emulator.
  /// iOS simulator: `http://localhost:8080`; physical device: the machine's LAN IP.
  static const apiBaseUrl = String.fromEnvironment('API_BASE_URL', defaultValue: 'http://10.0.2.2:8080');
}
