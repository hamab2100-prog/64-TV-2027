// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/theme/app_colors.dart';
import '../../data/playlist_repository.dart';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key, required this.onOpenAdmin});
  final VoidCallback onOpenAdmin;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  static const _startOptions = <String, String>{
    'home': 'الرئيسية',
    'live': 'البث المباشر',
    'movies': 'الأفلام',
    'series': 'المسلسلات',
    'quran': 'القرآن الكريم',
  };

  String _startSection = 'home';
  String _version = '...';
  bool _loading = true;
  final _playlistController = TextEditingController(text: PlaylistRepository.defaultPlaylistUrl);

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final prefs = await SharedPreferences.getInstance();
    final package = await PackageInfo.fromPlatform();
    if (!mounted) return;
    setState(() {
      final savedSection = prefs.getString('64tv.start_section');
      _startSection = _startOptions.containsKey(savedSection) ? savedSection! : 'home';
      _version = '${package.version}+${package.buildNumber}';
      _playlistController.text = prefs.getString('64tv.live_playlist_url') ?? PlaylistRepository.defaultPlaylistUrl;
      _loading = false;
    });
  }

  @override
  void dispose() {
    _playlistController.dispose();
    super.dispose();
  }

  Future<void> _savePlaylistUrl() async {
    final uri = Uri.tryParse(_playlistController.text.trim());
    if (uri == null || (uri.scheme != 'https' && uri.scheme != 'http') || uri.host.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('أدخل رابط HTTP أو HTTPS صالحاً.')));
      return;
    }
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('64tv.live_playlist_url', uri.toString());
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('تم حفظ مصدر قائمة البث. سيُستخدم عند تحديث القنوات.')));
    }
  }

  Future<void> _saveStartSection(String? value) async {
    if (value == null || !_startOptions.containsKey(value)) return;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('64tv.start_section', value);
    if (mounted) setState(() => _startSection = value);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('الإعدادات'),
      foregroundColor: AppColors.goldBright,
      backgroundColor: AppColors.background,
    ),
    body: SafeArea(
      child: ListView(
        padding: const EdgeInsets.all(18),
        children: [
          _panel(
            icon: Icons.home_rounded,
            title: 'صفحة بدء التشغيل',
            child: _loading
                ? const LinearProgressIndicator(color: AppColors.gold)
                : DropdownButtonFormField<String>(
                    value: _startSection,
                    dropdownColor: AppColors.surface,
                    decoration: const InputDecoration(
                      labelText: 'افتح التطبيق على',
                      border: OutlineInputBorder(),
                    ),
                    items: _startOptions.entries.map((entry) => DropdownMenuItem(
                      value: entry.key,
                      child: Text(entry.value),
                    )).toList(),
                    onChanged: _saveStartSection,
                  ),
          ),
          const SizedBox(height: 12),
          _panel(
            icon: Icons.live_tv_rounded,
            title: 'مصدر قائمة البث المباشر',
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              TextField(
                controller: _playlistController,
                textDirection: TextDirection.ltr,
                decoration: const InputDecoration(
                  labelText: 'رابط ملف text.txt أو M3U',
                  border: OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 8),
              const Text('ملاحظة: روابط HTTP غير مشفرة؛ استخدم HTTPS متى كان متاحاً.', style: TextStyle(color: AppColors.muted, fontSize: 11)),
              const SizedBox(height: 10),
              Align(
                alignment: Alignment.centerLeft,
                child: FilledButton(
                  style: FilledButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
                  onPressed: _savePlaylistUrl,
                  child: const Text('حفظ مصدر البث'),
                ),
              ),
            ]),
          ),
          const SizedBox(height: 12),
          _panel(
            icon: Icons.tune_rounded,
            title: 'إدارة التطبيق',
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              ListTile(
                contentPadding: EdgeInsets.zero,
                leading: const Icon(Icons.extension_rounded, color: AppColors.gold),
                title: const Text('غرفة الإدارة'),
                subtitle: const Text('تحديث التطبيق وإدارة إضافات CS3 والمستودعات'),
                trailing: const Icon(Icons.chevron_left_rounded, color: AppColors.gold),
                onTap: widget.onOpenAdmin,
              ),
            ]),
          ),
          const SizedBox(height: 12),
          _panel(
            icon: Icons.info_outline_rounded,
            title: 'حول 64 TV',
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              const Text('64 TV', style: TextStyle(color: AppColors.goldBright, fontSize: 22, fontWeight: FontWeight.w900)),
              const SizedBox(height: 6),
              Text('الإصدار $_version', style: const TextStyle(color: AppColors.muted)),
              const SizedBox(height: 10),
              const Text(
                'واجهة Flutter موحدة للهاتف والتلفاز. يتم تشغيل إضافات CS3 داخل عملية التطبيق ولا تعمل ضمن بيئة عزل أمنية.',
                style: TextStyle(color: AppColors.muted, height: 1.6),
              ),
            ]),
          ),
        ],
      ),
    ),
  );

  Widget _panel({required IconData icon, required String title, required Widget child}) => Container(
    padding: const EdgeInsets.all(16),
    decoration: BoxDecoration(
      color: AppColors.surface,
      borderRadius: BorderRadius.circular(18),
      border: Border.all(color: const Color(0xFF51452B)),
    ),
    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      Row(children: [
        Icon(icon, color: AppColors.gold),
        const SizedBox(width: 10),
        Text(title, style: const TextStyle(color: AppColors.goldBright, fontSize: 17, fontWeight: FontWeight.bold)),
      ]),
      const SizedBox(height: 14),
      child,
    ]),
  );
}
