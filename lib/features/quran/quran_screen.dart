// ignore_for_file: deprecated_member_use

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:just_audio/just_audio.dart';

import '../../core/models/quran_models.dart';
import '../../core/theme/app_colors.dart';
import '../../data/quran_repository.dart';

class QuranScreen extends StatefulWidget {
  const QuranScreen({super.key});

  @override
  State<QuranScreen> createState() => _QuranScreenState();
}

class _QuranScreenState extends State<QuranScreen> {
  static const _quranGreen = Color(0xFF35C982);
  static const _quranBright = Color(0xFF8BF0B8);
  static const _quranDeep = Color(0xFF123D2B);
  static const reciters = <QuranReciter>[
    QuranReciter(name: 'عبد الرحمن السديس', folder: 'sds', server: 11, imageUrl: 'https://www.assabile.com/media/photo/full_size/abdurrahman-as-sudais-40.png'),
    QuranReciter(name: 'مشاري بن راشد العفاسي', folder: 'afs', server: 8, imageUrl: 'https://www.assabile.com/media/photo/full_size/mishary-rashid-alafasy-42.png'),
    QuranReciter(name: 'محمود خليل الحصري', folder: 'husr', server: 13, imageUrl: 'https://www.assabile.com/media/photo/full_size/mahmoud-khalil-al-hussary-12.png'),
    QuranReciter(name: 'محمد صديق المنشاوي', folder: 'minsh', server: 10, imageUrl: 'https://www.assabile.com/media/photo/full_size/mohamed-siddiq-el-minshawi-10.png'),
    QuranReciter(name: 'ماهر المعيقلي', folder: 'maher', server: 12, imageUrl: 'https://www.assabile.com/media/photo/full_size/maher-al-mueaqly-1.png'),
    QuranReciter(name: 'محمود علي البنا', folder: 'bna', server: 8, imageUrl: 'https://www.assabile.com/media/photo/full_size/mahmoud-ali-al-banna-21.png'),
    QuranReciter(name: 'ياسر الدوسري', folder: 'yasser', server: 11, imageUrl: 'https://www.assabile.com/media/photo/full_size/yasser-al-dosari-808.png'),
    QuranReciter(name: 'عبد الباسط عبد الصمد', folder: 'basit', server: 7, imageUrl: 'https://www.assabile.com/media/photo/full_size/abdul-basit-abdul-samad-11.png'),
    QuranReciter(name: 'سعد الغامدي', folder: 's_gmd', server: 7, imageUrl: 'https://www.assabile.com/media/photo/full_size/saad-el-ghamidi-143.png'),
    QuranReciter(name: 'أحمد بن علي العجمي', folder: 'ajm', server: 10, imageUrl: 'https://www.assabile.com/media/photo/full_size/ahmed-al-ajmi-6.png'),
    QuranReciter(name: 'ناصر القطامي', folder: 'qtm', server: 6, imageUrl: 'https://www.assabile.com/media/photo/full_size/nasser-al-qatami-458.png'),
    QuranReciter(name: 'فارس عباد', folder: 'frs_a', server: 8, imageUrl: 'https://www.assabile.com/media/photo/full_size/fares-abbad-24.png'),
    QuranReciter(name: 'سعود الشريم', folder: 'shur', server: 7, imageUrl: 'https://www.assabile.com/media/photo/full_size/saud-shuraim-41.png'),
    QuranReciter(name: 'رعد محمد الكردي', folder: 'raad', server: 16, imageUrl: 'https://www.assabile.com/media/photo/full_size/raad-mohammad-al-kurdi-12328.png'),
    QuranReciter(name: 'خالد الجليل', folder: 'jlel', server: 10, imageUrl: 'https://www.assabile.com/media/photo/full_size/khalid-al-jalil-2226.png'),
    QuranReciter(name: 'هزاع البلوشي', folder: 'hazza', server: 11, imageUrl: 'https://www.assabile.com/media/photo/full_size/hazza-al-balushi-11880.png'),
    QuranReciter(name: 'وديع اليمني', folder: 'wde3', server: 6, imageUrl: 'https://www.assabile.com/media/photo/full_size/wadi-al-yamani-6569.png'),
    QuranReciter(name: 'إسلام صبحي', folder: 'shb', server: 14, imageUrl: 'https://www.assabile.com/media/photo/full_size/islam-sobhi-12151.png'),
    QuranReciter(name: 'علي جابر', folder: 'jabr', server: 11, imageUrl: 'https://www.assabile.com/media/photo/full_size/ali-jaber-39.png'),
    QuranReciter(name: 'صلاح بو خاطر', folder: 'bu_khtr', server: 8, imageUrl: 'https://www.assabile.com/media/photo/full_size/salah-al-budair-545.png'),
    QuranReciter(name: 'أبو بكر الشاطري', folder: 'shatri', server: 11, imageUrl: 'https://www.assabile.com/media/photo/full_size/abu-bakr-al-shatri-4.png'),
    QuranReciter(name: 'إدريس أبكر', folder: 'abkr', server: 6, imageUrl: 'https://www.assabile.com/media/photo/full_size/idrees-abkar-2169.png'),
    QuranReciter(name: 'منصور السالمي', folder: 'mansor', server: 14, imageUrl: 'https://www.assabile.com/media/photo/full_size/mansour-al-salimi-11116.png'),
    QuranReciter(name: 'عبد الرشيد صوفي', folder: 'sof_g', server: 9, imageUrl: 'https://www.assabile.com/media/photo/full_size/abdirashid-ali-sufi-352.png'),
  ];

  final repository = QuranRepository();
  final audio = AudioPlayer();
  final _searchController = TextEditingController();
  String _surahQuery = '';
  List<QuranSurah> surahs = const [];
  List<QuranAyah> ayahs = const [];
  QuranSurah? selected;
  QuranReciter reciter = reciters.first;
  bool loading = true;
  bool loadingText = false;
  bool readingMode = false;
  String? error;
  int? _selectedPage;
  int _surahLoadRequest = 0;
  StreamSubscription<PlayerState>? _playerStateSubscription;

  @override
  void initState() {
    super.initState();
    _playerStateSubscription = audio.playerStateStream.listen((state) {
      if (state.processingState == ProcessingState.completed) {
        unawaited(_playNextSurah());
      }
    });
    _loadSurahs();
  }

  Future<void> _loadSurahs() async {
    try {
      final result = await repository.fetchSurahs();
      if (!mounted) return;
      setState(() {
        surahs = result;
        selected = result.isEmpty ? null : result.first;
        loading = false;
      });
      if (selected != null) unawaited(_loadAyahs(selected!));
    } catch (e) {
      if (mounted) setState(() { loading = false; error = e.toString(); });
    }
  }

  Future<void> _loadAyahs(QuranSurah surah) async {
    final requestId = ++_surahLoadRequest;
    await audio.stop();
    if (!mounted || requestId != _surahLoadRequest) return;
    setState(() { selected = surah; loadingText = true; ayahs = const []; error = null; });
    try {
      final result = await repository.fetchAyahs(surah.number);
      if (mounted && requestId == _surahLoadRequest) {
        setState(() {
          ayahs = result;
          _selectedPage = result.isEmpty ? null : result.first.page;
          loadingText = false;
        });
      }
    } catch (e) {
      if (mounted && requestId == _surahLoadRequest) {
        setState(() { loadingText = false; error = e.toString(); });
      }
    }
  }

  Future<void> _playNextSurah() async {
    final index = surahs.indexWhere((item) => item.number == selected?.number);
    if (index < 0 || index >= surahs.length - 1) return;
    await _loadAyahs(surahs[index + 1]);
    if (mounted) await _play();
  }

  Future<void> _playPreviousSurah() async {
    final index = surahs.indexWhere((item) => item.number == selected?.number);
    if (index <= 0) return;
    await _loadAyahs(surahs[index - 1]);
    if (mounted) await _play();
  }

  Future<void> _play() async {
    final surah = selected;
    if (surah == null) return;
    try {
      await audio.setUrl(reciter.url(surah.number));
      if (!mounted) return;
      await audio.play();
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('تعذر تشغيل التلاوة: $e')));
    }
  }

  @override
  void dispose() {
    final subscription = _playerStateSubscription;
    if (subscription != null) unawaited(subscription.cancel());
    unawaited(audio.dispose());
    repository.dispose();
    _searchController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Column(children: [
    Padding(
      padding: const EdgeInsets.fromLTRB(22, 16, 22, 10),
      child: Row(children: [
        const Icon(Icons.menu_book_rounded, color: _quranGreen, size: 28),
        const SizedBox(width: 12),
        const Expanded(child: Text('القرآن الكريم', style: TextStyle(fontSize: 24, fontWeight: FontWeight.w800))),
        IconButton(
          tooltip: readingMode ? 'عرض فهرس السور' : 'وضع القراءة',
          onPressed: () => setState(() { readingMode = !readingMode; if (_selectedPage == null && ayahs.isNotEmpty) _selectedPage = ayahs.first.page; }),
          icon: Icon(readingMode ? Icons.view_sidebar_rounded : Icons.chrome_reader_mode_rounded, color: _quranGreen),
        ),
      ]),
    ),
    Expanded(
      child: loading
        ? const Center(child: CircularProgressIndicator(color: _quranGreen))
        : error != null && surahs.isEmpty
          ? Center(child: Text(error!, textAlign: TextAlign.center))
          : LayoutBuilder(builder: (context, constraints) {
            if (constraints.maxWidth < 620) {
              return Column(children: [
                if (!readingMode) _compactSurahPicker(),
                Expanded(child: _reader()),
              ]);
            }
            return Row(children: [
              if (!readingMode)
                SizedBox(width: constraints.maxWidth > 900 ? 250 : 210, child: _surahList()),
              Expanded(child: _reader()),
            ]);
          }),
    ),
    _playerBar(),
  ]);

  Widget _compactSurahPicker() {
    final filtered = surahs.where((surah) =>
      surah.name.contains(_surahQuery) ||
      surah.number.toString() == _surahQuery.trim()
    ).toList(growable: false);
    final selectedValue = filtered.any((item) => item.number == selected?.number)
        ? selected
        : null;
    return Container(
      margin: const EdgeInsets.fromLTRB(10, 4, 10, 2),
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: AppColors.surface,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: _quranGreen.withValues(alpha: .45)),
      ),
      child: Row(children: [
        Expanded(
          child: TextField(
            controller: _searchController,
            onChanged: (value) => setState(() => _surahQuery = value),
            decoration: const InputDecoration(
              hintText: 'ابحث عن سورة أو رقمها',
              prefixIcon: Icon(Icons.search, color: _quranGreen),
              isDense: true,
              border: InputBorder.none,
            ),
          ),
        ),
        const SizedBox(width: 8),
        DropdownButtonHideUnderline(
          child: DropdownButton<QuranSurah>(
            value: selectedValue,
            hint: const Text('السورة'),
            dropdownColor: AppColors.surface,
            items: filtered.map((surah) => DropdownMenuItem(
              value: surah,
              child: Text('${surah.number}. ${surah.name}', overflow: TextOverflow.ellipsis),
            )).toList(),
            onChanged: (value) {
              if (value != null) _loadAyahs(value);
            },
          ),
        ),
      ]),
    );
  }

  Widget _surahList() {
    final filtered = surahs.where((surah) =>
      surah.name.contains(_surahQuery) ||
      surah.number.toString() == _surahQuery.trim()
    ).toList(growable: false);
    return Container(
      margin: const EdgeInsets.all(8),
      decoration: BoxDecoration(color: AppColors.surface, borderRadius: BorderRadius.circular(16)),
      child: Column(children: [
        Padding(
          padding: const EdgeInsets.all(10),
          child: TextField(
            controller: _searchController,
            onChanged: (value) => setState(() => _surahQuery = value),
            decoration: InputDecoration(
              hintText: 'ابحث عن سورة...',
              prefixIcon: const Icon(Icons.search, color: _quranGreen),
              filled: true,
              fillColor: AppColors.surfaceRaised,
              isDense: true,
              border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide.none),
            ),
          ),
        ),
        Expanded(child: ListView.builder(
          itemCount: filtered.length,
          itemBuilder: (context, index) {
            final surah = filtered[index];
        final active = selected?.number == surah.number;
        return ListTile(
          dense: true,
          selected: active,
          selectedTileColor: _quranGreen.withValues(alpha: .14),
          leading: Text('${surah.number}', style: const TextStyle(color: _quranGreen)),
          title: Text(surah.name, style: TextStyle(color: active ? _quranBright : AppColors.text)),
          subtitle: Text('${surah.ayahCount} آية • ${surah.revelationType == 'Meccan' ? 'مكية' : surah.revelationType == 'Medinan' ? 'مدنية' : ''}', style: const TextStyle(color: AppColors.muted, fontSize: 11)),
          onTap: () => _loadAyahs(surah),
        );
          },
        )),
      ]),
    );
  }

  Widget _reader() {
    final pages = ayahs.map((ayah) => ayah.page).where((page) => page > 0).toSet().toList()..sort();
    final visibleAyahs = readingMode && pages.isNotEmpty
        ? ayahs.where((ayah) => ayah.page == (_selectedPage ?? pages.first)).toList(growable: false)
        : ayahs;
    final currentPageIndex = pages.indexOf(_selectedPage ?? (pages.isEmpty ? 0 : pages.first));
    final selectedSurahIndex = surahs.indexWhere((surah) => surah.number == selected?.number);
    return Container(
      margin: const EdgeInsets.all(8),
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(color: AppColors.surface, borderRadius: BorderRadius.circular(16), border: Border.all(color: _quranDeep)),
      child: loadingText
          ? const Center(child: CircularProgressIndicator(color: _quranGreen))
          : selected == null
              ? const Center(child: Text('اختر سورة'))
              : error != null && ayahs.isEmpty
                  ? Center(child: Text(error!, textAlign: TextAlign.center, style: const TextStyle(color: AppColors.muted)))
                  : Column(children: [
                  Text(selected!.name, style: const TextStyle(color: _quranBright, fontSize: 25, fontWeight: FontWeight.bold)),
                  Text('${selected!.ayahCount} آية', style: const TextStyle(color: AppColors.muted, fontSize: 12)),
                  if (readingMode && pages.isNotEmpty)
                    Text('صفحة المصحف ${_selectedPage ?? pages.first}', style: const TextStyle(color: _quranGreen, fontSize: 12)),
                  const Divider(height: 28, color: Color(0xFF35312A)),
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    TextButton.icon(
                      onPressed: selectedSurahIndex > 0 ? () => _loadAyahs(surahs[selectedSurahIndex - 1]) : null,
                      icon: const Icon(Icons.arrow_forward_rounded),
                      label: const Text('السابقة'),
                    ),
                    TextButton.icon(
                      onPressed: selectedSurahIndex >= 0 && selectedSurahIndex < surahs.length - 1
                          ? () => _loadAyahs(surahs[selectedSurahIndex + 1])
                          : null,
                      icon: const Icon(Icons.arrow_back_rounded),
                      label: const Text('التالية'),
                    ),
                  ]),
                  Expanded(
                    child: SingleChildScrollView(
                      child: Directionality(
                        textDirection: TextDirection.rtl,
                        child: StreamBuilder<Duration?>(
                          stream: audio.durationStream,
                          builder: (context, durationSnapshot) {
                            final duration = durationSnapshot.data ?? Duration.zero;
                            return StreamBuilder<Duration>(
                              stream: audio.positionStream,
                              builder: (context, positionSnapshot) {
                                final position = positionSnapshot.data ?? Duration.zero;
                                final activeIndex = audio.playing && duration.inMilliseconds > 0
                                    ? ((position.inMilliseconds / duration.inMilliseconds) * ayahs.length).floor().clamp(0, ayahs.isEmpty ? 0 : ayahs.length - 1)
                                    : -1;
                                return RichText(
                                  textDirection: TextDirection.rtl,
                                  textAlign: TextAlign.justify,
                                  text: TextSpan(children: [
                                    for (final ayah in visibleAyahs)
                                      TextSpan(
                                        text: '${ayah.text} ۞  ',
                                        style: TextStyle(
                                          color: ayahs.indexOf(ayah) == activeIndex ? _quranBright : AppColors.text,
                                          backgroundColor: ayahs.indexOf(ayah) == activeIndex ? _quranGreen.withValues(alpha: .18) : Colors.transparent,
                                          fontWeight: ayahs.indexOf(ayah) == activeIndex ? FontWeight.bold : FontWeight.normal,
                                          fontSize: 23,
                                          height: 2,
                                          fontFamily: 'serif',
                                        ),
                                      ),
                                  ]),
                                );
                              },
                            );
                          },
                        ),
                      ),
                    ),
                  ),
                  if (readingMode && pages.length > 1)
                    Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                      TextButton.icon(
                        onPressed: currentPageIndex > 0 ? () => setState(() => _selectedPage = pages[currentPageIndex - 1]) : null,
                        icon: const Icon(Icons.arrow_forward_rounded),
                        label: const Text('السابق'),
                      ),
                      Text('${currentPageIndex + 1} / ${pages.length}', style: const TextStyle(color: AppColors.muted)),
                      TextButton.icon(
                        onPressed: currentPageIndex >= 0 && currentPageIndex < pages.length - 1 ? () => setState(() => _selectedPage = pages[currentPageIndex + 1]) : null,
                        icon: const Icon(Icons.arrow_back_rounded),
                        label: const Text('التالي'),
                      ),
                    ]),
                ]),
    );
  }
  Widget _playerBar() => Container(
    margin: const EdgeInsets.fromLTRB(16, 4, 16, 14),
    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
    decoration: BoxDecoration(color: AppColors.surfaceRaised, borderRadius: BorderRadius.circular(16), border: Border.all(color: _quranGreen.withValues(alpha: .55))),
    child: Column(mainAxisSize: MainAxisSize.min, children: [
      Row(children: [
      const Icon(Icons.graphic_eq_rounded, color: _quranGreen),
      const SizedBox(width: 8),
      Expanded(
        child: DropdownButtonHideUnderline(
          child: DropdownButton<QuranReciter>(
            value: reciter,
            isExpanded: true,
            dropdownColor: AppColors.surface,
            items: reciters.map((item) => DropdownMenuItem(
              value: item,
              child: Row(mainAxisSize: MainAxisSize.min, children: [
                ClipOval(
                  child: Image.network(
                    item.imageUrl,
                    width: 30,
                    height: 30,
                    fit: BoxFit.cover,
                    errorBuilder: (_, __, ___) => const SizedBox(
                      width: 30,
                      height: 30,
                      child: Icon(Icons.person_rounded, color: _quranGreen, size: 22),
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                Flexible(child: Text(item.name, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 13))),
              ]),
            )).toList(),
            onChanged: (value) async {
              if (value == null) return;
              final wasPlaying = audio.playing;
              setState(() => reciter = value);
              if (wasPlaying) await _play();
            },
          ),
        ),
      ),
      IconButton(
        tooltip: 'السورة السابقة',
        onPressed: _playPreviousSurah,
        icon: const Icon(Icons.skip_previous_rounded, color: _quranGreen),
      ),
      StreamBuilder<PlayerState>(
        stream: audio.playerStateStream,
        builder: (context, snapshot) {
          final playing = snapshot.data?.playing ?? false;
          return IconButton.filled(
            onPressed: () { if (playing) { audio.pause(); } else { _play(); } },
            style: IconButton.styleFrom(backgroundColor: _quranBright, foregroundColor: _quranDeep),
            icon: Icon(playing ? Icons.pause_rounded : Icons.play_arrow_rounded),
          );
        },
      ),
      IconButton(
        tooltip: 'السورة التالية',
        onPressed: _playNextSurah,
        icon: const Icon(Icons.skip_next_rounded, color: _quranGreen),
      ),
      ]),
      StreamBuilder<Duration?>(
        stream: audio.durationStream,
        builder: (context, durationSnapshot) {
          final duration = durationSnapshot.data ?? Duration.zero;
          return StreamBuilder<Duration>(
            stream: audio.positionStream,
            builder: (context, positionSnapshot) {
              final position = positionSnapshot.data ?? Duration.zero;
              final max = duration.inMilliseconds.toDouble();
              final value = max <= 0 ? 0.0 : position.inMilliseconds.clamp(0, duration.inMilliseconds).toDouble();
              return Row(children: [
                Text(_time(position), style: const TextStyle(color: AppColors.muted, fontSize: 10)),
                Expanded(
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                    decoration: BoxDecoration(
                      gradient: const LinearGradient(
                        colors: [Color(0xFF0B241A), Color(0xFF174C34), Color(0xFF0B241A)],
                      ),
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: _quranGreen.withValues(alpha: .55)),
                      boxShadow: [
                        BoxShadow(color: _quranGreen.withValues(alpha: .12), blurRadius: 10, spreadRadius: 1),
                        const BoxShadow(color: Colors.black54, blurRadius: 5, offset: Offset(0, 3)),
                      ],
                    ),
                    child: SliderTheme(
                      data: SliderTheme.of(context).copyWith(
                        trackHeight: 7,
                        activeTrackColor: _quranBright,
                        inactiveTrackColor: _quranGreen.withValues(alpha: .2),
                        thumbColor: _quranBright,
                        overlayColor: _quranGreen.withValues(alpha: .18),
                      ),
                      child: Slider(
                        value: max <= 0 ? 0 : value,
                        max: max <= 0 ? 1 : max,
                        onChanged: max <= 0 ? null : (next) => audio.seek(Duration(milliseconds: next.round())),
                      ),
                    ),
                  ),
                ),
                Text(_time(duration), style: const TextStyle(color: AppColors.muted, fontSize: 10)),
              ]);
            },
          );
        },
      ),
    ]),
  );

  String _time(Duration value) {
    final minutes = value.inMinutes.remainder(60).toString().padLeft(2, '0');
    final seconds = value.inSeconds.remainder(60).toString().padLeft(2, '0');
    final hours = value.inHours;
    return hours > 0 ? '$hours:$minutes:$seconds' : '$minutes:$seconds';
  }
}
