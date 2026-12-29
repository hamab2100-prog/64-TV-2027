import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:video_player/video_player.dart';


class InitializedStream {
  const InitializedStream({required this.candidate, required this.controller});
  final StreamCandidate candidate;
  final VideoPlayerController controller;
}

class StreamCandidate {
  const StreamCandidate({required this.url, this.headers = const {}});

  final String url;
  final Map<String, String> headers;

  static List<StreamCandidate> parse(
    String combinedUrl, {
    String? fallbackUrl,
    Map<String, String> fallbackHeaders = const {},
  }) {
    final candidates = <StreamCandidate>[];
    for (final rawPart in combinedUrl.split('|')) {
      final part = rawPart.trim();
      if (part.isEmpty) continue;
      final uri = Uri.tryParse(part);
      if (uri != null &&
          (uri.scheme == 'http' || uri.scheme == 'https') &&
          uri.host.isNotEmpty) {
        candidates.add(StreamCandidate(url: part));
        continue;
      }
      if (candidates.isEmpty || !part.contains('=')) continue;

      final parsedHeaders = <String, String>{};
      for (final pair in part.split('&')) {
        final separator = pair.indexOf('=');
        if (separator <= 0) continue;
        final key = _decode(pair.substring(0, separator)).trim();
        final value = _decode(pair.substring(separator + 1)).trim();
        if (key.isNotEmpty && value.isNotEmpty) parsedHeaders[key] = value;
      }
      if (parsedHeaders.isNotEmpty) {
        final previous = candidates.removeLast();
        candidates.add(StreamCandidate(
          url: previous.url,
          headers: {...previous.headers, ...parsedHeaders},
        ));
      }
    }

    if (candidates.isEmpty && (fallbackUrl?.trim().isNotEmpty ?? false)) {
      final uri = Uri.tryParse(fallbackUrl!.trim());
      if (uri != null &&
          (uri.scheme == 'http' || uri.scheme == 'https') &&
          uri.host.isNotEmpty) {
        candidates.add(StreamCandidate(url: fallbackUrl.trim(), headers: fallbackHeaders));
      }
    } else if (candidates.isNotEmpty && fallbackHeaders.isNotEmpty) {
      final first = candidates.first;
      final merged = <String, String>{...fallbackHeaders, ...first.headers};
      candidates[0] = StreamCandidate(url: first.url, headers: merged);
    }

    final unique = <String, StreamCandidate>{};
    for (final candidate in candidates) {
      final headerKey = candidate.headers.entries
          .map((entry) => '${entry.key.toLowerCase()}=${entry.value}')
          .toList()
        ..sort();
      final key = '${candidate.url}|${headerKey.join('&')}';
      unique.putIfAbsent(key, () => candidate);
    }
    return unique.values.toList(growable: false);
  }

  static String _decode(String value) {
    try {
      return Uri.decodeComponent(value.replaceAll('+', '%20'));
    } catch (_) {
      return value;
    }
  }

  static Future<VideoPlayerController> initializeFirstPlayable(
    List<StreamCandidate> candidates, {
    Duration timeout = const Duration(seconds: 30),
  }) async => (await initializeFirstPlayableResult(candidates, timeout: timeout)).controller;

  static Future<InitializedStream> initializeFirstPlayableResult(
    List<StreamCandidate> candidates, {
    Duration timeout = const Duration(seconds: 30),
  }) async {
    if (candidates.isEmpty) throw Exception('لا يوجد مصدر تشغيل صالح.');
    Object? lastError;
    for (final candidate in candidates) {
      final controller = VideoPlayerController.networkUrl(Uri.parse(candidate.url), httpHeaders: candidate.headers);
      try {
        await controller.initialize().timeout(timeout);
        if (controller.value.isInitialized && !controller.value.hasError) {
          return InitializedStream(candidate: candidate, controller: controller);
        }
        lastError = controller.value.errorDescription ?? 'المصدر لم يبدأ التشغيل';
      } catch (error) {
        lastError = error;
      }
      try { await controller.dispose(); } catch (_) {}
    }
    throw Exception('تعذر تشغيل جميع المصادر المتاحة (${candidates.length}). $lastError');
  }
}


class StreamQualityOption {
  const StreamQualityOption({required this.label, required this.url, this.height, this.bandwidth, this.isAuto = false});
  final String label;
  final String url;
  final int? height;
  final int? bandwidth;
  final bool isAuto;
}

class StreamQualityDiscovery {
  static Future<List<StreamQualityOption>> discover(
    StreamCandidate candidate, {
    http.Client? client,
  }) async {
    final options = <StreamQualityOption>[
      StreamQualityOption(label: 'تلقائي', url: candidate.url, isAuto: true),
    ];
    final uri = Uri.tryParse(candidate.url);
    if (uri == null || !candidate.url.toLowerCase().contains('.m3u8')) return options;
    final ownedClient = client ?? http.Client();
    try {
      final response = await ownedClient.get(uri, headers: candidate.headers).timeout(const Duration(seconds: 12));
      if (response.statusCode < 200 || response.statusCode >= 300 || response.bodyBytes.length > 2 * 1024 * 1024) return options;
      final manifest = utf8.decode(response.bodyBytes, allowMalformed: true);
      return parseMasterPlaylist(manifest, uri);
    } catch (_) {
      return options;
    } finally {
      if (client == null) ownedClient.close();
    }
  }

  static List<StreamQualityOption> parseMasterPlaylist(String manifest, Uri baseUri) {
    final options = <StreamQualityOption>[
      StreamQualityOption(label: 'تلقائي', url: baseUri.toString(), isAuto: true),
    ];
    final lines = manifest.split('\\n').map((line) => line.replaceAll('\\r', '')).toList();
    Map<String, String>? pending;
    for (final raw in lines) {
      final line = raw.trim();
      if (line.startsWith('#EXT-X-STREAM-INF:')) {
        pending = _attributes(line.substring('#EXT-X-STREAM-INF:'.length));
        continue;
      }
      if (pending == null || line.isEmpty || line.startsWith('#')) continue;
      final height = int.tryParse((pending['RESOLUTION'] ?? '').split('x').last);
      final bandwidth = int.tryParse(pending['AVERAGE-BANDWIDTH'] ?? pending['BANDWIDTH'] ?? '');
      final label = height != null && height > 0 ? '${height}p' : (bandwidth != null ? '${(bandwidth / 1000).round()} kbps' : 'جودة متاحة');
      options.add(StreamQualityOption(
        label: label,
        url: baseUri.resolve(line).toString(),
        height: height,
        bandwidth: bandwidth,
      ));
      pending = null;
    }
    final variants = options.skip(1).toList()
      ..sort((a, b) => (b.height ?? 0).compareTo(a.height ?? 0) != 0
          ? (b.height ?? 0).compareTo(a.height ?? 0)
          : (b.bandwidth ?? 0).compareTo(a.bandwidth ?? 0));
    final seen = <String>{};
    final unique = variants.where((item) => seen.add(item.url)).toList();
    return [options.first, ...unique];
  }

  static Map<String, String> _attributes(String input) {
    final result = <String, String>{};
    final pattern = RegExp(r'([A-Z0-9-]+)=("[^"]*"|[^,]*)');
    for (final match in pattern.allMatches(input)) {
      result[match.group(1)!] = match.group(2)!.replaceAll(RegExp(r'^"|"$'), '');
    }
    return result;
  }
}
