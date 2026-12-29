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

  factory AddonItem.fromJson(Map<String, dynamic> json) {
    final types = (json['tvTypes'] as List<dynamic>? ?? const [])
        .whereType<String>()
        .map((value) => value.trim())
        .where((value) => value.isNotEmpty)
        .toList(growable: false);
    final normalized = types.map((value) => value.toLowerCase()).toList();
    final section = normalized.any((value) => value == 'live' || value == 'tvchannel')
        ? 'live_tv'
        : normalized.any((value) => value == 'tvseries' || value == 'drama' || value == 'asiandrama')
            ? 'series'
            : 'movies';
    return AddonItem(
      name: (json['name'] as String? ?? '').trim(),
      internalName: (json['internalName'] as String? ?? json['name'] as String? ?? '').trim(),
      url: (json['url'] as String? ?? '').trim(),
      iconUrl: (json['iconUrl'] as String? ?? '').trim(),
      description: (json['description'] as String? ?? '').trim(),
      version: json['version'] is num ? (json['version'] as num).toInt() : 1,
      language: (json['language'] as String? ?? 'ar').trim(),
      tvTypes: types,
      authors: (json['authors'] as List<dynamic>? ?? const []).whereType<String>().toList(growable: false),
      section: section,
    );
  }
}
