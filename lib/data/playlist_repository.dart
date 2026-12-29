import 'dart:convert';

import 'package:http/http.dart' as http;

import '../core/models/playlist_item.dart';
import 'playlist_parser.dart';

class PlaylistRepository {
  PlaylistRepository({
    http.Client? client,
    PlaylistParser parser = const PlaylistParser(),
    this.playlistUrl = defaultPlaylistUrl,
  })  : _client = client ?? http.Client(),
        _parser = parser;

  static const defaultPlaylistUrl =
      'https://nybcmlihwfubfladlgbx.supabase.co/storage/v1/object/public/64%20TV/text.txt';

  final http.Client _client;
  final PlaylistParser _parser;
  final String playlistUrl;

  Future<List<PlaylistItem>> fetchLiveChannels({String? sourceUrl}) async {
    final uri = Uri.tryParse(sourceUrl?.trim().isNotEmpty == true ? sourceUrl!.trim() : playlistUrl);
    if (uri == null || (uri.scheme != 'https' && uri.scheme != 'http') || uri.host.isEmpty) {
      throw const FormatException('رابط قائمة البث غير صالح.');
    }
    final response = await _client
        .get(uri, headers: const {'Accept-Charset': 'utf-8'})
        .timeout(const Duration(seconds: 30));
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw Exception('تعذر تحميل قائمة القنوات (HTTP ${response.statusCode})');
    }
    if (response.bodyBytes.length > 10 * 1024 * 1024) {
      throw Exception('ملف قائمة البث أكبر من الحد المسموح (10 MB).');
    }
    final decoded = response.bodyBytes.isEmpty ? '' : _decodeUtf8(response.bodyBytes);
    final items = _parser.parse(decoded);
    return items.where((item) => item.category == 'LIVE').toList(growable: false);
  }

  String _decodeUtf8(List<int> bytes) {
    // Playlist files are published as UTF-8; malformed bytes are replaced safely.
    return utf8.decode(bytes, allowMalformed: true).replaceFirst('\uFEFF', '');
  }

  void dispose() => _client.close();
}
