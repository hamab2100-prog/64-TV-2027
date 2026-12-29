# 64 TV Flutter Migration

## Goal

Move the user-facing application to Flutter/Dart while preserving the existing Android CS3 execution engine as a native Kotlin module behind a typed Flutter platform-channel API. This is an incremental migration: the current Android implementation remains intact until feature parity and device validation are demonstrated.

## Design system

The existing Dashboard screen is the visual source of truth. Before porting screens, extract its actual colors, typography, spacing, card shapes, imagery, transitions, and focus behavior into a shared Flutter theme. Do not invent a replacement theme or redesign the approved Dashboard.

All primary destinations (Live TV, Movies, Series, Quran) must use the same app shell, header/navigation conventions, content surfaces, typography, spacing, color tokens, animation timing, and focus treatment. Section-specific content layouts may differ where their tasks require it, but must look and behave as one product.

Responsive targets:
- Android phones: touch-first, portrait and landscape.
- Android TV / TV boxes: landscape, D-pad-first, visible focus, safe overscan margins.
- Use available width/height and aspect ratio; never clip primary controls or content.

## Preserve the native CS3 runtime

The existing `:cloudstream-runtime` module and its Kotlin dependencies remain Android-native. Do not attempt to execute DEX or CloudStream plugin classes in Dart. Do not replace PathClassLoader, Android plugin lifecycle, extractor handling, or Android media integration with fake Dart implementations.

Expose the existing host through a versioned MethodChannel/EventChannel contract. Keep the native runtime as the source of truth for plugin installation, validation, approval, loading, repository parsing, provider discovery, browsing, metadata, episode lists, stream resolution, subtitles, and plugin lifecycle. Flutter owns presentation and user interaction.

### Required channel contract

MethodChannel: `com.sixtyfourtv/64tv_cs3`

Every request and response must include a contract version and stable request ID. Return structured success/error envelopes; never return raw Throwable objects or sensitive paths.

Required operations:
- `getRuntimeStatus`
- `listInstalledPlugins`
- `addPluginFromUrl`
- `addPluginFromFile`
- `removePlugin`
- `refreshPlugin`
- `getPluginSections`
- `getHomePage`
- `searchPlugin`
- `loadMediaDetails`
- `loadEpisodes`
- `resolvePlayback`
- `getSubtitles`
- `setPluginRouting`
- `approveUnsignedPlugin`

EventChannel: `com.sixtyfourtv/64tv_cs3/events`

Emit typed progress/state events for downloads, static inspection, compatibility checks, user approval, loading, provider registration, catalog refresh, playback resolution, and failures. Events must include plugin ID and request ID where applicable.

Do not report an add-on as ready until provider registration succeeds. Preserve SHA-256 approval binding for unsigned archives. Explicit user approval is required; unsigned status alone must not be treated as proof of maliciousness or as a reason to silently reject. The runtime is not a security sandbox: plugins execute with host-app privileges, so communicate that clearly.

## Flutter feature structure

Create a feature-oriented Dart structure:
- `lib/app/`: app bootstrap, routing, lifecycle, responsive shell.
- `lib/core/theme/`: extracted Dashboard design tokens and shared components.
- `lib/core/navigation/`: route state, D-pad focus policy, back handling.
- `lib/core/platform/`: typed CS3 channel client, DTOs, error mapping.
- `lib/features/home/`: port of the existing Dashboard.
- `lib/features/live_tv/`
- `lib/features/movies/`
- `lib/features/series/`
- `lib/features/quran/`
- `lib/features/admin/`
- `lib/features/settings/`
- `lib/features/player/`

Keep data/domain logic separate from widgets. Avoid a monolithic screen or duplicated per-section theme code.

## Migration sequence and acceptance gates

1. Inventory the current screens, navigation, data models, repositories, player, persistence, permissions, and tests. Record exact existing Dashboard visual tokens before implementing Flutter UI.
2. Add Flutter project foundation and Android embedding without deleting or renaming the existing Kotlin app/runtime.
3. Implement the shared theme, app shell, responsive layout, navigation, D-pad focus and Dashboard parity.
4. Port Live TV, Movies, Series, Quran, Admin, Settings, login and details screens one at a time, preserving existing behavior and data contracts.
5. Implement and test the native CS3 channels against the actual MultiPluginManager and PluginHostController.
6. Port player integration and verify stream handoff, playback lifecycle, subtitles, back behavior, and foreground/background transitions.
7. Add automated Dart tests, native unit tests, channel contract tests, and integration tests.
8. Build debug and release APKs, then validate on a physical Android phone and Android TV/TV box with a real CS3 plugin repository and representative plugins.

Do not remove the Kotlin Compose implementation until every required feature has a Flutter equivalent and all acceptance gates pass. Keep a documented rollback path.

## CS3 end-to-end acceptance tests

- Install a valid CS3 from URL and local file.
- Validate malformed, corrupt, missing-DEX, unsupported-resource, and incompatible archives with actionable errors.
- Approve an unsigned plugin and verify approval is bound to the exact SHA-256; changed bytes must require a new approval.
- Load multiple plugins without duplicate provider registration or cross-plugin state leakage.
- Fetch and display Live, Movie, and Series catalogs in the correct sections; verify routing overrides and default routing.
- Open details, seasons/episodes, and resolve playable streams.
- Play, pause, seek, switch streams, handle subtitles, and recover from provider/network errors.
- Remove/refresh plugins and verify caches, registry, and visible catalogs remain consistent.
- Exercise D-pad navigation and focus restoration in Admin and all primary sections.

## Current repository baseline

The source of truth is the existing Android project in `app/` and `cloudstream-runtime/`. Important existing entry points include:
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/ui/screens/DashboardScreen.kt`
- `app/src/main/java/com/example/ui/IPTVViewModel.kt`
- `app/src/main/java/com/example/plugins/PluginHostController.kt`
- `cloudstream-runtime/src/main/java/com/sixtyfourtv/cloudstream/runtime/MultiPluginManager.kt`

The standalone `CloudStreamPluginLab/` is a diagnostic/test lab, not a replacement for the production runtime.

## Completion policy

Never claim full Flutter conversion, working CS3 compatibility, or a successful APK build without the corresponding source changes and recorded test/build evidence. Preserve the original implementation until the Flutter version passes the acceptance gates.
