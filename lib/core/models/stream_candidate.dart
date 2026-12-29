import 'package:video_player/video_player.dart';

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
  }) async {
    if (candidates.isEmpty) {
      throw Exception('لا يوجد مصدر تشغيل صالح.');
    }
    Object? lastError;
    for (final candidate in candidates) {
      final controller = VideoPlayerController.networkUrl(
        Uri.parse(candidate.url),
        httpHeaders: candidate.headers,
      );
      try {
        await controller.initialize().timeout(timeout);
        if (controller.value.isInitialized && !controller.value.hasError) {
          return controller;
        }
        lastError = controller.value.errorDescription ?? 'المصدر لم يبدأ التشغيل';
      } catch (error) {
        lastError = error;
      }
      try {
        await controller.dispose();
      } catch (_) {
        // A timed-out platform initialization can already have released its texture.
      }
    }
    throw Exception('تعذر تشغيل جميع المصادر المتاحة (${candidates.length}). $lastError');
  }
}
