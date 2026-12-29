import 'package:flutter_test/flutter_test.dart';
import 'package:sixty_four_tv/core/models/addon_item.dart';

void main() {
  test('routes live providers to the Live TV section', () {
    final item = AddonItem.fromJson({
      'name': 'Example Live',
      'internalName': 'example.live',
      'url': 'https://example.org/live.cs3',
      'tvTypes': ['Live'],
    });

    expect(item.section, 'live_tv');
    expect(item.url, 'https://example.org/live.cs3');
  });

  test('routes episodic providers to Series', () {
    final item = AddonItem.fromJson({
      'name': 'Example Series',
      'url': 'https://example.org/series.cs3',
      'tvTypes': ['TvSeries'],
    });

    expect(item.section, 'series');
  });

  test('routes movie-only providers to Movies', () {
    final item = AddonItem.fromJson({
      'name': 'Example Movies',
      'url': 'https://example.org/movies.cs3',
      'tvTypes': ['Movie'],
    });

    expect(item.section, 'movies');
  });

  test('accepts wrapped optional metadata without failing defaults', () {
    final item = AddonItem.fromJson({
      'name': 'Minimal',
      'url': 'https://example.org/minimal.cs3',
    });

    expect(item.internalName, 'Minimal');
    expect(item.language, 'ar');
    expect(item.section, 'movies');
    expect(item.tvTypes, isEmpty);
  });
}
