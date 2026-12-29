import 'dart:convert';

import '../core/models/playlist_item.dart';

/// Parser for the M3U and simple text formats used by the 64 TV playlist.
class PlaylistParser {
  const PlaylistParser();

  List<PlaylistItem> parse(String source, {String fileName = 'text.txt'}) {
    final defaultCategory = _categoryFromFileName(fileName);
    final lines = source.replaceFirst('\uFEFF', '').split(RegExp(r'\r?\n'));
    final items = <PlaylistItem>[];
    var group = 'Other';
    var title = '';
    var logo = '';
    final headers = <String, String>{};

    for (final raw in lines) {
      final line = raw.trim();
      if (line.isEmpty) continue;

      if (line.startsWith('#EXTINF:',)) {
        headers.clear();
        final comma = line.lastIndexOf(',');
        title = comma >= 0 ? line.substring(comma + 1).trim() : _attribute(line, 'tvg-name');
        logo = _attribute(line, 'tvg-logo');
        final groupTitle = _attribute(line, 'group-title');
        if (groupTitle.isNotEmpty) group = groupTitle;
        continue;
      }

      if (line.startsWith('#EXTVLCOPT:',)) {
        final option = line.substring('#EXTVLCOPT:'.length);
        final separator = option.indexOf('=');
        if (separator > 0) {
          final key = option.substring(0, separator).trim().toLowerCase();
          final value = option.substring(separator + 1).trim();
          final headerName = switch (key) {
            'http-user-agent' => 'User-Agent',
            'http-referrer' => 'Referer',
            'http-cookie' => 'Cookie',
            'http-origin' => 'Origin',
            _ => null,
          };
          if (headerName != null && value.isNotEmpty) headers[headerName] = value;
        }
        continue;
      }

      if (line.startsWith('#EXTHTTP:')) {
        final rawHeaders = line.substring('#EXTHTTP:'.length).trim();
        try {
          final decoded = jsonDecode(rawHeaders);
          if (decoded is Map) {
            decoded.forEach((key, value) {
              if (value != null && key.toString().trim().isNotEmpty) {
                headers[key.toString()] = value.toString();
              }
            });
          }
        } catch (_) {
          // Ignore malformed optional header metadata; keep the channel entry.
        }
        continue;
      }

      if (line.startsWith('#EXTGRP:',)) {
        group = line.substring(8).trim().isEmpty ? group : line.substring(8).trim();
        continue;
      }

      final explicitGroup = RegExp(r'^(group|category|قسم|مجموعة)\s*:\s*(.+)$', caseSensitive: false).firstMatch(line);
      if (explicitGroup != null) {
        group = explicitGroup.group(2)!.trim();
        continue;
      }
      if ((line.startsWith('[') && line.endsWith(']')) ||
          (line.startsWith('==') && line.endsWith('==')) ||
          line.startsWith('###')) {
        group = line.replaceAll(RegExp(r'^[#=\[\s]+|[#=\]\s]+$'), '').trim();
        if (group.isEmpty) group = 'Other';
        continue;
      }

      if (line.startsWith('#')) continue;

      final uri = _extractUrl(line);
      if (uri == null) continue;
      final resolvedTitle = title.isNotEmpty ? title : _titleFromLine(line, uri);
      items.add(PlaylistItem(
        title: resolvedTitle,
        url: uri,
        logoUrl: logo,
        groupName: group,
        category: _classify(resolvedTitle, group, uri, defaultCategory),
        headers: Map<String, String>.unmodifiable(headers),
      ));
      title = '';
      logo = '';
      headers.clear();
    }

    final seen = <String>{};
    return items.where((item) => seen.add('${item.category}| ${item.url}')).toList();
  }

  String _attribute(String line, String name) {
    final match = RegExp('''${RegExp.escape(name)}=["']([^"']*)["']''', caseSensitive: false).firstMatch(line);
    return match?.group(1)?.trim() ?? '';
  }

  String? _extractUrl(String line) {
    final match = RegExp(r'https?://[^\s,]+', caseSensitive: false).firstMatch(line);
    return match?.group(0)?.replaceAll(RegExp(r"""["']+$"""), '');
  }

  String _titleFromLine(String line, String url) {
    final before = line.substring(0, line.indexOf(url)).trim();
    return before.replaceAll(RegExp(r'[:|,\-]+$'), '').trim().isEmpty
        ? Uri.tryParse(url)?.host ?? 'قناة'
        : before.replaceAll(RegExp(r'[:|,\-]+$'), '').trim();
  }

  String _categoryFromFileName(String fileName) {
    final value = fileName.toLowerCase();
    if (value.contains('series') || value.contains('مسلسل')) return 'SERIES';
    if (value.contains('movie') || value.contains('film') || value.contains('vod') || value.contains('أفلام')) return 'MOVIE';
    return 'LIVE';
  }

  String _classify(String title, String group, String url, String fallback) {
    final path = url.toLowerCase();
    final name = '$title $group'.toLowerCase();
    final isVod = RegExp(r'\.(mp4|mkv|avi|mov)(\?|$)').hasMatch(path) ||
        RegExp(r'/(movie|movies|vod|series|episode|episodes)/').hasMatch(path);
    if (!isVod) return 'LIVE';
    if (path.contains('/series/') || path.contains('/episode/') ||
        RegExp(r'series|episode|مسلسل|مسلسلات|حلقة|دراما|drama').hasMatch(name)) {
      return 'SERIES';
    }
    return fallback == 'SERIES' ? 'SERIES' : 'MOVIE';
  }
}
