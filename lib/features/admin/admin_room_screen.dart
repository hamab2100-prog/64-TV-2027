// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';

import '../../core/models/addon_item.dart';
import '../../core/theme/app_colors.dart';
import '../../data/addon_repository.dart';

class AdminRoomScreen extends StatefulWidget {
  const AdminRoomScreen({super.key});

  @override
  State<AdminRoomScreen> createState() => _AdminRoomScreenState();
}

class _AdminRoomScreenState extends State<AdminRoomScreen> {
  final _repository = AddonRepository();
  final _urlController = TextEditingController(text: AddonRepository.defaultCatalogUrl);
  List<AddonItem> _addons = const [];
  String _section = 'all';
  bool _loading = false;
  String? _error;
  String _activeUrl = AddonRepository.defaultCatalogUrl;

  List<AddonItem> get _visible => _section == 'all'
      ? _addons
      : _addons.where((item) => item.section == _section).toList(growable: false);

  @override
  void initState() {
    super.initState();
    _loadCatalog();
  }

  Future<void> _loadCatalog() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await _repository.fetchCatalog(_activeUrl);
      if (!mounted) return;
      setState(() {
        _addons = result;
        _loading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _error = error.toString().replaceFirst('Exception: ', '');
        _loading = false;
      });
    }
  }

  void _useCustomUrl() {
    final uri = Uri.tryParse(_urlController.text.trim());
    if (uri == null || (uri.scheme != 'https' && uri.scheme != 'http') || uri.host.isEmpty) {
      setState(() => _error = 'أدخل رابط HTTP أو HTTPS صالحاً.');
      return;
    }
    setState(() => _activeUrl = uri.toString());
    _loadCatalog();
  }

  @override
  void dispose() {
    _repository.dispose();
    _urlController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(
          title: const Text('غرفة الإدارة'),
          foregroundColor: AppColors.goldBright,
          backgroundColor: AppColors.background,
        ),
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.all(18),
            children: [
              _adminAction(
                icon: Icons.system_update_alt_rounded,
                title: 'تحديث التطبيق',
                detail: 'سيتم ربط فحص الإصدار وتنزيل التحديث بعد نقل خدمة التحديث الأصلية.',
                onTap: () => _notice('خدمة تحديث APK لم تُنقل بعد إلى Flutter.'),
              ),
              const SizedBox(height: 10),
              _adminAction(
                icon: Icons.upload_file_rounded,
                title: 'رفع إضافة CS3',
                detail: 'اختيار الملف وفحصه يحتاجان إلى جسر Android الخاص بمحرك CloudStream.',
                onTap: () => _notice('محرك تحميل وتشغيل CS3 لم يُربط بعد بواجهة Flutter.'),
              ),
              const SizedBox(height: 22),
              const Text('إضافة رابط مستودع', style: TextStyle(color: AppColors.goldBright, fontSize: 19, fontWeight: FontWeight.bold)),
              const SizedBox(height: 8),
              TextField(
                controller: _urlController,
                textDirection: TextDirection.ltr,
                decoration: InputDecoration(
                  hintText: 'https://example.com/plugins.json',
                  filled: true,
                  fillColor: AppColors.surface,
                  border: OutlineInputBorder(borderRadius: BorderRadius.circular(14)),
                  suffixIcon: IconButton(onPressed: _useCustomUrl, icon: const Icon(Icons.download_rounded, color: AppColors.gold)),
                ),
                onSubmitted: (_) => _useCustomUrl(),
              ),
              const SizedBox(height: 22),
              Row(children: [
                const Expanded(child: Text('كتالوج الإضافات', style: TextStyle(color: AppColors.goldBright, fontSize: 19, fontWeight: FontWeight.bold))),
                IconButton(onPressed: _loadCatalog, icon: const Icon(Icons.refresh)),
              ]),
              Wrap(
                spacing: 8,
                children: [
                  _filter('الكل', 'all'),
                  _filter('البث', 'live_tv'),
                  _filter('الأفلام', 'movies'),
                  _filter('المسلسلات', 'series'),
                ],
              ),
              const SizedBox(height: 12),
              if (_loading) const Center(child: Padding(padding: EdgeInsets.all(24), child: CircularProgressIndicator(color: AppColors.gold))),
              if (_error != null) _message(_error!, isError: true),
              if (!_loading && _error == null && _visible.isEmpty)
                _message('لا توجد إضافات في هذا التصنيف.'),
              ..._visible.map(_addonTile),
              const SizedBox(height: 14),
              const Text(
                'تنبيه: ظهور الإضافة في الكتالوج لا يعني تثبيتها أو تشغيلها. تحميل ملفات CS3 وفحصها وتشغيلها وتوجيه محتواها يتطلب إكمال جسر محرك CloudStream الأصلي.',
                style: TextStyle(color: AppColors.muted, fontSize: 12, height: 1.5),
              ),
            ],
          ),
        ),
      );

  Widget _filter(String label, String value) => ChoiceChip(
        label: Text(label),
        selected: _section == value,
        selectedColor: AppColors.gold.withValues(alpha: .2),
        onSelected: (_) => setState(() => _section = value),
      );

  Widget _adminAction({required IconData icon, required String title, required String detail, required VoidCallback onTap}) =>
      Card(
        color: AppColors.surface,
        child: ListTile(
          leading: Icon(icon, color: AppColors.gold, size: 30),
          title: Text(title, style: const TextStyle(fontWeight: FontWeight.bold)),
          subtitle: Text(detail, style: const TextStyle(color: AppColors.muted)),
          trailing: const Icon(Icons.chevron_left_rounded, color: AppColors.gold),
          onTap: onTap,
        ),
      );

  Widget _addonTile(AddonItem item) => Card(
        color: AppColors.surface,
        child: ListTile(
          leading: item.iconUrl.isEmpty
              ? const CircleAvatar(backgroundColor: AppColors.surfaceRaised, child: Icon(Icons.extension_rounded, color: AppColors.gold))
              : CircleAvatar(backgroundImage: NetworkImage(item.iconUrl), backgroundColor: AppColors.surfaceRaised),
          title: Text(item.name, maxLines: 1, overflow: TextOverflow.ellipsis),
          subtitle: Text('${item.section} • v${item.version} • ${item.language}', style: const TextStyle(color: AppColors.muted)),
          onTap: () => showDialog<void>(
            context: context,
            builder: (context) => AlertDialog(
              backgroundColor: AppColors.surface,
              title: Text(item.name),
              content: SingleChildScrollView(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(item.description.isEmpty ? 'لا يوجد وصف.' : item.description),
                const SizedBox(height: 10),
                Text('الأنواع: ${item.tvTypes.join(', ')}'),
                Text('المؤلفون: ${item.authors.join(', ')}'),
                const SizedBox(height: 10),
                SelectableText(item.url, textDirection: TextDirection.ltr),
              ])),
              actions: [TextButton(onPressed: () => Navigator.pop(context), child: const Text('إغلاق'))],
            ),
          ),
        ),
      );

  Widget _message(String text, {bool isError = false}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 14),
        child: Text(text, style: TextStyle(color: isError ? Colors.orangeAccent : AppColors.muted)),
      );

  void _notice(String message) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }
}
