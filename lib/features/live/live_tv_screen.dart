import 'dart:async';

// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:video_player/video_player.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/models/playlist_item.dart';
import '../../core/models/stream_candidate.dart';
import '../../data/playlist_repository.dart';
import '../../core/theme/app_colors.dart';

class LiveTvScreen extends StatefulWidget {
  const LiveTvScreen({super.key});

  @override
  State<LiveTvScreen> createState() => _LiveTvScreenState();
}

class _LiveTvScreenState extends State<LiveTvScreen> {
  static const _cs3 = MethodChannel('64tv/cs3');
  final _repository = PlaylistRepository();
  List<PlaylistItem> _channels = const [];
  String? _selectedGroup;
  PlaylistItem? _selectedChannel;
  VideoPlayerController? _player;
  final FocusNode _firstChannelFocus = FocusNode(debugLabel: 'first-live-channel');
  bool _loading = true;
  int _playRequestId = 0;
  int _loadRequestId = 0;
  String? _error;

  List<String> get _groups => _channels.map((e) => e.groupName).toSet().toList();

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final requestId = ++_loadRequestId;
    setState(() { _loading = true; _error = null; });
    try {
      final prefs = await SharedPreferences.getInstance();
      if (!mounted || requestId != _loadRequestId) return;
      final configuredUrl = prefs.getString('64tv.live_playlist_url');
      final localChannels = await _repository.fetchLiveChannels(sourceUrl: configuredUrl);
      List<PlaylistItem> pluginChannels = const [];
      try {
        final result = await _cs3.invokeListMethod<dynamic>('listContent', {'section': 'LIVE'});
        pluginChannels = (result ?? const [])
            .whereType<Map>()
            .map((raw) {
              final item = Map<String, dynamic>.from(raw);
              final itemUrl = item['itemUrl']?.toString() ?? '';
              final pluginId = item['pluginId']?.toString() ?? '';
              return PlaylistItem(
                title: item['title']?.toString() ?? 'قناة',
                url: itemUrl,
                pluginItemUrl: itemUrl,
                pluginId: pluginId,
                logoUrl: item['posterUrl']?.toString() ?? '',
                groupName: (item['categoryName']?.toString().trim().isNotEmpty == true)
                    ? item['categoryName'].toString()
                    : (item['pluginName']?.toString() ?? 'إضافات CS3'),
                category: 'LIVE',
              );
            })
            .where((item) => item.url.isNotEmpty && (item.pluginId?.isNotEmpty ?? false))
            .toList(growable: false);
      } catch (_) {
        // Keep the public playlist usable if the optional native CS3 bridge is unavailable.
      }
      final channels = [...localChannels, ...pluginChannels];
      if (!mounted || requestId != _loadRequestId) return;
      setState(() {
        _channels = channels;
        _selectedGroup = channels.isEmpty ? null : channels.first.groupName;
        _loading = false;
        _error = channels.isEmpty ? 'لم يتم العثور على قنوات في القائمة أو إضافات البث.' : null;
      });
      if (channels.isNotEmpty) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (mounted) _firstChannelFocus.requestFocus();
        });
      }
    } catch (error) {
      if (!mounted || requestId != _loadRequestId) return;
      setState(() {
        _loading = false;
        _error = error.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _play(PlaylistItem channel) async {
    if (_selectedChannel?.url == channel.url &&
        _selectedChannel?.pluginId == channel.pluginId && _player != null) {
      _openFullScreen();
      return;
    }
    final requestId = ++_playRequestId;
    final old = _player;
    setState(() {
      _selectedChannel = channel;
      _player = null;
      _error = null;
    });
    try {
      await old?.dispose();
    } catch (_) {
      // A replaced stream may already have been disposed by its own route lifecycle.
    }
    if (!mounted || requestId != _playRequestId) return;
    VideoPlayerController? controller;
    var published = false;
    try {
      var combinedStreamUrl = channel.url;
      String? primaryUrl = channel.url;
      var headers = Map<String, String>.from(channel.headers);
      if (channel.pluginId != null) {
        final playback = await _cs3.invokeMapMethod<String, dynamic>(
          'resolvePlayableLinks',
          {
            'pluginId': channel.pluginId,
            'itemUrl': channel.pluginItemUrl ?? channel.url,
            'isEpisodeData': false,
          },
        );
        combinedStreamUrl = playback?['combinedStreamUrl']?.toString() ?? '';
        primaryUrl = playback?['primaryUrl']?.toString();
        final rawHeaders = playback?['headers'];
        if (rawHeaders is Map) {
          headers.addAll(rawHeaders.map((key, value) => MapEntry(key.toString(), value.toString())));
        }
        if ((primaryUrl?.isNotEmpty ?? false) == false && combinedStreamUrl.isEmpty) {
          throw Exception('لم تُرجع إضافة البث رابطاً صالحاً.');
        }
      }
      if (!mounted || requestId != _playRequestId) return;
      final candidates = StreamCandidate.parse(
        combinedStreamUrl,
        fallbackUrl: primaryUrl,
        fallbackHeaders: headers,
      );
      final activeController = await StreamCandidate.initializeFirstPlayable(candidates);
      controller = activeController;
      if (!mounted || requestId != _playRequestId) {
        await activeController.dispose();
        return;
      }
      setState(() => _player = activeController);
      published = true;
      await activeController.play();
      if (mounted && requestId == _playRequestId) setState(() {});
    } catch (error) {
      if (requestId != _playRequestId) {
        if (!published) await controller?.dispose();
        return;
      }
      if (mounted) setState(() { _player = null; _error = 'تعذر تشغيل القناة: $error'; });
      await controller?.dispose();
    }
  }
  @override
  void dispose() {
    _loadRequestId++;
    _playRequestId++;
    _repository.dispose();
    final player = _player;
    if (player != null) unawaited(player.dispose());
    _firstChannelFocus.dispose();
    super.dispose();
  }

  Future<void> _openFullScreen() async {
    final controller = _player;
    if (controller == null) return;
    await Navigator.of(context).push(PageRouteBuilder<void>(
      transitionDuration: const Duration(milliseconds: 280),
      reverseTransitionDuration: const Duration(milliseconds: 220),
      pageBuilder: (_, animation, __) => _FullScreenLivePlayer(
        controller: controller,
        title: _selectedChannel?.title ?? '64 TV',
      ),
      transitionsBuilder: (_, animation, __, child) => FadeTransition(
        opacity: animation,
        child: ScaleTransition(
          scale: Tween<double>(begin: .94, end: 1).animate(
            CurvedAnimation(parent: animation, curve: Curves.easeOutCubic),
          ),
          child: child,
        ),
      ),
    ));
  }

  @override
  Widget build(BuildContext context) {
    final group = _selectedGroup;
    final visibleChannels = _channels.where((e) => e.groupName == group).toList();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(22, 18, 22, 10),
          child: Row(children: [
            const Icon(Icons.live_tv_rounded, color: AppColors.gold, size: 28),
            const SizedBox(width: 12),
            const Text('البث المباشر', style: TextStyle(fontSize: 24, fontWeight: FontWeight.w800)),
            const Spacer(),
            IconButton(onPressed: _load, tooltip: 'تحديث القائمة', icon: const Icon(Icons.refresh)),
          ]),
        ),
        if (_loading) const Expanded(child: Center(child: CircularProgressIndicator(color: AppColors.gold)))
        else if (_error != null && _channels.isEmpty)
          Expanded(child: Center(child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.cloud_off_rounded, size: 42, color: AppColors.gold),
              const SizedBox(height: 14),
              Text(_error!, textAlign: TextAlign.center, style: const TextStyle(color: AppColors.muted)),
              const SizedBox(height: 14),
              FilledButton(onPressed: _load, child: const Text('إعادة المحاولة')),
            ]),
          )))
        else
          Expanded(
            child: LayoutBuilder(builder: (context, constraints) {
              final wide = constraints.maxWidth > 760;
              return Row(children: [
                SizedBox(
                  width: wide ? 230 : 145,
                  child: _panel(
                    title: 'التصنيفات',
                    child: ListView.builder(
                      itemCount: _groups.length,
                      itemBuilder: (context, index) {
                        final name = _groups[index];
                        final selected = name == _selectedGroup;
                        return _focusTile(
                          selected: selected,
                          title: name,
                          onPressed: () {
                            setState(() => _selectedGroup = name);
                            WidgetsBinding.instance.addPostFrameCallback((_) {
                              if (mounted) _firstChannelFocus.requestFocus();
                            });
                          },
                        );
                      },
                    ),
                  ),
                ),
                Expanded(
                  child: _panel(
                    title: 'القنوات • ${visibleChannels.length}',
                    child: ListView.builder(
                      itemCount: visibleChannels.length,
                      itemBuilder: (context, index) {
                        final channel = visibleChannels[index];
                        final selected = channel.url == _selectedChannel?.url && channel.pluginId == _selectedChannel?.pluginId;
                        return _focusTile(
                          selected: selected,
                          title: channel.title,
                          subtitle: channel.groupName,
                          imageUrl: channel.logoUrl,
                          focusNode: index == 0 ? _firstChannelFocus : null,
                          onPressed: () => _play(channel),
                        );
                      },
                    ),
                  ),
                ),
              ]);
            }),
          ),
        if (_error != null && _channels.isNotEmpty)
          Padding(padding: const EdgeInsets.symmetric(horizontal: 18), child: Text(_error!, style: const TextStyle(color: Colors.orangeAccent))),
        if (_player != null && _selectedChannel != null)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 14),
            child: Row(children: [
              SizedBox(
                width: MediaQuery.sizeOf(context).width < 520 ? 104 : 150,
                height: MediaQuery.sizeOf(context).width < 520 ? 60 : 84,
                child: _videoSurface(_player!),
              ),
              const SizedBox(width: 14),
              Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(_selectedChannel!.title, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.bold)),
                const Text('اضغط OK على القناة نفسها لتوسيع المشغل', style: TextStyle(color: AppColors.muted, fontSize: 12)),
              ])),
              ValueListenableBuilder<VideoPlayerValue>(
                valueListenable: _player!,
                builder: (context, value, _) => IconButton(
                  onPressed: () => value.isPlaying ? _player!.pause() : _player!.play(),
                  icon: Icon(value.isPlaying ? Icons.pause : Icons.play_arrow),
                ),
              ),
              IconButton(onPressed: _openFullScreen, icon: const Icon(Icons.fullscreen)),
            ]),
          ),
      ],
    );
  }

  Widget _panel({required String title, required Widget child}) => Container(
    margin: const EdgeInsets.all(8),
    decoration: BoxDecoration(color: AppColors.surface, borderRadius: BorderRadius.circular(18), border: Border.all(color: const Color(0xFF37332A))),
    child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Padding(padding: const EdgeInsets.all(14), child: Text(title, style: const TextStyle(color: AppColors.goldBright, fontWeight: FontWeight.bold))),
      const Divider(height: 1, color: Color(0xFF35312A)),
      Expanded(child: child),
    ]),
  );

  Widget _focusTile({required bool selected, required String title, String? subtitle, String? imageUrl, FocusNode? focusNode, required VoidCallback onPressed}) =>
      Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
        child: Focus(
          focusNode: focusNode,
          onFocusChange: (_) => setState(() {}),
          onKeyEvent: (node, event) {
            if (event is KeyDownEvent &&
                (event.logicalKey == LogicalKeyboardKey.enter ||
                 event.logicalKey == LogicalKeyboardKey.select)) {
              onPressed();
              return KeyEventResult.handled;
            }
            return KeyEventResult.ignored;
          },
          child: Builder(builder: (context) {
            final focused = Focus.of(context).hasFocus;
            return AnimatedScale(
              scale: focused ? 1.035 : 1,
              duration: const Duration(milliseconds: 150),
              child: Transform(
                alignment: Alignment.center,
                transform: Matrix4.identity()
                  ..setEntry(3, 2, .001)
                  ..rotateY(focused ? -0.035 : 0),
                child: Material(
                  color: selected || focused ? AppColors.gold.withValues(alpha: .16) : Colors.transparent,
                  borderRadius: BorderRadius.circular(12),
                  child: InkWell(
                  canRequestFocus: false,
                  onTap: onPressed,
                  borderRadius: BorderRadius.circular(12),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 13),
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(color: Colors.transparent),
                      boxShadow: focused
                          ? [BoxShadow(color: AppColors.gold.withValues(alpha: .22), blurRadius: 18, offset: const Offset(0, 6))]
                          : const [],
                    ),
                    child: Row(children: [
                      if (imageUrl != null && imageUrl.isNotEmpty) ...[
                        ClipRRect(
                          borderRadius: BorderRadius.circular(8),
                          child: Image.network(
                            imageUrl,
                            width: 42,
                            height: 42,
                            fit: BoxFit.contain,
                            errorBuilder: (_, __, ___) => const SizedBox(
                              width: 42,
                              height: 42,
                              child: Icon(Icons.live_tv_rounded, color: AppColors.gold),
                            ),
                          ),
                        ),
                        const SizedBox(width: 10),
                      ],
                      Expanded(child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Text(title, maxLines: 2, overflow: TextOverflow.ellipsis, style: TextStyle(fontWeight: FontWeight.w700, color: selected || focused ? AppColors.goldBright : AppColors.text)),
                          if (subtitle != null) Text(subtitle, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(color: AppColors.muted, fontSize: 11)),
                        ],
                      )),
                    ]),
                  ),
                ),
              ),
              ),
            );
          }),
        ),
      );

  Widget _videoSurface(VideoPlayerController controller) {
    if (!controller.value.isInitialized) {
      return const ColoredBox(color: Colors.black, child: Center(child: CircularProgressIndicator(color: AppColors.gold)));
    }
    return AspectRatio(
      aspectRatio: controller.value.aspectRatio == 0 ? 16 / 9 : controller.value.aspectRatio,
      child: VideoPlayer(controller),
    );
  }
}


class _FullScreenLivePlayer extends StatelessWidget {
  const _FullScreenLivePlayer({required this.controller, required this.title});

  final VideoPlayerController controller;
  final String title;

  @override
  Widget build(BuildContext context) => Scaffold(
        backgroundColor: Colors.black,
        body: SafeArea(
          child: Stack(
            children: [
              Center(
                child: controller.value.isInitialized
                    ? AspectRatio(
                        aspectRatio: controller.value.aspectRatio == 0 ? 16 / 9 : controller.value.aspectRatio,
                        child: VideoPlayer(controller),
                      )
                    : const CircularProgressIndicator(color: AppColors.gold),
              ),
              Positioned(
                top: 12,
                right: 12,
                child: IconButton.filledTonal(
                  autofocus: true,
                  onPressed: () => Navigator.of(context).pop(),
                  icon: const Icon(Icons.close_rounded),
                ),
              ),
              Positioned(
                left: 16,
                right: 16,
                bottom: 16,
                child: Row(
                  children: [
                    Expanded(child: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.bold))),
                    ValueListenableBuilder<VideoPlayerValue>(
                      valueListenable: controller,
                      builder: (context, value, _) => IconButton.filled(
                        onPressed: () => value.isPlaying ? controller.pause() : controller.play(),
                        style: IconButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
                        icon: Icon(value.isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      );
}
