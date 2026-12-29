# 64 TV — Flutter-first migration contract

## Product requirement

The target is a complete Flutter/Dart application, not a Flutter screen embedded in the existing Compose application. The current Android implementation is the behavioral reference until each capability has been migrated and verified. The legacy Android implementation must remain available during migration and must not be deleted as part of the foundation phase.

A migration item is complete only when its user-visible behavior, data flow, persistence, error handling, remote-control behavior, and relevant tests are present in the Flutter-first application.

## Existing capability inventory

The current repository contains the following implementation areas. These are migration inputs, not optional features:

| Area | Existing implementation/reference | Required Flutter result |
|---|---|---|
| App shell and navigation | `DashboardScreen.kt`, `MainActivity.kt`, `IPTVViewModel.kt` | Flutter app shell, shared navigation state, responsive phone/TV layouts, Arabic RTL |
| Live TV data and playlists | `PlaylistRepository.kt`, `CategoryListScreen.kt` | Dynamic category/channel parsing, logos, loading/error/empty states, selection and persistence |
| Live TV viewing | `LiveTvThreeColumnView.kt`, `LiveMiniPlayer.kt`, `VideoPlayer.kt` | Category/channel navigation, mini-player, explicit OK-to-play behavior, expand-to-fullscreen, playback recovery |
| Movies and series | `FreeMediaRepository.kt`, `MediaHomeScreen.kt`, `MediaDetailsScreen.kt`, `PluginMediaDetailsContent.kt` | Real content from configured sources/plugins, browse/search/details, seasons/episodes where supplied, playback |
| CS3 / CloudStream plugins | `PluginHostController.kt`, `AddonsRepository.kt`, `cloudstream-runtime/` | Install/import, repository URL discovery, plugin registry, compatibility diagnostics, section routing, logs and lifecycle |
| Plugin trust and integrity | `Cs3StaticInspector.kt`, `Cs3CompatibilityAnalyzer.kt`, `RuntimeSecurityPolicy.kt`, `MultiPluginManager.kt` | Preserve approval and integrity checks; unsigned packages are not rejected solely for lacking a signature; SHA-256 is integrity, not publisher authentication |
| Quran | `QuranOverlay.kt`, `ArabicTranslationEngine.kt` | Preserve reciters, audio, surah navigation/search, reading mode, text pages, timed verse highlighting and remote navigation |
| Admin room | `AdminPanelScreen.kt`, `AdminAddonsScreen.kt`, `AdminPluginSections.kt` | App update, upload CS3, add repository URL, plugin list and section routing, diagnostics |
| Playback and web content | `EmbedPlayer.kt`, `StreamPlaybackUtils.kt`, `PlatformWebViewScreen.kt`, `PlayerScreen.kt` | Native-backed playback adapter where needed, stream/extractor handling, subtitles/audio controls and lifecycle |
| Accounts and preferences | `LoginScreen.kt`, `SettingsScreen.kt`, `SubscriptionManager.kt`, `AppDatabase.kt` | Preserve login/settings/preferences and persisted user data, subject to current product behavior |
| Informational match predictions | `MatchService.kt`, `MatchPrediction.kt`, `FootballMatch.kt` | Informational forecasts only; no betting, odds, wagering or payment flow |
| App maintenance | `ApkUpdateResolver.kt`, `AppIntegrityVerifier.kt`, `SecurityUtils.kt` | App update, integrity and network/security behavior retained and surfaced safely |

## Target architecture

- Flutter/Dart owns the launch experience, all primary screens, navigation, focus state, responsive layout, design system and presentation logic.
- Organize Dart code by feature and shared domain contracts (for example: `core/`, `features/live_tv/`, `features/movies/`, `features/series/`, `features/quran/`, `features/plugins/`, `features/admin/`, `features/player/`).
- Use repositories/services behind typed interfaces so UI widgets do not perform networking, parsing, plugin loading or database work directly.
- Keep Android/Kotlin only for capabilities that genuinely require Android APIs or the existing CS3 runtime/player. Expose those capabilities through documented, versioned MethodChannel/EventChannel contracts. Kotlin must not own or render the main app UI.
- Keep data models, loading/error states and navigation contracts consistent across all sections.
- Design for Arabic RTL, black/gold premium styling, TV landscape, phone portrait/landscape, TV Box and D-pad/remote focus. Focus movement must be predictable and animated without causing accidental playback.
- Preserve the existing Quran visual/interaction behavior while adapting it to the shared Flutter design system without removing its distinctive reading and playback features.

## Delivery phases and exit criteria

1. **Inventory and baseline:** map all screens, routes, repositories, persistence, network endpoints, plugin contracts, player behavior and tests from the legacy app. Record any behavior that cannot be inferred from source and verify it against the running app.
2. **Flutter foundation:** add a genuine Flutter Android platform scaffold, app architecture, routing, theme, localization/RTL, responsive breakpoints, focus/remote primitives and CI. The project must analyze, test and build an Android debug APK in CI.
3. **Data and domain migration:** port typed models, parsing, repositories, persistence and error handling. Keep legacy adapters until Flutter equivalents are tested.
4. **Feature migration:** migrate Live TV, Movies, Series, Quran, CS3/plugin management, Admin Room, account/settings and maintenance flows. No section is considered migrated if it is only a placeholder.
5. **Playback and native bridge:** implement and document the smallest necessary native bridge for CS3 execution and Android playback. Verify lifecycle, errors, back navigation and resource cleanup on actual Android hardware.
6. **Parity and release validation:** run Dart analysis/tests, Android build, native unit tests and integration tests; compare every legacy feature against the migration checklist; test phone, Android TV/TV Box and remote navigation. Do not remove the legacy implementation until parity is demonstrated and the owner approves the cutover.

## Non-negotiable acceptance criteria

- The new Flutter app can launch independently as the primary app.
- All existing user-facing features listed above are implemented or explicitly documented as blocked with evidence; none are silently dropped.
- Real repositories and plugin data are connected; mock/demo content is not presented as completed functionality.
- D-pad/remote controls work through all major flows, including dialogs, lists, player controls and back navigation.
- Navigation and transitions are smooth, focus is visible and animated, and no accidental playback occurs from arrow-key movement.
- Phone and TV layouts adapt without clipping or off-screen controls.
- CI runs formatting/analyzer, unit/widget tests and an Android debug build. Report actual results; never mark an unrun test as passed.
- Legacy code remains intact until the new Flutter path has proven feature parity and the migration cutover is approved.


## Progress snapshot — 2026-12-29

The following partial Flutter implementations have now been added on `flutter-native-rebuild`:

- Shared black/gold theme tokens and the existing Arabic RTL Flutter shell.
- Live TV playlist model, Supabase fetch repository, M3U/simple-text parser, category/channel layout and a video-player-backed mini-player/expand control.
- Admin Room entry, remote plugin-catalog fetch, section filters, plugin metadata view and a custom catalog URL field.
- Parser unit tests and GitHub Actions validation that generates an Android host, runs analysis/tests and builds a debug APK.

These are partial feature slices, not parity sign-off. In particular, the catalog view is not the CS3 runtime: it does not import or execute a plugin. The Android platform host is generated during CI and is not yet checked in under `android/`.

Still required before migration completion:

- Port and verify CS3 file import, SHA-256 integrity/approval flow, DEX loading, runtime lifecycle, plugin section routing and diagnostics through a documented Android bridge.
- Connect real plugin-provided content to Live TV, Movies and Series; port Movies/Series discovery, details, seasons/episodes and playback.
- Port Quran reading pages, all existing reciters, playback controls, reading mode, verse timing/highlighting and remote navigation.
- Port Admin app update and CS3 upload actions, accounts/settings, persistence, app integrity/maintenance and informational match predictions.
- Commit a reproducible Flutter Android host and test real APK installation, playback, remote controls, orientation and TV Box behavior.
- Obtain successful CI evidence and device validation; do not infer success from a queued or running workflow.


- Initial Quran screen now fetches the surah index and Arabic ayah text, and provides audio playback/reciter selection for 10 reciters. This is not full Quran parity: the original full reciter catalog, page mode and timed verse synchronization are still outstanding.

- Live TV navigation now requests focus on the first channel after category selection, keeps arrow/focus movement separate from playback, and opens the selected stream on a dedicated fullscreen route.

## CS3 Flutter bridge implementation update

- Added `tool/flutter_android/FlutterCs3PluginBridge.kt`, an Android MethodChannel adapter around the existing `cloudstream-runtime` module.
- Added `tool/configure_flutter_android.sh`; CI generates the Flutter Android host, imports the repository version catalog, includes the existing runtime module, and registers the MethodChannel.
- Admin Room now imports local CS3 archives, downloads direct CS3/catalog URLs, statically inspects the archive, records SHA-256, asks for explicit approval of unsigned bytes, and requires a separate user action to enable a plugin.
- Plugins are stored disabled by default. The bridge verifies the stored SHA-256 again before enabling and on next app startup; a changed file is disabled. Repository and archive downloads are bounded.
- Movies and Series screens read runtime catalog items, load series details/seasons/episodes, and request playback links from the existing plugin manager. Live TV merges runtime Live items with the Supabase playlist.
- Security boundary: `PathClassLoader` loads plugin DEX inside the app process. This is not a sandbox. SHA-256 is an integrity check, not publisher authentication or a safety guarantee. A signed archive is not automatically trusted; explicit enable confirmation is still required.

## Remaining verification and parity

- CI must compile the generated Android host with the linked runtime module, run Dart tests/analyzer, and produce the debug APK artifact.
- Validate CS3 import via FilePicker on Android, repository formats, DEX loading, plugin sync, cache persistence, approval revocation after file change, section routing and stream headers on real Android hardware.
- Full Quran parity, app update/install flow, accounts/settings, local persistence, original home imagery/branding, detailed Movies/Series UX and TV Box remote testing remain.
- Do not merge or replace the legacy Android launcher until CI is green and all original sections pass functional parity checks.


## Consolidated implementation pass — 2026-12-29

Recent work on `flutter-native-rebuild` now includes:

- A dedicated Settings screen with persistent startup-section preference, Admin Room navigation, app version display, and top-bar clock/date.
- Reused legacy black/gold artwork for the four home destinations, responsive TV/phone card columns, and more predictable first-focus behavior.
- Live channel logos, safer player initialization/disposal, synchronized mini-player controls, and animated fullscreen transition.
- Searchable Movies/Series catalogs, richer metadata, playback cleanup, seek slider and bounded skip controls.
- Quran surah search and revelation metadata, 24 legacy reciter entries, audio seek/progress, approximate progress-based ayah emphasis, and actual Mushaf-page navigation using the page field returned by the Quran API.
- Persistent custom CS3 repository URL and a GitHub Releases update checker. The updater opens an APK/release externally; it does not silently install packages.
- Additional AndroidX dependencies for the host classloader and a Gradle setup script that applies Kotlin Android and normalizes the CS3 module compile SDK for the generated Flutter host.
- CS3 activation now waits for the plugin manager sync job before returning the plugin state to Flutter.

The automated workflow was temporarily changed to manual dispatch during this implementation pass to avoid repeatedly testing partially edited states. It must be restored to normal PR/push validation and run once after implementation is complete. No current commit is considered release-verified until that final run succeeds.

### Still open

- Complete secure account/subscription behavior. The old Android app stores account codes directly in the APK, so those credentials must not be copied into the new client. A secure backend is needed before restoring login.
- Finish app integrity verification and any remaining account settings.
- Any future football area must remain limited to general match information and statistics; no betting, wagering or prediction-market functionality will be included.
- Device-level validation of CS3 DEX loading, real plugins, player headers/streams, Quran audio, TV remote focus and orientation.
- Consolidated final tests, APK artifact, release signature verification and owner-approved cutover.


## Identity, data-source and final packaging updates

- The generated Android host now resets `applicationId` to the legacy package `com.aistudio.soloiptv.knfby`, so a release built with the original signing certificate can update the existing installation rather than create a second app.
- Flutter package version is advanced to `1.1.0+2` (version code 2, above the legacy version code 1).
- The Android setup script applies the existing circular 64 TV logo to generated launcher resources and sets the launcher label to `64 TV`.
- Settings now persist a configurable Live TV playlist URL; the default remains the existing public Supabase Storage `text.txt` URL.
- Admin Room accepts both catalog/repository URLs and direct remote `.cs3` URLs. The CS3 runtime unloads and unregisters providers when a plugin is disabled while preserving its cache.
- A debug APK is not suitable for upgrading a release-signed installation. The original upload/signing keystore and credentials are not in the repository; a production update must be signed with the same certificate. Do not add that keystore or its passwords to Git.


## Final feature hardening before validation

- Home and top-bar artwork is bundled locally from the existing 64 TV image assets; the UI no longer depends on network access to display the four home cards or brand logo.
- Live TV playlist parsing now carries per-channel HTTP headers from `#EXTVLCOPT` and `#EXTHTTP` metadata into the Flutter player, with a 10 MB playlist response cap.
- Settings persists the playlist URL; the repository URL is also persisted in Admin Room. Remote catalog responses are capped at 2 MB.
- Local CS3 imports use the file picker's read stream and enforce the 20 MB limit while reading, rather than loading arbitrarily large files into memory first.
- Quran selector includes the original reciter portraits; the reader uses the API's Mushaf page number and progress-based current-ayah emphasis.
- The final workflow now includes Flutter analysis/tests, CS3 Android runtime unit tests and Android debug APK assembly. Automatic triggers remain paused until the implementation pass is complete.


## Verified application update flow

- Admin Room now downloads the selected GitHub Release APK inside the app with a 250 MB streaming cap and a 120-second read timeout.
- When GitHub publishes an asset digest, the updater verifies SHA-256 before continuing.
- The updater checks that the APK package identifier matches the installed app and that its signing certificate matches the installed signing history.
- Only after those checks does it pass the file through a restricted cache-only AndroidX FileProvider to the Android package installer. Android still requires the user to approve installation; no silent install is attempted.
- The Android setup script declares the package-install permission and FileProvider paths resource.
