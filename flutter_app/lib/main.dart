// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const SixtyFourTvApp());
}

abstract final class TvPalette {
  static const backgroundTop = Color(0xFF14192B);
  static const backgroundMid = Color(0xFF0B0E18);
  static const backgroundDeep = Color(0xFF06080F);
  static const surface = Color(0xFF1B2238);
  static const border = Color(0xFF2E3A5A);
  static const text = Color(0xFFF0F4FF);
  static const muted = Color(0xFF8A98B5);
  static const gold = Color(0xFFFFD700);
  static const orange = Color(0xFFFF8800);
}

enum MainSection { home, live, movies, series, quran }

class SixtyFourTvApp extends StatelessWidget {
  const SixtyFourTvApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: '64 TV',
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      brightness: Brightness.dark,
      scaffoldBackgroundColor: TvPalette.backgroundDeep,
      colorScheme: const ColorScheme.dark(
        primary: TvPalette.gold,
        secondary: TvPalette.orange,
        surface: TvPalette.surface,
        onSurface: TvPalette.text,
      ),
      focusColor: TvPalette.gold.withValues(alpha: .18),
    ),
    home: const MainShell(),
  );
}

class MainShell extends StatefulWidget {
  const MainShell({super.key});
  @override
  State<MainShell> createState() => _MainShellState();
}

class _MainShellState extends State<MainShell> {
  MainSection _section = MainSection.home;

  static const sections = <MainSection, (String, IconData)>{
    MainSection.home: ('الرئيسية', Icons.home_rounded),
    MainSection.live: ('البث المباشر', Icons.live_tv_rounded),
    MainSection.movies: ('الأفلام', Icons.movie_rounded),
    MainSection.series: ('المسلسلات', Icons.video_library_rounded),
    MainSection.quran: ('القرآن الكريم', Icons.menu_book_rounded),
  };

  @override
  Widget build(BuildContext context) => Scaffold(
    body: DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [TvPalette.backgroundTop, TvPalette.backgroundMid, TvPalette.backgroundDeep],
        ),
      ),
      child: SafeArea(
        child: LayoutBuilder(builder: (context, constraints) {
          final wide = constraints.maxWidth >= 760;
          return Column(children: [
            _Header(onSettings: () => _showNotice(context, 'الإعدادات')),
            Expanded(child: Row(children: [
              if (wide) _SideNavigation(
                selected: _section,
                onSelect: (value) => setState(() => _section = value),
              ),
              Expanded(child: _SectionPage(
                section: _section,
                onSelect: (value) => setState(() => _section = value),
              )),
            ])),
            if (!wide) _BottomNavigation(
              selected: _section,
              onSelect: (value) => setState(() => _section = value),
            ),
          ]);
        }),
      ),
    ),
  );
}

class _Header extends StatelessWidget {
  const _Header({required this.onSettings});
  final VoidCallback onSettings;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(20, 14, 20, 10),
    child: Row(children: [
      Container(
        width: 42, height: 42,
        decoration: BoxDecoration(
          shape: BoxShape.circle,
          border: Border.all(color: TvPalette.gold, width: 1.5),
          gradient: const LinearGradient(colors: [TvPalette.surface, TvPalette.backgroundDeep]),
        ),
        child: const Icon(Icons.live_tv_rounded, color: TvPalette.gold),
      ),
      const SizedBox(width: 12),
      const Text('64 TV', style: TextStyle(color: TvPalette.text, fontSize: 22, fontWeight: FontWeight.w800, letterSpacing: 1.2)),
      const Spacer(),
      IconButton(tooltip: 'الإعدادات', onPressed: onSettings,
        icon: const Icon(Icons.settings_rounded, color: TvPalette.gold)),
    ]),
  );
}

class _SectionPage extends StatelessWidget {
  const _SectionPage({required this.section, required this.onSelect});
  final MainSection section;
  final ValueChanged<MainSection> onSelect;

  @override
  Widget build(BuildContext context) {
    final title = _MainShellState.sections[section]!.$1;
    if (section != MainSection.home) {
      return _SharedSectionFrame(
        title: title,
        child: Center(child: Text(
          '$title\nسيتم ربط محتوى هذا القسم بمحرك التطبيق الحالي في مرحلة النقل التالية.',
          textAlign: TextAlign.center,
          style: const TextStyle(color: TvPalette.muted, fontSize: 18, height: 1.8),
        )),
      );
    }
    return _SharedSectionFrame(
      title: 'اكتشف عالم 64 TV',
      child: LayoutBuilder(builder: (context, constraints) {
        final columns = constraints.maxWidth >= 900 ? 4 : constraints.maxWidth >= 560 ? 2 : 1;
        const cards = <(MainSection, String, String, IconData)>[
          (MainSection.live, 'البث المباشر', 'شاهد قنواتك المفضلة', Icons.live_tv_rounded),
          (MainSection.movies, 'الأفلام', 'اكتشف مكتبة الأفلام', Icons.movie_rounded),
          (MainSection.series, 'المسلسلات', 'تابع حلقاتك المفضلة', Icons.video_library_rounded),
          (MainSection.quran, 'القرآن الكريم', 'التلاوة والاستماع', Icons.menu_book_rounded),
        ];
        return GridView.builder(
          padding: const EdgeInsets.fromLTRB(4, 8, 4, 24),
          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: columns, crossAxisSpacing: 14, mainAxisSpacing: 14,
            childAspectRatio: columns == 1 ? 2.7 : 1.35,
          ),
          itemCount: cards.length,
          itemBuilder: (context, index) {
            final card = cards[index];
            return _DestinationCard(
              title: card.$2, subtitle: card.$3, icon: card.$4,
              onPressed: () => onSelect(card.$1),
            );
          },
        );
      }),
    );
  }
}

class _SharedSectionFrame extends StatelessWidget {
  const _SharedSectionFrame({required this.title, required this.child});
  final String title;
  final Widget child;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(18, 10, 18, 10),
    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      Text(title, style: const TextStyle(color: TvPalette.text, fontSize: 24, fontWeight: FontWeight.w800)),
      const SizedBox(height: 18),
      Expanded(child: child),
    ]),
  );
}

class _DestinationCard extends StatefulWidget {
  const _DestinationCard({required this.title, required this.subtitle, required this.icon, required this.onPressed});
  final String title;
  final String subtitle;
  final IconData icon;
  final VoidCallback onPressed;

  @override
  State<_DestinationCard> createState() => _DestinationCardState();
}

class _DestinationCardState extends State<_DestinationCard> {
  bool focused = false;

  @override
  Widget build(BuildContext context) => AnimatedScale(
    scale: focused ? 1.035 : 1,
    duration: const Duration(milliseconds: 160),
    curve: Curves.easeOutCubic,
    child: InkWell(
      onTap: widget.onPressed,
      borderRadius: BorderRadius.circular(20),
      onFocusChange: (value) => setState(() => focused = value),
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 160),
        padding: const EdgeInsets.all(18),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(20),
          gradient: LinearGradient(
            begin: Alignment.topLeft, end: Alignment.bottomRight,
            colors: focused ? [TvPalette.surface, const Color(0xFF343044)] : [TvPalette.surface, TvPalette.backgroundDeep],
          ),
          border: Border.all(color: focused ? TvPalette.gold : TvPalette.border, width: focused ? 2 : 1),
          boxShadow: focused ? [BoxShadow(color: TvPalette.gold.withValues(alpha: .18), blurRadius: 20)] : const [],
        ),
        child: Row(children: [
          Icon(widget.icon, size: 38, color: TvPalette.gold),
          const SizedBox(width: 16),
          Expanded(child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(widget.title, style: const TextStyle(color: TvPalette.text, fontSize: 19, fontWeight: FontWeight.w800)),
              const SizedBox(height: 5),
              Text(widget.subtitle, style: const TextStyle(color: TvPalette.muted, fontSize: 12), maxLines: 2),
            ],
          )),
          const Icon(Icons.arrow_forward_ios_rounded, color: TvPalette.gold, size: 16),
        ]),
      ),
    ),
  );
}

class _SideNavigation extends StatelessWidget {
  const _SideNavigation({required this.selected, required this.onSelect});
  final MainSection selected;
  final ValueChanged<MainSection> onSelect;

  @override
  Widget build(BuildContext context) => NavigationRail(
    selectedIndex: MainSection.values.indexOf(selected),
    onDestinationSelected: (index) => onSelect(MainSection.values[index]),
    backgroundColor: Colors.black.withValues(alpha: .14),
    indicatorColor: TvPalette.gold.withValues(alpha: .16),
    selectedIconTheme: const IconThemeData(color: TvPalette.gold),
    unselectedIconTheme: const IconThemeData(color: TvPalette.muted),
    selectedLabelTextStyle: const TextStyle(color: TvPalette.gold, fontWeight: FontWeight.bold),
    unselectedLabelTextStyle: const TextStyle(color: TvPalette.muted),
    labelType: NavigationRailLabelType.all,
    destinations: _MainShellState.sections.entries.map((entry) =>
      NavigationRailDestination(icon: Icon(entry.value.$2), label: Text(entry.value.$1))).toList(),
  );
}

class _BottomNavigation extends StatelessWidget {
  const _BottomNavigation({required this.selected, required this.onSelect});
  final MainSection selected;
  final ValueChanged<MainSection> onSelect;

  @override
  Widget build(BuildContext context) => NavigationBar(
    selectedIndex: MainSection.values.indexOf(selected),
    onDestinationSelected: (index) => onSelect(MainSection.values[index]),
    backgroundColor: TvPalette.backgroundDeep,
    indicatorColor: TvPalette.gold.withValues(alpha: .16),
    destinations: _MainShellState.sections.entries.map((entry) =>
      NavigationDestination(icon: Icon(entry.value.$2), label: entry.value.$1)).toList(),
  );
}

void _showNotice(BuildContext context, String message) {
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$message - قيد النقل')));
}

/// Versioned Dart client. The Kotlin host must expose this contract before use.
class Cs3Bridge {
  static const channel = MethodChannel('com.sixtyfourtv/64tv_cs3');
  static const contractVersion = 1;

  static Future<Map<String, dynamic>> runtimeStatus() async {
    final response = await channel.invokeMapMethod<String, dynamic>(
      'getRuntimeStatus',
      {'version': contractVersion, 'requestId': DateTime.now().microsecondsSinceEpoch.toString()},
    );
    if (response == null || response['version'] != contractVersion) {
      throw PlatformException(code: 'INVALID_BRIDGE_RESPONSE', message: 'Unsupported CS3 bridge response');
    }
    if (response['ok'] != true) {
      throw PlatformException(
        code: (response['errorCode'] ?? 'CS3_ERROR').toString(),
        message: (response['message'] ?? 'CS3 request failed').toString(),
      );
    }
    return Map<String, dynamic>.from(response['data'] as Map? ?? const {});
  }
}
