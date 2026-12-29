import 'dart:convert';

import 'package:http/http.dart' as http;

import '../core/models/quran_models.dart';

class QuranRepository {
  QuranRepository({http.Client? client}) : _client = client ?? http.Client();
  final http.Client _client;
  static const _base = 'https://api.alquran.cloud/v1';

  Future<List<QuranSurah>> fetchSurahs() async {
    final response = await _client.get(Uri.parse('$_base/surah')).timeout(const Duration(seconds: 20));
    if (response.statusCode != 200) throw Exception('تعذر تحميل فهرس السور: ${response.statusCode}');
    final json = jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
    final data = json['data'] as List<dynamic>;
    return data.whereType<Map<String, dynamic>>().map(QuranSurah.fromJson).toList(growable: false);
  }

  Future<List<QuranAyah>> fetchAyahs(int number) async {
    final response = await _client.get(Uri.parse('$_base/surah/$number')).timeout(const Duration(seconds: 20));
    if (response.statusCode != 200) throw Exception('تعذر تحميل نص السورة: ${response.statusCode}');
    final json = jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
    final data = json['data'] as Map<String, dynamic>;
    final ayahs = data['ayahs'] as List<dynamic>;
    return ayahs.whereType<Map<String, dynamic>>().map(QuranAyah.fromJson).toList(growable: false);
  }

  void dispose() => _client.close();
}
