import 'package:flutter_test/flutter_test.dart';

import '../lib/core/models/stream_candidate.dart';

void main() {
  test('parses multiple CS3 stream servers and per-server headers', () {
    final candidates = StreamCandidate.parse(
      'https://one.example/master.m3u8|Referer=https%3A%2F%2Fsite.example%2F&User-Agent=Agent%2F1'
      '|https://two.example/master.m3u8|Origin=https%3A%2F%2Fsite.example',
      fallbackHeaders: const {'Authorization': 'primary-token'},
    );

    expect(candidates, hasLength(2));
    expect(candidates[0].url, 'https://one.example/master.m3u8');
    expect(candidates[0].headers['Referer'], 'https://site.example/');
    expect(candidates[0].headers['User-Agent'], 'Agent/1');
    expect(candidates[0].headers['Authorization'], 'primary-token');
    expect(candidates[1].url, 'https://two.example/master.m3u8');
    expect(candidates[1].headers['Origin'], 'https://site.example');
    expect(candidates[1].headers.containsKey('Authorization'), isFalse);
  });

  test('keeps the same URL when server headers differ', () {
    final candidates = StreamCandidate.parse(
      'https://same.example/live.m3u8|Referer=https%3A%2F%2Fone.example'
      '|https://same.example/live.m3u8|Referer=https%3A%2F%2Ftwo.example',
    );

    expect(candidates, hasLength(2));
    expect(candidates[0].headers['Referer'], 'https://one.example');
    expect(candidates[1].headers['Referer'], 'https://two.example');
  });

  test('uses primary URL and headers when combined URL is empty', () {
    final candidates = StreamCandidate.parse(
      '',
      fallbackUrl: 'https://fallback.example/live.m3u8',
      fallbackHeaders: const {'Referer': 'https://source.example'},
    );

    expect(candidates, hasLength(1));
    expect(candidates.single.url, 'https://fallback.example/live.m3u8');
    expect(candidates.single.headers['Referer'], 'https://source.example');
  });

  test('ignores invalid URL and empty header fragments', () {
    final candidates = StreamCandidate.parse(
      'not-a-url|https://valid.example/live.m3u8|bad-header',
    );

    expect(candidates, hasLength(1));
    expect(candidates.single.url, 'https://valid.example/live.m3u8');
    expect(candidates.single.headers, isEmpty);
  });
}


  test('discovers HLS variants, resolves relative URLs and sorts highest first', () {
    final options = StreamQualityDiscovery.parseMasterPlaylist(
      '#EXTM3U\\r\\n'
      '#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=640x360\\r\\nlow/index.m3u8\\r\\n'
      '#EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1920x1080\\r\\nhigh/index.m3u8\\r\\n'
      '#EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720\\r\\nmid/index.m3u8\\r\\n',
      Uri.parse('https://cdn.example/live/master.m3u8'),
    );

    expect(options.map((item) => item.label).toList(), ['تلقائي', '1080p', '720p', '360p']);
    expect(options[1].url, 'https://cdn.example/live/high/index.m3u8');
    expect(options[1].bandwidth, 2800000);
  });

  test('returns only automatic quality for a media playlist', () {
    final options = StreamQualityDiscovery.parseMasterPlaylist(
      '#EXTM3U\\n#EXTINF:6.0,\\nsegment.ts\\n#EXT-X-ENDLIST',
      Uri.parse('https://cdn.example/live/index.m3u8'),
    );
    expect(options, hasLength(1));
    expect(options.single.isAuto, isTrue);
  });
