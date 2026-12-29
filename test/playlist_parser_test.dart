import 'package:flutter_test/flutter_test.dart';
import 'package:sixty_four_tv/data/playlist_parser.dart';

void main() {
  const parser = PlaylistParser();

  test('parses M3U metadata, category groups, logos and channel URLs', () {
    const source = '''
#EXTM3U
#EXTINF:-1 tvg-logo="https://img.example/logo.png" group-title="رياضة",قناة الرياضة
https://stream.example/live.m3u8
#EXTINF:-1 group-title="أخبار",قناة الأخبار
https://stream.example/news
''';
    final items = parser.parse(source);

    expect(items, hasLength(2));
    expect(items.first.title, 'قناة الرياضة');
    expect(items.first.groupName, 'رياضة');
    expect(items.first.logoUrl, 'https://img.example/logo.png');
    expect(items.last.groupName, 'أخبار');
  });

  test('preserves per-channel HTTP headers from M3U options', () {
    const source = '''
#EXTM3U
#EXTINF:-1 group-title="رياضة",قناة محمية
#EXTVLCOPT:http-user-agent=64TV-Test-Agent
#EXTVLCOPT:http-referrer=https://ref.example/
https://stream.example/live.m3u8
''';
    final items = parser.parse(source);

    expect(items, hasLength(1));
    expect(items.single.headers['User-Agent'], '64TV-Test-Agent');
    expect(items.single.headers['Referer'], 'https://ref.example/');
  });

  test('parses JSON HTTP headers from EXTHTTP metadata', () {
    const source = '''
#EXTM3U
#EXTINF:-1,قناة برؤوس JSON
#EXTHTTP:{"User-Agent":"64TV-JSON-Agent","Referer":"https://origin.example/"}
https://stream.example/json.m3u8
''';
    final items = parser.parse(source);

    expect(items, hasLength(1));
    expect(items.single.headers['User-Agent'], '64TV-JSON-Agent');
    expect(items.single.headers['Referer'], 'https://origin.example/');
  });

  test('parses simple text group declarations and URL lines', () {
    const source = '''
[قنوات الجزائر]
القناة الأولى: https://stream.example/one.m3u8
group: رياضة
قناة رياضية,https://stream.example/two
''';
    final items = parser.parse(source);

    expect(items, hasLength(2));
    expect(items.first.groupName, 'قنوات الجزائر');
    expect(items.first.title, 'القناة الأولى');
    expect(items.last.groupName, 'رياضة');
  });

  test('classifies VOD files separately from live streams', () {
    const source = '''
#EXTINF:-1 group-title="أفلام",فيلم تجريبي
https://cdn.example/movie/sample.mp4
#EXTINF:-1 group-title="رياضة",قناة مباشرة
https://cdn.example/live/channel.m3u8
''';
    final items = parser.parse(source);

    expect(items.map((item) => item.category), ['MOVIE', 'LIVE']);
  });
}
