import 'package:flutter_test/flutter_test.dart';
import 'package:sixty_four_tv/data/app_update_repository.dart';

void main() {
  AppUpdateInfo info({
    required String current,
    required String latest,
  }) => AppUpdateInfo(
    currentVersion: current,
    latestVersion: latest,
    releaseUrl: 'https://github.com/hamab2100-prog/64-TV-2027/releases',
    downloadUrl: null,
    assetName: null,
    releaseNotes: '',
    sha256: null,
  );

  test('recognizes a newer GitHub release tag', () {
    expect(info(current: '1.0.9', latest: 'v1.1.0').updateAvailable, isTrue);
  });

  test('does not offer an update for the installed version', () {
    expect(info(current: '1.2.0', latest: '1.2.0').updateAvailable, isFalse);
  });

  test('does not downgrade an app to an older release', () {
    expect(info(current: '2.0.0', latest: '1.9.9').updateAvailable, isFalse);
  });
}
