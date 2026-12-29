// ignore_for_file: deprecated_member_use

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:video_player/video_player.dart';

import '../../core/models/stream_candidate.dart';
import '../../core/theme/app_colors.dart';

class StreamPlayerScreen extends StatefulWidget {
  const StreamPlayerScreen({
    super.key,
    required this.controller,
    required this.title,
    required this.candidates,
    this.onControllerChanged,
    this.disposeOnClose = true,
  });

  final VideoPlayerController controller;
  final String title;
  final List<StreamCandidate> candidates;
  final ValueChanged<VideoPlayerController>? onControllerChanged;
  final bool disposeOnClose;

  @override
  State<StreamPlayerScreen> createState() => _StreamPlayerScreenState();
}

class _StreamPlayerScreenState extends State<StreamPlayerScreen> {
  late VideoPlayerController _controller;
  List<StreamQualityOption> _qualities = const [];
  String? _selectedQuality;
  bool _switchingQuality = false;

  @override
  void initState() {
    super.initState();
    _controller = widget.controller;
    _discoverQualities();
  }

  Future<void> _discoverQualities() async {
    if (widget.candidates.isEmpty) {
      return;
    }
    final found = await StreamQualityDiscovery.discover(widget.candidates.first);
    if (mounted) {
      setState(() {
        _qualities = found;
        _selectedQuality ??= found.first.label;
      });
    }
  }

  Future<void> _selectQuality(StreamQualityOption quality) async {
    if (_switchingQuality || _selectedQuality == quality.label) return;
    final source = widget.candidates.first;
    final old = _controller;
    final wasPlaying = old.value.isPlaying;
    final oldPosition = old.value.position;
    setState(() => _switchingQuality = true);
    VideoPlayerController? replacement;
    try {
      replacement = VideoPlayerController.networkUrl(
        Uri.parse(quality.url),
        httpHeaders: source.headers,
      );
      await replacement.initialize().timeout(const Duration(seconds: 30));
      if (!replacement.value.isInitialized || replacement.value.hasError) {
        throw Exception(replacement.value.errorDescription ?? 'تعذر فتح الجودة المحددة.');
      }
      if (replacement.value.duration > Duration.zero && oldPosition > Duration.zero) {
        final target = oldPosition < replacement.value.duration ? oldPosition : replacement.value.duration;
        await replacement.seekTo(target);
      }
      if (wasPlaying) await replacement.play();
      if (!mounted) {
        await replacement.dispose();
        return;
      }
      setState(() {
        _controller = replacement!;
        _selectedQuality = quality.label;
        _switchingQuality = false;
      });
      widget.onControllerChanged?.call(replacement);
      await old.dispose();
    } catch (error) {
      await replacement?.dispose();
      if (mounted) {
        setState(() => _switchingQuality = false);
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('تعذر تغيير الجودة: $error')),
        );
      }
    }
  }

  String _format(Duration value) {
    final minutes = value.inMinutes.remainder(60).toString().padLeft(2, '0');
    final seconds = value.inSeconds.remainder(60).toString().padLeft(2, '0');
    return value.inHours > 0 ? '${value.inHours}:$minutes:$seconds' : '$minutes:$seconds';
  }

  @override
  void dispose() {
    if (widget.disposeOnClose) unawaited(_controller.dispose());
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: Colors.black,
    body: SafeArea(child: Stack(children: [
      Center(child: _controller.value.isInitialized
          ? AspectRatio(
              aspectRatio: _controller.value.aspectRatio == 0 ? 16 / 9 : _controller.value.aspectRatio,
              child: VideoPlayer(_controller),
            )
          : const CircularProgressIndicator(color: AppColors.gold)),
      Positioned(top: 10, right: 10, child: IconButton.filledTonal(
        autofocus: true,
        onPressed: () => Navigator.pop(context),
        icon: const Icon(Icons.close_rounded),
      )),
      Positioned(left: 16, right: 16, bottom: 12, child: ValueListenableBuilder<VideoPlayerValue>(
        valueListenable: _controller,
        builder: (context, value, _) => Column(mainAxisSize: MainAxisSize.min, children: [
          Row(children: [
            Expanded(child: Text(widget.title, maxLines: 1, overflow: TextOverflow.ellipsis,
                style: const TextStyle(color: Colors.white, fontWeight: FontWeight.bold))),
            if (_qualities.length > 1)
              PopupMenuButton<StreamQualityOption>(
                tooltip: 'تغيير جودة البث',
                initialValue: _qualities.firstWhere(
                  (item) => item.label == _selectedQuality,
                  orElse: () => _qualities.first,
                ),
                onSelected: _selectQuality,
                itemBuilder: (_) => _qualities.map((item) => PopupMenuItem(
                  value: item,
                  child: Row(children: [
                    const Icon(Icons.high_quality_outlined, size: 18),
                    const SizedBox(width: 8),
                    Text(item.label),
                    if (item.label == _selectedQuality) ...[
                      const SizedBox(width: 8),
                      const Icon(Icons.check, color: AppColors.gold, size: 18),
                    ],
                  ]),
                )).toList(),
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                  child: Row(children: [
                    const Icon(Icons.high_quality, color: AppColors.gold),
                    const SizedBox(width: 4),
                    Text(_selectedQuality ?? 'الجودة', style: const TextStyle(color: Colors.white)),
                  ]),
                ),
              )
            else
              const Tooltip(message: 'لا توجد جودات بديلة في رابط البث', child: Icon(Icons.high_quality_outlined, color: Colors.white54)),
            IconButton(onPressed: () => _controller.seekTo(Duration(milliseconds:
                (value.position.inMilliseconds - 10000).clamp(0, value.duration.inMilliseconds).toInt())),
              color: Colors.white, icon: const Icon(Icons.replay_10_rounded)),
            IconButton.filled(
              onPressed: () => value.isPlaying ? _controller.pause() : _controller.play(),
              style: IconButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
              icon: Icon(value.isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded),
            ),
            IconButton(onPressed: () => _controller.seekTo(Duration(milliseconds:
                (value.position.inMilliseconds + 10000).clamp(0, value.duration.inMilliseconds).toInt())),
              color: Colors.white, icon: const Icon(Icons.forward_10_rounded)),
          ]),
          if (value.duration > Duration.zero)
            Row(children: [
              Text(_format(value.position), style: const TextStyle(color: Colors.white70, fontSize: 11)),
              Expanded(child: Slider(
                value: value.position.inMilliseconds.clamp(0, value.duration.inMilliseconds).toDouble(),
                max: value.duration.inMilliseconds.toDouble(),
                activeColor: AppColors.gold,
                onChanged: (position) => _controller.seekTo(Duration(milliseconds: position.round())),
              )),
              Text(_format(value.duration), style: const TextStyle(color: Colors.white70, fontSize: 11)),
            ]),
          if (_switchingQuality)
            const LinearProgressIndicator(minHeight: 2, color: AppColors.gold, backgroundColor: Colors.white12),
        ]),
      )),
    ])),
  );
}
