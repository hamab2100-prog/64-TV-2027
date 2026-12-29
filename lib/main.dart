// ignore_for_file: deprecated_member_use

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'core/theme/app_colors.dart';
import 'features/admin/admin_room_screen.dart';
import 'features/live/live_tv_screen.dart';
import 'features/media/plugin_media_screen.dart';
import 'features/quran/quran_screen.dart';
import 'features/settings/settings_screen.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const SixtyFourTvApp());
}

enum TvSection { home, live, movies, series, quran }

class SixtyFourTvApp extends StatelessWidget {
  const SixtyFourTvApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
        title: '64 TV',
        debugShowCheckedModeBanner: false,
        theme: ThemeData(
          brightness: Brightness.dark,
          scaffoldBackgroundColor: AppColors.background,
          colorScheme: const ColorScheme.dark(
            primary: AppColors.gold,
            secondary: AppColors.goldBright,
            surface: AppColors.surface,
          ),
          fontFamily: 'Roboto',
          useMaterial3: true,
        ),
        home: const Directionality(
          textDirection: TextDirection.rtl,
          child: TvHomeShell(),
        ),
      );
}

class TvHomeShell extends StatefulWidget {
  const TvHomeShell({super.key});

  @override
  State<TvHomeShell> createState() => _TvHomeShellState();
}

class _TvHomeShellState extends State<TvHomeShell> {
  TvSection selected = TvSection.home;

  @override
  void initState() {
    super.initState();
    _restoreStartSection();
  }

  Future<void> _restoreStartSection() async {
    final prefs = await SharedPreferences.getInstance();
    final saved = prefs.getString('64tv.start_section');
    final matches = TvSection.values.where((value) => value.name == saved);
    if (mounted && matches.isNotEmpty) setState(() => selected = matches.first);
  }

  static const sections = <TvSection, ({String title, IconData icon})>{
    TvSection.home: (title: 'الرئيسية', icon: Icons.home_rounded),
    TvSection.live: (title: 'البث المباشر', icon: Icons.live_tv_rounded),
    TvSection.movies: (title: 'الأفلام', icon: Icons.movie_rounded),
    TvSection.series: (title: 'المسلسلات', icon: Icons.video_library_rounded),
    TvSection.quran: (title: 'القرآن الكريم', icon: Icons.menu_book_rounded),
  };

  @override
  Widget build(BuildContext context) => Scaffold(
        body: SafeArea(
          child: LayoutBuilder(
            builder: (context, constraints) {
              final isTv = constraints.maxWidth >= 1000;
              return Column(
                children: [
                  _TopBar(onSettings: _openSettings),
                  Expanded(
                    child: Row(
                      children: [
                        if (isTv)
                          _TvNavigation(
                            selected: selected,
                            onSelected: (value) => setState(() => selected = value),
                          ),
                        Expanded(
                          child: AnimatedSwitcher(
                            duration: const Duration(milliseconds: 220),
                            child: selected == TvSection.home
                                ? _HomePage(
                                    key: const ValueKey('home'),
                                    isTv: isTv,
                                    onOpen: (value) => setState(() => selected = value),
                                  )
                                : selected == TvSection.live
                                    ? const LiveTvScreen(key: ValueKey('live-tv'))
                                    : selected == TvSection.quran
                                        ? const QuranScreen(key: ValueKey('quran'))
                                        : selected == TvSection.movies
                                            ? const PluginMediaScreen(
                                                key: ValueKey('movies'),
                                                section: 'MOVIE',
                                                title: 'الأفلام',
                                              )
                                            : selected == TvSection.series
                                                ? const PluginMediaScreen(
                                                    key: ValueKey('series'),
                                                    section: 'SERIES',
                                                    title: 'المسلسلات',
                                                  )
                                                : _PlaceholderSection(
                                        key: ValueKey(selected),
                                        title: sections[selected]!.title,
                                        description: _description(selected),
                                      ),
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (!isTv)
                    _BottomNavigation(
                      selected: selected,
                      onSelected: (value) => setState(() => selected = value),
                    ),
                ],
              );
            },
          ),
        ),
      );

  String _description(TvSection section) => switch (section) {
        TvSection.live => 'سيتم ربط القنوات والتصنيفات ومشغل البث في مرحلة نقل محرك Live TV.',
        TvSection.movies => 'سيتم ربط مكتبة الأفلام ومصادر إضافات CS3.',
        TvSection.series => 'سيتم ربط المسلسلات والمواسم والحلقات ومصادر CS3.',
        TvSection.quran => 'سيتم نقل تجربة القرآن والتلاوات والقرّاء مع الحفاظ على وظائفها.',
        TvSection.home => '',
      };

  Future<void> _openSettings() async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => SettingsScreen(
          onOpenAdmin: () {
            Navigator.of(context).pop();
            _openAdmin();
          },
        ),
      ),
    );
    await _restoreStartSection();
  }

  void _openAdmin() {
    Navigator.of(context).push(
      MaterialPageRoute<void>(builder: (_) => const AdminRoomScreen()),
    );
  }

}

class _TopBar extends StatefulWidget {
  const _TopBar({required this.onSettings});
  final VoidCallback onSettings;

  @override
  State<_TopBar> createState() => _TopBarState();
}

class _TopBarState extends State<_TopBar> {
  DateTime _now = DateTime.now();
  Timer? _clockTimer;

  @override
  void initState() {
    super.initState();
    _clockTimer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() => _now = DateTime.now());
    });
  }

  @override
  void dispose() {
    _clockTimer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final time = '${_now.hour.toString().padLeft(2, '0')}:${_now.minute.toString().padLeft(2, '0')}';
    final date = '${_now.day.toString().padLeft(2, '0')}/${_now.month.toString().padLeft(2, '0')}/${_now.year}';
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 16),
      child: Row(children: [
        Container(
          width: 48,
          height: 48,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            border: Border.all(color: AppColors.gold, width: 1.6),
            gradient: const LinearGradient(colors: [AppColors.surfaceRaised, AppColors.background]),
          ),
          child: ClipOval(
            child: Image.network(
              'https://raw.githubusercontent.com/hamab2100-prog/64-TV-2027/main/app/src/main/res/drawable/img_app_icon_clean_1781088825402.png',
              fit: BoxFit.cover,
              errorBuilder: (_, __, ___) => const Icon(Icons.live_tv_rounded, color: AppColors.gold),
            ),
          ),
        ),
        const SizedBox(width: 14),
        const Text('64 TV', style: TextStyle(color: AppColors.goldBright, fontSize: 25, fontWeight: FontWeight.w900, letterSpacing: 1.4)),
        const Spacer(),
        Column(crossAxisAlignment: CrossAxisAlignment.end, children: [
          Text(time, style: const TextStyle(color: AppColors.goldBright, fontSize: 17, fontWeight: FontWeight.bold)),
          Text(date, style: const TextStyle(color: AppColors.muted, fontSize: 11)),
        ]),
        const SizedBox(width: 12),
        IconButton(
          tooltip: 'الإعدادات',
          onPressed: widget.onSettings,
          icon: const Icon(Icons.settings_outlined, color: AppColors.gold),
        ),
      ]),
    );
  }
}
class _HomePage extends StatelessWidget {
  const _HomePage({super.key, required this.isTv, required this.onOpen});
  final bool isTv;
  final ValueChanged<TvSection> onOpen;

  static const cards = <({TvSection section, String title, String subtitle, IconData icon, String imageUrl})>[
    (section: TvSection.live, title: 'البث المباشر', subtitle: 'قنواتك المفضلة في مكان واحد', icon: Icons.live_tv_rounded, imageUrl: 'https://raw.githubusercontent.com/hamab2100-prog/64-TV-2027/main/app/src/main/res/drawable/img_card_gold_livetv_1786575188848.jpg'),
    (section: TvSection.movies, title: 'الأفلام', subtitle: 'اكتشف مكتبة الأفلام', icon: Icons.movie_rounded, imageUrl: 'https://raw.githubusercontent.com/hamab2100-prog/64-TV-2027/main/app/src/main/res/drawable/img_card_movies_match_livetv_1786575783849.jpg'),
    (section: TvSection.series, title: 'المسلسلات', subtitle: 'تابع المواسم والحلقات', icon: Icons.video_library_rounded, imageUrl: 'https://raw.githubusercontent.com/hamab2100-prog/64-TV-2027/main/app/src/main/res/drawable/img_card_series_match_livetv_1786575801402.jpg'),
    (section: TvSection.quran, title: 'القرآن الكريم', subtitle: 'القراءة والاستماع والتلاوات', icon: Icons.menu_book_rounded, imageUrl: 'https://raw.githubusercontent.com/hamab2100-prog/64-TV-2027/main/app/src/main/res/drawable/img_card_gold_quran_1786575221982.jpg'),
  ];

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(24, 12, 24, 24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'مرحباً بك في 64 TV',
              style: TextStyle(color: AppColors.text, fontSize: 27, fontWeight: FontWeight.w800),
            ),
            const SizedBox(height: 8),
            const Text('ترفيه ومحتوى في تجربة واحدة', style: TextStyle(color: AppColors.muted, fontSize: 15)),
            const SizedBox(height: 24),
            Expanded(
              child: LayoutBuilder(
                builder: (context, box) {
                  final columns = isTv ? (box.maxWidth >= 1200 ? 4 : 2) : (box.maxWidth > 560 ? 2 : 1);
                  return GridView.builder(
                    itemCount: cards.length,
                    gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: columns,
                      crossAxisSpacing: 16,
                      mainAxisSpacing: 16,
                      childAspectRatio: columns == 1 ? 2.8 : 1.35,
                    ),
                    itemBuilder: (context, index) {
                      final card = cards[index];
                      return _SectionCard(
                        title: card.title,
                        subtitle: card.subtitle,
                        icon: card.icon,
                        imageUrl: card.imageUrl,
                        autofocus: !isTv && index == 0,
                        onPressed: () => onOpen(card.section),
                      );
                    },
                  );
                },
              ),
            ),
          ],
        ),
      );
}

class _SectionCard extends StatefulWidget {
  const _SectionCard({
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.imageUrl,
    required this.onPressed,
    this.autofocus = false,
  });
  final String title;
  final String subtitle;
  final IconData icon;
  final String imageUrl;
  final VoidCallback onPressed;
  final bool autofocus;

  @override
  State<_SectionCard> createState() => _SectionCardState();
}

class _SectionCardState extends State<_SectionCard> {
  bool focused = false;

  @override
  Widget build(BuildContext context) => AnimatedScale(
        scale: focused ? 1.045 : 1,
        duration: const Duration(milliseconds: 170),
        curve: Curves.easeOutCubic,
        child: Focus(
          autofocus: widget.autofocus,
          onFocusChange: (value) => setState(() => focused = value),
          child: InkWell(
            onTap: widget.onPressed,
            borderRadius: BorderRadius.circular(22),
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 170),
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(22),
                gradient: const LinearGradient(
                  begin: Alignment.topRight,
                  end: Alignment.bottomLeft,
                  colors: [AppColors.surfaceRaised, AppColors.surface, AppColors.background],
                ),
                border: Border.all(
                  color: focused ? AppColors.goldBright : const Color(0xFF35312A),
                  width: focused ? 2.2 : 1,
                ),
                boxShadow: focused
                    ? [BoxShadow(color: AppColors.gold.withValues(alpha: .22), blurRadius: 24)]
                    : const [],
              ),
              child: Row(
                children: [
                  ClipRRect(
                    borderRadius: BorderRadius.circular(14),
                    child: Image.network(
                      widget.imageUrl,
                      width: 82,
                      height: 82,
                      fit: BoxFit.cover,
                      errorBuilder: (_, __, ___) => Icon(widget.icon, color: AppColors.gold, size: 42),
                    ),
                  ),
                  const SizedBox(width: 16),
                  Expanded(
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(widget.title, style: const TextStyle(color: AppColors.text, fontSize: 20, fontWeight: FontWeight.w800)),
                        const SizedBox(height: 7),
                        Text(widget.subtitle, style: const TextStyle(color: AppColors.muted, fontSize: 13)),
                      ],
                    ),
                  ),
                  const Icon(Icons.arrow_back_ios_new_rounded, color: AppColors.gold, size: 16),
                ],
              ),
            ),
          ),
        ),
      );
}

class _TvNavigation extends StatelessWidget {
  const _TvNavigation({required this.selected, required this.onSelected});
  final TvSection selected;
  final ValueChanged<TvSection> onSelected;

  @override
  Widget build(BuildContext context) => Container(
        width: 220,
        margin: const EdgeInsets.fromLTRB(16, 8, 8, 16),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: AppColors.surface,
          borderRadius: BorderRadius.circular(20),
          border: Border.all(color: const Color(0xFF35312A)),
        ),
        child: Column(
          children: _TvHomeShellSections.values.map((entry) {
            final active = entry.$1 == selected;
            return Padding(
              padding: const EdgeInsets.symmetric(vertical: 5),
              child: ListTile(
                autofocus: active,
                selected: active,
                selectedTileColor: AppColors.gold.withValues(alpha: .13),
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                leading: Icon(entry.$3, color: active ? AppColors.goldBright : AppColors.muted),
                title: Text(entry.$2, style: TextStyle(color: active ? AppColors.goldBright : AppColors.text, fontWeight: active ? FontWeight.bold : FontWeight.normal)),
                onTap: () => onSelected(entry.$1),
              ),
            );
          }).toList(),
        ),
      );
}

abstract final class _TvHomeShellSections {
  static const values = <(TvSection, String, IconData)>[
    (TvSection.home, 'الرئيسية', Icons.home_rounded),
    (TvSection.live, 'البث المباشر', Icons.live_tv_rounded),
    (TvSection.movies, 'الأفلام', Icons.movie_rounded),
    (TvSection.series, 'المسلسلات', Icons.video_library_rounded),
    (TvSection.quran, 'القرآن الكريم', Icons.menu_book_rounded),
  ];
}

class _PlaceholderSection extends StatelessWidget {
  const _PlaceholderSection({super.key, required this.title, required this.description});
  final String title;
  final String description;

  @override
  Widget build(BuildContext context) => Center(
        child: Container(
          constraints: const BoxConstraints(maxWidth: 700),
          margin: const EdgeInsets.all(28),
          padding: const EdgeInsets.all(36),
          decoration: BoxDecoration(
            color: AppColors.surface,
            borderRadius: BorderRadius.circular(24),
            border: Border.all(color: const Color(0xFF35312A)),
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.construction_rounded, color: AppColors.gold, size: 46),
              const SizedBox(height: 18),
              Text(title, style: const TextStyle(color: AppColors.goldBright, fontSize: 25, fontWeight: FontWeight.bold)),
              const SizedBox(height: 12),
              Text(description, textAlign: TextAlign.center, style: const TextStyle(color: AppColors.muted, fontSize: 16, height: 1.7)),
              const SizedBox(height: 12),
              const Text('هذه شاشة تأسيسية؛ لم يتم نقل الوظائف القديمة إليها بعد.', textAlign: TextAlign.center, style: TextStyle(color: AppColors.text, fontSize: 13)),
            ],
          ),
        ),
      );
}

class _BottomNavigation extends StatelessWidget {
  const _BottomNavigation({required this.selected, required this.onSelected});
  final TvSection selected;
  final ValueChanged<TvSection> onSelected;

  @override
  Widget build(BuildContext context) => NavigationBar(
        backgroundColor: AppColors.surface,
        indicatorColor: AppColors.gold.withValues(alpha: .18),
        selectedIndex: TvSection.values.indexOf(selected),
        onDestinationSelected: (index) => onSelected(TvSection.values[index]),
        destinations: _TvHomeShellSections.values.map((entry) => NavigationDestination(
          icon: Icon(entry.$3),
          selectedIcon: Icon(entry.$3, color: AppColors.goldBright),
          label: entry.$2,
        )).toList(),
      );
}

