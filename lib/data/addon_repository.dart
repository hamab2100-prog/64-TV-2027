import 'dart:convert';

import 'package:http/http.dart' as http;

import '../core/models/addon_item.dart';

class AddonRepository {
  AddonRepository({http.Client? client}) : _client = client ?? http.Client();

  static const defaultCatalogUrl =
      'https://raw.githubusercontent.com/Abodabodd/re-3arabi/refs/heads/builds/plugins.json';

  final http.Client _client;

  Future<List<AddonItem>> fetchCatalog([String url = defaultCatalogUrl]) async {
    final uri = Uri.tryParse(url);
    if (uri == null || (uri.scheme != 'https' && uri.scheme != 'http') || uri.host.isEmpty) {
      throw const FormatException('رابط قائمة الإضافات غير صالح.');
    }
    final response = await _client.get(uri, headers: const {'Accept': 'application/json'})
        .timeout(const Duration(seconds: 25));
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw Exception('تعذر جلب قائمة الإضافات (HTTP ${response.statusCode})');
    }
    if (response.bodyBytes.length > 2 * 1024 * 1024) {
      throw Exception('قائمة الإضافات أكبر من الحد المسموح (2 MB).');
    }
    final decoded = jsonDecode(utf8.decode(response.bodyBytes, allowMalformed: true));
    final List<dynamic> entries;
    if (decoded is List) {
      entries = decoded;
    } else if (decoded is Map<String, dynamic>) {
      final wrapped = decoded['plugins'] ?? decoded['data'] ?? decoded['catalog'];
      if (wrapped is! List) {
        throw const FormatException('لم يتم العثور على قائمة إضافات داخل ملف JSON.');
      }
      entries = wrapped;
    } else {
      throw const FormatException('تنسيق قائمة الإضافات غير متوقع.');
    }
    final unique = <String, AddonItem>{};
    for (final value in entries) {
      if (value is! Map<String, dynamic>) continue;
      if (value['status'] is num && (value['status'] as num) <= 0) continue;
      final item = AddonItem.fromJson(value);
      if (item.name.isEmpty || item.url.isEmpty) continue;
      unique['${item.internalName.toLowerCase()}|${item.url.toLowerCase()}'] = item;
    }
    return unique.values.toList(growable: false);
  }

  void dispose() => _client.close();
}
