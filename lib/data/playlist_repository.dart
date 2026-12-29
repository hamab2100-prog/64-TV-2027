import 'dart:convert';
import 'dart:typed_data';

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
    final request = http.Request('GET', uri)
      ..headers['Accept-Charset'] = 'utf-8';
    final response = await _client.send(request).timeout(const Duration(seconds: 30));
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw Exception('تعذر تحميل قائمة القنوات (HTTP ${response.statusCode})');
    }
    const maxBytes = 10 * 1024 * 1024;
    final builder = BytesBuilder(copy: false);
    var totalBytes = 0;
    await for (final chunk in response.stream.timeout(const Duration(seconds: 30))) {
      totalBytes += chunk.length;
      if (totalBytes > maxBytes) {
        throw Exception('ملف قائمة البث أكبر من الحد المسموح (10 MB).');
      }
      builder.add(chunk);
    }
    final bytes = builder.takeBytes();
    final decoded = bytes.isEmpty ? '' : _decodeUtf8(bytes);
    final items = _parser.parse(decoded);
    return items.where((item) => item.category == 'LIVE').toList(growable: false);
  }

  String _decodeUtf8(List<int> bytes) {
    // Playlist files are published as UTF-8; malformed bytes are replaced safely.
    return utf8.decode(bytes, allowMalformed: true).replaceFirst('\uFEFF', '');
  }

  void dispose() => _client.close();
}
