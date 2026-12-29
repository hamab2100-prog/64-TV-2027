class PlaylistItem {
  const PlaylistItem({
    required this.title,
    required this.url,
    this.logoUrl = '',
    this.groupName = 'Other',
    this.category = 'LIVE',
  });

  final String title;
  final String url;
  final String logoUrl;
  final String groupName;
  final String category;
}
