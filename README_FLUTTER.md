# 64 TV — Flutter-first rebuild

This branch is the Flutter/Dart application path. The legacy Android implementation remains on `main` as the reference and rollback path. The new Flutter shell owns all primary UI; Kotlin is retained only for the Android CS3 runtime bridge.

## Implemented in this branch

- Arabic RTL Flutter app shell with a shared black/gold theme, responsive home, four main sections, focus scaling and a date/time header.
- Original Live TV, Movies, Series and Quran card artwork reused from the legacy repository.
- Persistent start-page preference, configurable Live TV playlist URL and a separate Settings screen; Admin Room is opened from Settings.
- The generated Android manifest allows legacy HTTP IPTV endpoints for compatibility; HTTP stream traffic is unencrypted, so HTTPS sources are preferred.
- Live TV reads the existing Supabase Storage `text.txt` playlist, parses M3U/simple text formats, categories, channel names, logos and per-channel HTTP headers, and merges enabled CS3 Live content.
- Live TV has separate category/channel focus, explicit OK-to-play behavior, first-channel focus after category changes, a mini-player, play/pause and animated fullscreen expansion.
- Movies and Series consume real CS3 provider catalogs, show posters and metadata, support search, load series seasons/episodes and resolve plugin playback links.
- Media playback has play/pause, seek slider and bounded 10-second skip controls, with controller cleanup on route exit and failure.
- Quran loads the 114-surah index and Arabic ayah text from AlQuran Cloud, includes the 24-entry legacy reciter list, surah search, actual Mushaf page grouping/navigation, previous/next surah controls, audio progress/seek controls and progress-based current-ayah emphasis.
- Admin Room supports local `.cs3` import, remote catalog/repository URLs, persistent custom repository URL, static compatibility report, SHA-256 approval for unsigned packages, explicit plugin activation/deactivation, removal and runtime diagnostics.
- Settings includes app identity and signing-certificate SHA-256 diagnostics; these are informational checks, not a claim that a device or app is tamper-proof.
- Admin Room accepts direct remote `.cs3` URLs as well as repository/catalog URLs, and checks GitHub Releases, downloads APK assets in-app, verifies the optional SHA-256 digest, package identifier and signing certificate against the installed app, then opens Android's user-approved installer. It requests the unknown-app install permission only when Android requires it.
- Android MethodChannel bridge reuses `cloudstream-runtime` for CS3 registration, DEX loading, content routing, series details and playback-link extraction.
- CS3 module includes common AndroidX preference, fragment, appcompat, Material and lifecycle dependencies used by real provider plugins.
- Flutter tests exist for playlist parsing, Quran models and the home shell. They are intentionally deferred until the feature implementation pass is complete.

## CS3 security boundary

- Plugins are stored disabled by default.
- Unsigned CS3 files are allowed only after explicit approval of the exact SHA-256 digest; absence of a signature alone is not a rejection reason.
- SHA-256 confirms file integrity after approval. It does not authenticate the publisher or prove the code is safe.
- CS3 DEX executes inside the 64 TV process with host-app privileges. It is **not sandboxed**. Enable only plugins from sources you trust.
- The runtime waits for plugin activation/synchronization to finish before the Admin Room reports the activation result.

## Remaining before release sign-off

- Complete source-level parity inventory for legacy account/subscription and decide whether to add a general football match-information area. The previous local subscription list contains embedded credentials and must not be copied into the Flutter app as plaintext authentication. The legacy subscription implementation contains hard-coded local credentials; those must not be copied into the Flutter app as plaintext authentication.
- Decide and implement a secure account/authentication backend if account login is still required.
- Complete an in-app APK download/install flow if desired. Current update flow checks GitHub Releases and opens the APK/release externally; Android verifies package signature during manual installation.
- Validate actual CS3 packages (including OscarTv and other user-selected packages), provider sync, headers, playback, storage persistence and failure recovery on Android.
- Verify Quran audio URLs, reader behavior, page navigation and approximate progress-based ayah emphasis on device. Any future football estimates must remain informational only, must not include betting/wagering flows, and must not present fabricated probabilities as verified analysis.
- Restore automatic CI triggers and run one consolidated final pass: Dart format/analyze/tests, Kotlin/native tests, generated Android host build, APK artifact and repository diff review.
- Install and test on a phone and Android TV/TV Box with D-pad/remote. No real-device validation is claimed until performed.

## Build

Install Flutter stable and Android SDK. The CI helper generates the Android host, wires the existing CS3 module and registers the MethodChannel:

```sh
flutter create --platforms=android --project-name sixty_four_tv --org com.sixtyfourtv .
bash tool/configure_flutter_android.sh
flutter pub get
flutter analyze
flutter test
flutter build apk --debug
```

Release signing still requires the original upload/signing keystore and passwords, which are intentionally not stored in the repository. A debug APK cannot update a release-signed installation. Do not merge this PR as a release or remove the legacy launcher until the consolidated CI pass, original-signature release build and device-level parity checks succeed.
