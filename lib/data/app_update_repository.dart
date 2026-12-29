import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:package_info_plus/package_info_plus.dart';

class AppUpdateInfo {
  const AppUpdateInfo({
    required this.currentVersion,
    required this.latestVersion,
    required this.releaseUrl,
    required this.downloadUrl,
    required this.assetName,
    required this.releaseNotes,
    required this.sha256,
  });

  final String currentVersion;
  final String latestVersion;
  final String releaseUrl;
  final String? downloadUrl;
  final String? assetName;
  final String releaseNotes;
  final String? sha256;

  bool get updateAvailable => _compareVersions(latestVersion, currentVersion) > 0;

  static int _compareVersions(String left, String right) {
    List<int> parts(String value) => value
        .trim()
        .replaceFirst(RegExp(r'^[vV]'), '')
        .split(RegExp(r'[+\-]'))
        .first
        .split('.')
        .map((part) => int.tryParse(part) ?? 0)
        .toList();
    final a = parts(left);
    final b = parts(right);
    for (var i = 0; i < (a.length > b.length ? a.length : b.length); i++) {
      final av = i < a.length ? a[i] : 0;
      final bv = i < b.length ? b[i] : 0;
      if (av != bv) return av.compareTo(bv);
    }
    return 0;
  }
}

class AppUpdateRepository {
  AppUpdateRepository({http.Client? client}) : _client = client ?? http.Client();

  static const repository = 'hamab2100-prog/64-TV-2027';
  final http.Client _client;

  Future<AppUpdateInfo> checkLatest() async {
    final package = await PackageInfo.fromPlatform();
    final response = await _client.get(
      Uri.parse('https://api.github.com/repos/$repository/releases/latest'),
      headers: const {
        'Accept': 'application/vnd.github+json',
        'X-GitHub-Api-Version': '2022-11-28',
        'User-Agent': '64TV-App-Updater',
      },
    ).timeout(const Duration(seconds: 20));
    if (response.statusCode == 404) {
      throw Exception('تعذر الوصول إلى GitHub Releases. المستودع الحالي خاص، وقد تعني استجابة 404 أن GitHub يطلب مصادقة. يلزم مصدر تحديث عام أو خادم وسيط آمن؛ لا تضع رمز وصول GitHub داخل APK.');
    }
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw Exception('تعذر فحص التحديثات (HTTP ${response.statusCode}).');
    }
    final release = jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
    final assets = (release['assets'] as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .toList(growable: false);
    final apkAssets = assets.where((asset) =>
      (asset['name']?.toString() ?? '').toLowerCase().endsWith('.apk')
    ).toList(growable: false);
    final apk = apkAssets.isEmpty ? null : apkAssets.first;
    return AppUpdateInfo(
      currentVersion: package.version,
      latestVersion: release['tag_name']?.toString() ?? '',
      releaseUrl: release['html_url']?.toString() ?? '',
      downloadUrl: apk?['browser_download_url']?.toString(),
      assetName: apk?['name']?.toString(),
      releaseNotes: release['body']?.toString() ?? '',
      sha256: apk?['digest']?.toString(),
    );
  }

  void dispose() => _client.close();
}
