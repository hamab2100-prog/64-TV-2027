import 'dart:convert';
import 'dart:typed_data';

import 'package:http/http.dart' as http;

import '../core/models/addon_item.dart';

class AddonRepository {
  AddonRepository({http.Client? client}) : _client = client ?? http.Client();

  static const defaultCatalogUrl =
      'https://raw.githubusercontent.com/Abodabodd/re-3arabi/refs/heads/builds/plugins.json';

  static const _maxDocumentBytes = 2 * 1024 * 1024;
  static const _maxPluginLists = 20;
  static const _maxPlugins = 100;
  static const _maxDepth = 3;

  final http.Client _client;

  Future<List<AddonItem>> fetchCatalog([String url = defaultCatalogUrl]) async {
    final visited = <String>{};
    final items = await _fetchCatalog(url, depth: 0, visited: visited);
    final unique = <String, AddonItem>{};
    for (final item in items) {
      if (item.name.isEmpty || item.url.isEmpty) continue;
      final key = '${item.internalName.toLowerCase()}|${item.url.toLowerCase()}';
      unique[key] = item;
      if (unique.length >= _maxPlugins) break;
    }
    return unique.values.toList(growable: false);
  }

  Future<List<AddonItem>> _fetchCatalog(
    String rawUrl, {
    required int depth,
    required Set<String> visited,
  }) async {
    if (depth > _maxDepth) {
      throw const FormatException('تجاوز رابط المستودع الحد الأقصى للتداخل.');
    }
    final uri = _normalizeUri(rawUrl);
    final canonicalUrl = uri.toString();
    if (!visited.add(canonicalUrl)) return const [];

    final request = http.Request('GET', uri)..headers['Accept'] = 'application/json';
    final response = await _client.send(request).timeout(const Duration(seconds: 25));
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw Exception('تعذر جلب قائمة الإضافات (HTTP ${response.statusCode})');
    }

    final builder = BytesBuilder(copy: false);
    var totalBytes = 0;
    await for (final chunk in response.stream.timeout(const Duration(seconds: 25))) {
      totalBytes += chunk.length;
      if (totalBytes > _maxDocumentBytes) {
        throw Exception('ملف قائمة الإضافات أكبر من الحد المسموح (2 MB).');
      }
      builder.add(chunk);
    }
    final bytes = builder.takeBytes();
    final decoded = jsonDecode(utf8.decode(bytes, allowMalformed: true));
    final entries = _extractEntries(decoded);
    final nestedLists = _extractPluginLists(decoded);
    final result = <AddonItem>[];

    for (final value in entries) {
      if (value is! Map) continue;
      final json = Map<String, dynamic>.from(value);
      final statusValue = json['status'] ?? json['enabled'];
      final status = statusValue is num ? statusValue.toInt() : int.tryParse('$statusValue');
      if (status != null && status <= 0) continue;

      final item = AddonItem.fromJson(json);
      if (item.name.isEmpty || item.url.isEmpty) continue;
      final absoluteUrl = _resolveItemUrl(item.url, uri);
      result.add(item.copyWith(url: absoluteUrl, repositoryUrl: canonicalUrl));
      if (result.length >= _maxPlugins) break;
    }

    var followedLists = 0;
    for (final nested in nestedLists) {
      if (followedLists >= _maxPluginLists || result.length >= _maxPlugins) break;
      final nestedUrl = _resolveItemUrl(nested, uri);
      followedLists++;
      final children = await _fetchCatalog(
        nestedUrl,
        depth: depth + 1,
        visited: visited,
      );
      result.addAll(children);
    }

    if (result.isEmpty && entries.isEmpty && nestedLists.isEmpty) {
      throw const FormatException('لم يتم العثور على إضافات أو قوائم فرعية داخل ملف JSON.');
    }
    return result.take(_maxPlugins).toList(growable: false);
  }

  List<dynamic> _extractEntries(dynamic decoded) {
    if (decoded is List) return decoded;
    if (decoded is! Map) {
      throw const FormatException('تنسيق قائمة الإضافات غير متوقع.');
    }

    for (final key in const ['plugins', 'addons', 'items', 'data', 'catalog']) {
      final value = decoded[key];
      if (value is List) return value;
      if (value is Map) {
        for (final nestedKey in const ['plugins', 'addons', 'items', 'catalog']) {
          if (value[nestedKey] is List) return value[nestedKey] as List;
        }
      }
    }
    return const [];
  }

  List<String> _extractPluginLists(dynamic decoded) {
    if (decoded is! Map) return const [];
    final value = decoded['pluginLists'] ?? decoded['plugin_lists'] ?? decoded['repositories'];
    if (value is! List) return const [];
    return value.map((entry) {
      if (entry is String) return entry.trim();
      if (entry is Map) {
        final url = entry['url'] ?? entry['repoUrl'] ?? entry['repo_url'];
        return url is String ? url.trim() : '';
      }
      return '';
    }).where((url) => url.isNotEmpty).take(_maxPluginLists).toList(growable: false);
  }

  Uri _normalizeUri(String raw) {
    final parsed = Uri.tryParse(raw.trim());
    if (parsed == null ||
        (parsed.scheme != 'https' && parsed.scheme != 'http') ||
        parsed.host.isEmpty ||
        parsed.userInfo.isNotEmpty) {
      throw const FormatException('رابط قائمة الإضافات غير صالح.');
    }

    final segments = parsed.pathSegments;
    final blobIndex = segments.indexOf('blob');
    if (parsed.host.toLowerCase() == 'github.com' &&
        blobIndex >= 2 &&
        segments.length > blobIndex + 2) {
      return Uri(
        scheme: 'https',
        host: 'raw.githubusercontent.com',
        pathSegments: [
          segments[0],
          segments[1],
          ...segments.skip(blobIndex + 1),
        ],
      );
    }
    return parsed.normalizePath();
  }

  String _resolveItemUrl(String raw, Uri base) {
    final value = raw.trim();
    final parsed = Uri.tryParse(value);
    if (parsed == null) throw const FormatException('رابط إحدى الإضافات غير صالح.');
    final resolved = parsed.hasScheme ? parsed : base.resolveUri(parsed);
    if ((resolved.scheme != 'https' && resolved.scheme != 'http') ||
        resolved.host.isEmpty ||
        resolved.userInfo.isNotEmpty) {
      throw const FormatException('رابط إحدى الإضافات يجب أن يستخدم HTTP أو HTTPS صالحاً.');
    }
    return _normalizeUri(resolved.toString()).toString();
  }

  void dispose() => _client.close();
}
