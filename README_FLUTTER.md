# 64 TV — Flutter-first rebuild

This branch starts a clean Flutter application at the repository root.

## Current scope
- Flutter/Dart is the new UI application foundation.
- Arabic RTL, black-and-gold design, responsive phone/TV layout.
- Four primary destinations: Live TV, Movies, Series, Quran.
- D-pad focus scaling and navigation foundations.

## Important migration status
This is the clean Flutter starting point, not feature parity yet. The Live TV data pipeline, CS3 plugin runtime, playback, Quran reader/reciters, admin tools, persistence and settings still need to be ported and tested. The old Android implementation remains in the repository as a reference and rollback source; it is not deleted by this branch.

## Build
Install Flutter stable, then run:
```sh
flutter pub get
flutter analyze
flutter test
flutter build apk --debug
```

The Android platform host and native plugin/player adapters must be migrated into the Flutter app before this can replace the current Android launcher build.
