import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:sixty_four_tv/data/addon_repository.dart';

void main() {
  test('loads nested pluginLists and resolves relative CS3 URLs', () async {
    final client = MockClient((request) async {
      if (request.url.toString() == 'https://repo.example/index.json') {
        return http.Response(
          jsonEncode({
            'name': 'Root',
            'pluginLists': ['sub/list.json'],
          }),
          200,
        );
      }
      if (request.url.toString() == 'https://repo.example/sub/list.json') {
        return http.Response(
          jsonEncode({
            'plugins': [
              {
                'name': 'Live Provider',
                'internalName': 'LiveProvider',
                'url': '../files/live.cs3',
                'tv_types': ['Live'],
                'version': '3',
              },
            ],
          }),
          200,
        );
      }
      return http.Response('not found', 404);
    });
    final repository = AddonRepository(client: client);

    final items = await repository.fetchCatalog('https://repo.example/index.json');

    expect(items, hasLength(1));
    expect(items.single.name, 'Live Provider');
    expect(items.single.url, 'https://repo.example/files/live.cs3');
    expect(items.single.section, 'live_tv');
    expect(items.single.version, 3);
    expect(items.single.repositoryUrl, 'https://repo.example/sub/list.json');

    repository.dispose();
  });

  test('accepts common catalog field aliases and filters disabled entries', () async {
    final client = MockClient((request) async => http.Response(
          jsonEncode({
            'addons': [
              {
                'plugin_name': 'Series Provider',
                'plugin_url': 'https://cdn.example/series.cs3',
                'tvTypes': ['TvSeries'],
              },
              {
                'name': 'Disabled',
                'url': 'https://cdn.example/disabled.cs3',
                'status': 0,
              },
            ],
          }),
          200,
        ));
    final repository = AddonRepository(client: client);

    final items = await repository.fetchCatalog('https://repo.example/addons.json');

    expect(items, hasLength(1));
    expect(items.single.name, 'Series Provider');
    expect(items.single.section, 'series');

    repository.dispose();
  });
}
