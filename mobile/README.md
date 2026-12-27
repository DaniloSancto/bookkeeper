# Bookkeeper mobile

Flutter app (Android + iOS) for the Bookkeeper API: expense control and a monthly dashboard.

## Run

Start the backend (`cd backend && ./mvnw spring-boot:run`), then:

```sh
flutter run                                              # Android emulator -> http://10.0.2.2:8080
flutter run --dart-define=API_BASE_URL=http://localhost:8080      # iOS simulator
flutter run --dart-define=API_BASE_URL=http://192.168.0.10:8080   # physical device (machine's LAN IP)
```

On a physical device over USB, `localhost` also works once the port is forwarded
(repeat after unplugging the cable): `adb reverse tcp:8080 tcp:8080`.

## Debug logs

In debug builds, shake the device to open the log panel: app errors, failed API
calls (with the backend's stack trace on a 500) and successful writes. Logs stay
in the device's cache; release builds record nothing.

## Test

```sh
flutter test
flutter analyze
```

Architecture and conventions: see the root `CLAUDE.md` ("Mobile architecture").
