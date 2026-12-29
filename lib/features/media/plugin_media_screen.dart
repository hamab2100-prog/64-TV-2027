// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';

import '../../core/theme/app_colors.dart';
import '../../core/models/stream_candidate.dart';
import '../player/stream_player_screen.dart';

class PluginMediaScreen extends StatefulWidget {
  const PluginMediaScreen({super.key, required this.section, required this.title});
  final String section;
  final String title;

  @override
  State<PluginMediaScreen> createState() => _PluginMediaScreenState();
}

class _PluginMediaScreenState extends State<PluginMediaScreen> {
  static const _channel = MethodChannel('64tv/cs3');
  List<Map<String, dynamic>> _items = const [];
  bool _loading = true;
  String? _error;
  final _searchController = TextEditingController();
  String _query = '';
  int _loadRequestId = 0;
  int _playRequestId = 0;

  List<Map<String, dynamic>> get _visibleItems => _items.where((item) {
    final title = item['title']?.toString() ?? '';
    final category = item['categoryName']?.toString() ?? '';
    final plugin = item['pluginName']?.toString() ?? '';
    final query = _query.trim().toLowerCase();
    return query.isEmpty || title.toLowerCase().contains(query) || category.toLowerCase().contains(query) || plugin.toLowerCase().contains(query);
  }).toList(growable: false);

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void didUpdateWidget(covariant PluginMediaScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.section != widget.section) _load();
  }

  @override
  void dispose() {
    _loadRequestId++;
    _playRequestId++;
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final requestId = ++_loadRequestId;
    setState(() { _loading = true; _error = null; });
    try {
      final result = await _channel.invokeListMethod<dynamic>(
        'listContent',
        {'section': widget.section},
      );
      if (!mounted || requestId != _loadRequestId) return;
      setState(() {
        _items = (result ?? const [])
            .whereType<Map>()
            .map((item) => Map<String, dynamic>.from(item))
            .toList(growable: false);
        _loading = false;
      });
    } on PlatformException catch (error) {
      if (!mounted || requestId != _loadRequestId) return;
      setState(() {
        _loading = false;
        _error = error.message ?? 'تعذر الاتصال بمحرك الإضافات.';
      });
    } catch (error) {
      if (!mounted || requestId != _loadRequestId) return;
      setState(() { _loading = false; _error = error.toString(); });
    }
  }

  Future<void> _openItem(Map<String, dynamic> item) async {
    if (widget.section == 'SERIES') {
      await _showSeries(item);
    } else {
      await _play(item['pluginId']?.toString() ?? '', item['itemUrl']?.toString() ?? '', false,
          item['title']?.toString() ?? '64 TV');
    }
  }

  Future<void> _showSeries(Map<String, dynamic> item) async {
    try {
      final detail = await _channel.invokeMapMethod<String, dynamic>(
        'resolveSeriesDetails',
        {'pluginId': item['pluginId'], 'itemUrl': item['itemUrl']},
      );
      if (!mounted || detail == null) return;
      final seasons = (detail['seasons'] as List<dynamic>? ?? const [])
          .whereType<Map>()
          .map((value) => Map<String, dynamic>.from(value))
          .toList(growable: false);
      await showDialog<void>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          backgroundColor: AppColors.surface,
          title: Text(detail['title']?.toString() ?? item['title']?.toString() ?? 'المسلسل'),
          content: SizedBox(
            width: 520,
            child: SingleChildScrollView(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  if ((detail['plot']?.toString() ?? '').isNotEmpty)
                    Text(detail['plot'].toString(), style: const TextStyle(color: AppColors.muted)),
                  const SizedBox(height: 12),
                  ...seasons.map((season) {
                    final number = season['season']?.toString() ?? '1';
                    final episodes = (season['episodes'] as List<dynamic>? ?? const [])
                        .whereType<Map>()
                        .map((value) => Map<String, dynamic>.from(value))
                        .toList(growable: false);
                    return ExpansionTile(
                      title: Text('الموسم $number'),
                      children: episodes.map((episode) => ListTile(
                        leading: const Icon(Icons.play_circle_outline, color: AppColors.gold),
                        title: Text(episode['title']?.toString() ?? 'حلقة'),
                        subtitle: Text('الحلقة ${episode['episodeNumber'] ?? ''}'),
                        onTap: () {
                          Navigator.pop(dialogContext);
                          _play(
                            item['pluginId']?.toString() ?? '',
                            episode['dataUrl']?.toString() ?? '',
                            true,
                            episode['title']?.toString() ?? 'حلقة',
                          );
                        },
                      )).toList(),
                    );
                  }),
                ],
              ),
            ),
          ),
          actions: [TextButton(onPressed: () => Navigator.pop(dialogContext), child: const Text('إغلاق'))],
        ),
      );
    } on PlatformException catch (error) {
      if (mounted) _message(error.message ?? 'تعذر تحميل تفاصيل المسلسل.');
    } catch (error) {
      if (mounted) _message(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  Future<void> _play(String pluginId, String itemUrl, bool isEpisode, String title) async {
    if (pluginId.isEmpty || itemUrl.isEmpty) {
      _message('بيانات تشغيل هذا العنصر غير مكتملة.');
      return;
    }
    final requestId = ++_playRequestId;
    VideoPlayerController? controller;
    try {
      final result = await _channel.invokeMapMethod<String, dynamic>(
        'resolvePlayableLinks',
        {'pluginId': pluginId, 'itemUrl': itemUrl, 'isEpisodeData': isEpisode},
      );
      if (!mounted || requestId != _playRequestId || result == null) return;
      final url = result['primaryUrl']?.toString();
      final combinedUrl = result['combinedStreamUrl']?.toString() ?? '';
      if ((url?.isNotEmpty ?? false) == false && combinedUrl.isEmpty) {
        throw Exception('لم تُرجع الإضافة رابط تشغيل صالحاً.');
      }
      final rawHeaders = result['headers'];
      final headers = rawHeaders is Map
          ? rawHeaders.map((key, value) => MapEntry(key.toString(), value.toString()))
          : <String, String>{};
      final candidates = StreamCandidate.parse(
        combinedUrl,
        fallbackUrl: url,
        fallbackHeaders: headers,
      );
      final initialized = await StreamCandidate.initializeFirstPlayableResult(candidates);
      final activeController = initialized.controller;
      final activeCandidates = [initialized.candidate, ...candidates.where((item) => !identical(item, initialized.candidate))];
      controller = activeController;
      if (!mounted || requestId != _playRequestId) return;
      await activeController.play();
      if (!mounted) return;
      // Ownership transfers to the player route, which disposes the active controller.
      controller = null;
      await Navigator.of(context).push(MaterialPageRoute<void>(
        builder: (_) => StreamPlayerScreen(
          controller: activeController,
          title: title,
          candidates: activeCandidates,
        ),
      ));
    } on PlatformException catch (error) {
      if (mounted && requestId == _playRequestId) _message(error.message ?? 'تعذر استخراج رابط التشغيل.');
    } catch (error) {
      if (mounted && requestId == _playRequestId) _message(error.toString().replaceFirst('Exception: ', ''));
    } finally {
      await controller?.dispose();
    }
  }
  void _message(String value) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(value)));
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(22, 18, 22, 10),
        child: Row(children: [
          Icon(widget.section == 'MOVIE' ? Icons.movie_rounded : Icons.video_library_rounded,
              color: AppColors.gold, size: 28),
          const SizedBox(width: 12),
          Text(widget.title, style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w800)),
          const Spacer(),
          IconButton(onPressed: _load, tooltip: 'تحديث المحتوى', icon: const Icon(Icons.refresh)),
        ]),
      ),
      Padding(
        padding: const EdgeInsets.symmetric(horizontal: 22, vertical: 6),
        child: TextField(
          controller: _searchController,
          onChanged: (value) => setState(() => _query = value),
          decoration: InputDecoration(
            hintText: widget.section == 'MOVIE' ? 'ابحث عن فيلم...' : 'ابحث عن مسلسل...',
            prefixIcon: const Icon(Icons.search, color: AppColors.gold),
            filled: true,
            fillColor: AppColors.surface,
            isDense: true,
            border: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: BorderSide.none),
          ),
        ),
      ),
      Expanded(
        child: _loading
            ? const Center(child: CircularProgressIndicator(color: AppColors.gold))
            : _error != null
                ? Center(child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(mainAxisSize: MainAxisSize.min, children: [
                      Text(_error!, textAlign: TextAlign.center, style: const TextStyle(color: AppColors.muted)),
                      const SizedBox(height: 12),
                      FilledButton(onPressed: _load, child: const Text('إعادة المحاولة')),
                    ]),
                  ))
                : _items.isEmpty
                    ? Center(child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Column(mainAxisSize: MainAxisSize.min, children: [
                          const Icon(Icons.extension_off_rounded, color: AppColors.gold, size: 42),
                          const SizedBox(height: 12),
                          const Text('لا يوجد محتوى حالياً', style: TextStyle(fontSize: 19, fontWeight: FontWeight.bold)),
                          const SizedBox(height: 8),
                          const Text('أضف مستودع CS3 من غرفة الإدارة، ثم افحص الإضافة ووافق عليها وشغّلها لعرض محتواها هنا.',
                              textAlign: TextAlign.center, style: TextStyle(color: AppColors.muted)),
                          const SizedBox(height: 14),
                          FilledButton(onPressed: _load, child: const Text('إعادة تحميل')),
                        ]),
                      ))
                    : _visibleItems.isEmpty
                    ? const Center(child: Text('لا توجد نتائج مطابقة لبحثك.', style: TextStyle(color: AppColors.muted)))
                    : LayoutBuilder(builder: (context, constraints) {
                        final columns = constraints.maxWidth > 1000 ? 5 : constraints.maxWidth > 650 ? 4 : 2;
                        return GridView.builder(
                          padding: const EdgeInsets.all(18),
                          itemCount: _visibleItems.length,
                          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                            crossAxisCount: columns,
                            crossAxisSpacing: 14,
                            mainAxisSpacing: 14,
                            childAspectRatio: .68,
                          ),
                          itemBuilder: (context, index) {
                            final item = _visibleItems[index];
                            final poster = item['posterUrl']?.toString() ?? '';
                            final metadata = <String>[
                              item['categoryName']?.toString() ?? '',
                              item['year']?.toString() ?? '',
                              item['rating'] == null ? '' : '★ ${item['rating']}',
                            ].where((value) => value.trim().isNotEmpty).join(' • ');
                            return _MediaCard(
                              title: item['title']?.toString() ?? 'بدون عنوان',
                              subtitle: metadata.isNotEmpty ? metadata : (item['pluginName']?.toString() ?? ''),
                              poster: poster,
                              autofocus: index == 0,
                              onTap: () => _openItem(item),
                            );
                          },
                        );
                      }),
      ),
    ],
  );
}

class _MediaCard extends StatefulWidget {
  const _MediaCard({required this.title, required this.subtitle, required this.poster, required this.onTap, this.autofocus = false});
  final String title;
  final String subtitle;
  final String poster;
  final VoidCallback onTap;
  final bool autofocus;

  @override
  State<_MediaCard> createState() => _MediaCardState();
}

class _MediaCardState extends State<_MediaCard> {
  bool _focused = false;

  @override
  Widget build(BuildContext context) => AnimatedScale(
    scale: _focused ? 1.04 : 1,
    duration: const Duration(milliseconds: 160),
    child: Focus(
      autofocus: widget.autofocus,
      onFocusChange: (value) => setState(() => _focused = value),
      child: InkWell(
        onTap: widget.onTap,
        borderRadius: BorderRadius.circular(14),
        child: Container(
          decoration: BoxDecoration(
            color: AppColors.surface,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(color: const Color(0xFF35312A), width: 1),
             boxShadow: _focused ? [BoxShadow(color: AppColors.gold.withValues(alpha: .24), blurRadius: 20, offset: const Offset(0, 7))] : const [],
          ),
          clipBehavior: Clip.antiAlias,
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Expanded(
              child: widget.poster.isEmpty
                  ? const ColoredBox(color: AppColors.surfaceRaised, child: Center(child: Icon(Icons.movie_rounded, color: AppColors.gold, size: 40)))
                  : Image.network(widget.poster, fit: BoxFit.cover,
                      errorBuilder: (_, __, ___) => const ColoredBox(color: AppColors.surfaceRaised, child: Center(child: Icon(Icons.movie_rounded, color: AppColors.gold, size: 40)))),
            ),
            Padding(
              padding: const EdgeInsets.all(10),
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(widget.title, maxLines: 2, overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontWeight: FontWeight.bold)),
                const SizedBox(height: 4),
                Text(widget.subtitle, maxLines: 1, overflow: TextOverflow.ellipsis,
                    style: const TextStyle(color: AppColors.muted, fontSize: 11)),
              ]),
            ),
          ]),
        ),
      ),
    ),
  );
}

class _PluginVideoPlayer extends StatelessWidget {
  const _PluginVideoPlayer({required this.controller, required this.title});
  final VideoPlayerController controller;
  final String title;

  String _format(Duration value) {
    final minutes = value.inMinutes.remainder(60).toString().padLeft(2, '0');
    final seconds = value.inSeconds.remainder(60).toString().padLeft(2, '0');
    return value.inHours > 0 ? '${value.inHours}:$minutes:$seconds' : '$minutes:$seconds';
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: Colors.black,
    body: SafeArea(child: Stack(children: [
      Center(child: controller.value.isInitialized
          ? AspectRatio(aspectRatio: controller.value.aspectRatio == 0 ? 16 / 9 : controller.value.aspectRatio,
              child: VideoPlayer(controller))
          : const CircularProgressIndicator(color: AppColors.gold)),
      Positioned(top: 10, right: 10, child: IconButton.filledTonal(
        autofocus: true,
        onPressed: () => Navigator.pop(context),
        icon: const Icon(Icons.close_rounded),
      )),
      Positioned(left: 16, right: 16, bottom: 12, child: ValueListenableBuilder<VideoPlayerValue>(
        valueListenable: controller,
        builder: (context, value, _) => Column(mainAxisSize: MainAxisSize.min, children: [
          Row(children: [
            Expanded(child: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis,
                style: const TextStyle(color: Colors.white, fontWeight: FontWeight.bold))),
            IconButton(onPressed: () => controller.seekTo(Duration(milliseconds: (value.position.inMilliseconds - 10000).clamp(0, value.duration.inMilliseconds).toInt())),
              color: Colors.white, icon: const Icon(Icons.replay_10_rounded)),
            IconButton.filled(
              onPressed: () => value.isPlaying ? controller.pause() : controller.play(),
              style: IconButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
              icon: Icon(value.isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded),
            ),
            IconButton(onPressed: () => controller.seekTo(Duration(milliseconds: (value.position.inMilliseconds + 10000).clamp(0, value.duration.inMilliseconds).toInt())),
              color: Colors.white, icon: const Icon(Icons.forward_10_rounded)),
          ]),
          Row(children: [
            Text(_format(value.position), style: const TextStyle(color: Colors.white70, fontSize: 11)),
            Expanded(child: Slider(
              value: value.duration.inMilliseconds <= 0
                  ? 0
                  : value.position.inMilliseconds.clamp(0, value.duration.inMilliseconds).toDouble(),
              max: value.duration.inMilliseconds <= 0 ? 1 : value.duration.inMilliseconds.toDouble(),
              activeColor: AppColors.gold,
              onChanged: value.duration.inMilliseconds <= 0
                  ? null
                  : (position) => controller.seekTo(Duration(milliseconds: position.round())),
            )),
            Text(_format(value.duration), style: const TextStyle(color: Colors.white70, fontSize: 11)),
          ]),
        ]),
      )),
    ])),
  );
}
