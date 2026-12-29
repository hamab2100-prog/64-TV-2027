# 64 TV Flutter application foundation

This directory is the first incremental Flutter presentation layer. It is deliberately isolated from the existing Android app until parity and the CS3 bridge are proven.

## Current contents

- Responsive shared app shell for phone and TV layouts.
- Unified primary navigation for Live TV, Movies, Series, and Quran.
- Initial design tokens extracted from the existing Dashboard source.
- Focus scaling and gold focus treatment for remote navigation.
- Versioned Dart MethodChannel client entry point.

## Build locally

Install the Flutter stable SDK, then run:

```sh
flutter create --platforms=android --project-name sixty_four_tv .
flutter pub get
flutter analyze
flutter test
flutter build apk --debug
```

The CI workflow runs the same sequence from this directory and uploads the debug APK as the `64tv-flutter-debug-apk` artifact (14-day retention). Open the successful GitHub Actions run, then download the artifact from its **Artifacts** section.

## Important status

The section pages are currently navigation placeholders. Existing content repositories, the Quran experience, video playback, Admin Room, persistence, and the Kotlin CS3 runtime have not yet been ported or wired into Flutter. The Dart channel client is only a contract until a Flutter host and matching Kotlin handlers are integrated.

Do not replace the current production launcher or delete the Compose implementation at this stage. The existing app remains the rollback path.


## Android add-to-app integration

The Android host embeds this directory as a Flutter **module**. The generated `.android/` bootstrap is intentionally not committed; run the module generation step once, then resolve packages:

```bash
cd flutter_app
flutter create --template=module --org com.sixtyfourtv --project-name sixty_four_tv --overwrite .
flutter pub get
cd ..
./gradlew :app:assembleDebug
```

The host uses `:flutter` from `settings.gradle.kts` and opens `FlutterHomeActivity` from the existing Compose dashboard menu. The original Compose `MainActivity` remains the launcher and fallback while the remaining screens are migrated. The native CS3 host is shared by both interfaces; the versioned MethodChannel currently exposes plugin registry, install/import, routing, trust approval, section catalog, series detail and playback resolution operations. Plugin search is not yet exposed by the native host. Playback resolution returns the stream metadata and subtitle tracks, but Flutter's playback UI still needs to connect those results to the existing native ExoPlayer before playback migration is complete.
