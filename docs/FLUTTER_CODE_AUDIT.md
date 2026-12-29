# 64 TV Flutter Code Audit

**Audit date:** 2026-12-29  
**Branch:** `flutter-native-rebuild`  
**Scope:** Flutter UI, Android/CS3 bridge, plugin registry and routing, playback hand-off, Quran screen, settings/update flow, and CI build configuration.

This report separates source changes from verified runtime results. No APK build or device test is claimed by this report.

## Architecture and execution flow

1. Flutter starts from `lib/main.dart` and owns the primary navigation and section screens.
2. Live TV reads the Supabase M3U/text playlist through the Dart repository and asks the Android bridge for CS3 live content.
3. Movies and Series request section-filtered catalog items from the same CS3 runtime.
4. Admin Room imports local or remote `.cs3` files, reviews compatibility/trust information, and enables/disables providers.
5. `FlutterCs3PluginBridge.kt` exposes the runtime over MethodChannel `64tv/cs3`.
6. `cloudstream-runtime` parses plugin archives, loads provider DEX, invokes CloudStream-compatible provider APIs, caches catalog metadata, and resolves playback URLs.
7. Quran data is fetched through `QuranRepository`; audio is handled by `just_audio`.

Kotlin remains the Android/CS3/media integration layer; Flutter owns the main app UI.

## Confirmed CI failure before this audit

The two latest runs before the audit both passed Flutter analysis, Flutter tests, and CS3 JVM unit tests, then failed at:

```
:file_picker:checkDebugAarMetadata
flutter_plugin_android_lifecycle requires compileSdk 36
:file_picker is currently compiled against android-34
```

The earlier compileSdk override was applied at the wrong stage. The Android setup script now uses a guarded post-project-configuration override: it registers `afterEvaluate` only when the target project has not already been evaluated. This avoids the previous `Cannot run Project.afterEvaluate(Action) when the project is already evaluated` failure. **This correction is not yet verified by a new APK build.**

## Source fixes made during this audit

- Changed the CS3 DEX loading copy to a verified `.jar` path and use `DexClassLoader`; ART does not treat an arbitrary `.cs3` extension as a standard DEX archive path.
- Use the full SHA-256 for the DEX working-copy name and verify an existing cached copy before reusing it.
- Unregister extractor APIs as well as provider APIs when a plugin unloads.
- Remove partial provider registrations when provider loading fails.
- Make single-section routing an actual content remap, not only a visibility filter.
- Restore default routing profiles for OscarTV (Live) and FaselHD (Movies/Series), and expose manual section routing in Admin Room.
- Verify JAR signatures cryptographically. The presence of `META-INF/*.SF` or `*.RSA` files alone is no longer treated as a verified signature. Unsigned plugins remain allowed only through the existing explicit SHA-256 approval flow.
- Add per-entry and aggregate uncompressed-size limits, duplicate-entry checks, and unsafe-path checks to CS3 archive inspection.
- Make the plugin registry replacement atomic and retain a previous valid snapshot for recovery.
- Expand diagnostic redaction for JSON secrets, API keys, proxy authorization, and additional sensitive headers.
- Change remote CS3 installation to download only the selected direct `.cs3` file; repository URLs are parsed in Flutter first, so a repository URL cannot trigger a bulk download of every plugin.
- Expand catalog parsing to nested `pluginLists`, relative URLs, common metadata aliases, and disabled-entry filtering. Remote plugin catalogs and plugin downloads require HTTPS.
- Use the repository's `repo.json` entry point for the default CloudStream catalog.
- Add per-plugin refresh and manual section-routing controls to Admin Room.
- Parse the runtime's combined server URL format and try available stream candidates in order when the first server fails to initialize.
- Make the update screen report that a GitHub 404 can mean the private repository is inaccessible without authentication, instead of claiming that no release exists.
- Disable Android app backup in the generated manifest.

## Regression tests added or extended

- Nested repository lists, relative plugin URLs, metadata aliases, and disabled catalog entries.
- Multi-server playback URL/header parsing and duplicate URLs with different headers.
- Extractor cleanup after plugin unload.
- Partial provider cleanup after a failed provider load.
- Single-section routing remapping and qualified CloudStream `TvType` values.
- Unsigned archives with fake signature files remain unverified.
- Oversized expanded ZIP entries are rejected.
- Plugin registry recovery from the previous valid snapshot.

These tests have been authored but **have not yet been run after the audit changes**.

## Remaining blockers and known gaps

### Authentication and subscriptions
- The current Flutter-first UI does not contain a complete replacement for the original account/subscription flow.
- No verified authentication/subscription backend endpoint or schema is present in this branch.
- Do not reintroduce local hardcoded credentials or embed service secrets in the APK.
- Admin Room must be protected by a real authenticated admin decision before production.

### App updates
- The current GitHub Releases endpoint points at a private repository. The Android app cannot safely fetch a private release without a backend or public release feed.
- Do not embed a GitHub personal access token in the app.
- A public update metadata URL or authenticated backend endpoint is still required.

### CS3 compatibility
- The compatibility analyzer is a static preflight, not proof that every plugin ABI call is supported.
- The bundled NiceHttp compatibility surface is partial; plugin methods not implemented by the shim can still fail at runtime with linkage errors.
- Real ART DEX loading, plugin-specific method compatibility, SAF import, and actual playback still require device validation.
- CS3 code executes inside the app process and is **not sandboxed**. SHA-256 confirms that a file matches the approved bytes; it does not establish publisher identity or prove the code is safe.

### Playback and TV interaction
- Candidate failover currently covers initialization failures; it does not yet guarantee recovery from a stream that fails after playback has started.
- Subtitle selection, DASH-specific handling, advanced audio/video track selection, and full player parity with the original native player are not complete.
- D-pad behavior still needs a full screen-by-screen pass, especially Quran, Settings, Admin Room, and player overlays on a real TV Box.

### Quran parity
- The current green-themed Quran screen is present and should retain its established visual direction.
- Search is primarily surah-oriented; verse search, tafsir retrieval, repeat/speed controls, full-surah playback, and the original timed verse synchronization are not yet at full parity.
- These UI additions should preserve the accepted Quran design rather than replacing it.

### Build reproducibility
- The Android host is generated during CI rather than committed as a stable Flutter Android project.
- A committed `pubspec.lock` and a reproducible local Android build path are still needed.
- A real Android phone and TV Box test pass is required after CI succeeds.

## Verification policy for the next build

Do not start another APK build until the source audit changes are reviewed together. Then run one complete validation sequence:

1. Flutter dependency resolution and static analysis.
2. Flutter unit/widget tests.
3. CS3 Android runtime JVM tests.
4. Android debug APK build.
5. APK artifact upload and download verification.
6. Separate real-device checks for DEX loading, file picker/SAF, playback, and D-pad navigation.

The workflow is currently manual-only while this audit is in progress. No PR has been merged and `main` has not been changed.
