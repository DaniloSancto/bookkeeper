# Bookkeeper mobile

Flutter app (Android + iOS) for the Bookkeeper API: expense control and a monthly dashboard.

## Run

Start the backend (`cd backend && ./mvnw spring-boot:run`), then:

```sh
flutter run                                              # Android emulator -> http://10.0.2.2:8080
flutter run --dart-define=API_BASE_URL=http://localhost:8080      # iOS simulator
flutter run --dart-define=API_BASE_URL=http://192.168.0.10:8080   # physical device (machine's LAN IP)
```

## Test

```sh
flutter test
flutter analyze
```

Architecture and conventions: see the root `CLAUDE.md` ("Mobile architecture").
