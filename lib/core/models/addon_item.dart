class AddonItem {
  const AddonItem({
    required this.name,
    required this.internalName,
    required this.url,
    this.iconUrl = '',
    this.description = '',
    this.version = 1,
    this.language = 'ar',
    this.tvTypes = const [],
    this.authors = const [],
    this.section = 'movies',
    this.repositoryUrl = '',
  });

  final String name;
  final String internalName;
  final String url;
  final String iconUrl;
  final String description;
  final int version;
  final String language;
  final List<String> tvTypes;
  final List<String> authors;
  final String section;
  final String repositoryUrl;

  AddonItem copyWith({
    String? name,
    String? internalName,
    String? url,
    String? iconUrl,
    String? description,
    int? version,
    String? language,
    List<String>? tvTypes,
    List<String>? authors,
    String? section,
    String? repositoryUrl,
  }) {
    return AddonItem(
      name: name ?? this.name,
      internalName: internalName ?? this.internalName,
      url: url ?? this.url,
      iconUrl: iconUrl ?? this.iconUrl,
      description: description ?? this.description,
      version: version ?? this.version,
      language: language ?? this.language,
      tvTypes: tvTypes ?? this.tvTypes,
      authors: authors ?? this.authors,
      section: section ?? this.section,
      repositoryUrl: repositoryUrl ?? this.repositoryUrl,
    );
  }

  factory AddonItem.fromJson(Map<String, dynamic> json) {
    String firstString(List<String> keys, [String fallback = '']) {
      for (final key in keys) {
        final value = json[key];
        if (value is String && value.trim().isNotEmpty) return value.trim();
        if (value is num) return value.toString();
      }
      return fallback;
    }

    List<String> stringList(List<String> keys) {
      for (final key in keys) {
        final value = json[key];
        if (value is String && value.trim().isNotEmpty) {
          return value.split(RegExp(r'[,;]')).map((e) => e.trim()).where((e) => e.isNotEmpty).toList(growable: false);
        }
        if (value is List) {
          return value
              .whereType<String>()
              .map((item) => item.trim())
              .where((item) => item.isNotEmpty)
              .toList(growable: false);
        }
      }
      return const [];
    }

    final types = stringList(const ['tvTypes', 'tv_types', 'types', 'supportedTypes', 'supported_types', 'type']);
    final normalized = types.map((value) => value.split('.').last.toLowerCase().replaceAll(RegExp(r'[ _-]'), '')).toList();
    final section = normalized.any((value) => const {'live', 'livetv', 'tvchannel', 'iptv'}.contains(value))
        ? 'live_tv'
        : normalized.any((value) => const {'tvseries', 'series', 'drama', 'asiandrama', 'anime'}.contains(value))
            ? 'series'
            : 'movies';
    final rawVersion = json['version'] ?? json['pluginVersion'] ?? json['plugin_version'];
    final parsedVersion = rawVersion is num
        ? rawVersion.toInt()
        : int.tryParse(rawVersion?.toString() ?? '') ?? 1;

    return AddonItem(
      name: firstString(const ['name', 'pluginName', 'plugin_name', 'title', 'id']),
      internalName: firstString(const ['internalName', 'internal_name', 'pluginId', 'plugin_id', 'id', 'name']),
      url: firstString(const ['url', 'pluginUrl', 'plugin_url', 'fileUrl', 'file_url', 'downloadUrl', 'download_url']),
      iconUrl: firstString(const ['iconUrl', 'icon_url', 'icon', 'logo', 'posterUrl', 'poster_url']),
      description: firstString(const ['description', 'summary', 'about']),
      version: parsedVersion,
      language: firstString(const ['language', 'lang'], 'ar'),
      tvTypes: types,
      authors: stringList(const ['authors', 'author', 'maintainers']),
      section: section,
    );
  }
}
