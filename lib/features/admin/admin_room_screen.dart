// ignore_for_file: deprecated_member_use

import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:file_picker/file_picker.dart';
import 'package:url_launcher/url_launcher.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/models/addon_item.dart';
import '../../core/theme/app_colors.dart';
import '../../data/addon_repository.dart';
import '../../data/app_update_repository.dart';

class AdminRoomScreen extends StatefulWidget {
  const AdminRoomScreen({super.key});

  @override
  State<AdminRoomScreen> createState() => _AdminRoomScreenState();
}

class _AdminRoomScreenState extends State<AdminRoomScreen> {
  static const _cs3 = MethodChannel('64tv/cs3');
  final _repository = AddonRepository();
  final _updateRepository = AppUpdateRepository();
  final _urlController = TextEditingController(text: AddonRepository.defaultCatalogUrl);
  List<AddonItem> _addons = const [];
  List<Map<String, dynamic>> _installedPlugins = const [];
  String _section = 'all';
  bool _loading = false;
  bool _checkingUpdate = false;
  bool _installingUpdate = false;
  String? _error;
  String _activeUrl = AddonRepository.defaultCatalogUrl;

  List<AddonItem> get _visible => _section == 'all'
      ? _addons
      : _addons.where((item) => item.section == _section).toList(growable: false);

  @override
  void initState() {
    super.initState();
    _restoreCatalogSource();
  }

  Future<void> _restoreCatalogSource() async {
    final prefs = await SharedPreferences.getInstance();
    final saved = prefs.getString('64tv.cs3.catalog_url');
    if (!mounted) return;
    if (saved != null && saved.isNotEmpty) {
      _activeUrl = saved;
      _urlController.text = saved;
    }
    await _loadCatalog();
  }

  Future<void> _checkForUpdates() async {
    setState(() => _checkingUpdate = true);
    try {
      final info = await _updateRepository.checkLatest();
      if (!mounted) return;
      setState(() => _checkingUpdate = false);
      await showDialog<void>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          backgroundColor: AppColors.surface,
          title: Text(info.updateAvailable ? 'يتوفر تحديث جديد' : 'التطبيق محدّث'),
          content: SingleChildScrollView(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text('الإصدار المثبت: ${info.currentVersion}'),
                Text('أحدث إصدار: ${info.latestVersion}'),
                if (info.assetName != null) Text('ملف التثبيت: ${info.assetName}'),
                if (info.sha256 != null) ...[
                  const SizedBox(height: 8),
                  const Text('بصمة الملف المنشورة:'),
                  SelectableText(info.sha256!, textDirection: TextDirection.ltr),
                ],
                if (info.releaseNotes.trim().isNotEmpty) ...[
                  const SizedBox(height: 12),
                  Text(info.releaseNotes, maxLines: 10, overflow: TextOverflow.ellipsis),
                ],
                const SizedBox(height: 10),
                const Text(
                  'يتم تنزيل ملف APK داخل التطبيق ثم التحقق من SHA-256 ومعرّف الحزمة وشهادة التوقيع قبل فتح مثبت Android. التثبيت النهائي يحتاج موافقتك، ويجب أن يطابق توقيع النسخة المثبتة.',
                  style: TextStyle(color: AppColors.muted, fontSize: 12),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(dialogContext), child: const Text('إغلاق')),
            if (info.releaseUrl.isNotEmpty)
              FilledButton(
                style: FilledButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
                onPressed: () async {
                  if (info.updateAvailable && info.downloadUrl != null) {
                    Navigator.pop(dialogContext);
                    await _downloadAndInstallUpdate(info.downloadUrl!, info.sha256 ?? '');
                  } else {
                    await launchUrl(Uri.parse(info.releaseUrl), mode: LaunchMode.externalApplication);
                    if (dialogContext.mounted) Navigator.pop(dialogContext);
                  }
                },
                child: Text(info.updateAvailable && info.downloadUrl != null ? 'تنزيل وتثبيت التحديث' : 'فتح صفحة الإصدار'),
              ),
          ],
        ),
      );
    } catch (error) {
      if (!mounted) return;
      setState(() => _checkingUpdate = false);
      _notice(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  Future<void> _downloadAndInstallUpdate(String url, String sha256) async {
    setState(() => _installingUpdate = true);
    _notice('جار تنزيل التحديث والتحقق من سلامة الملف وتوقيعه...');
    try {
      final result = await _cs3.invokeMapMethod<String, dynamic>(
        'downloadAndInstallApk',
        {'url': url, 'sha256': sha256},
      );
      if (!mounted) return;
      final status = result?['status']?.toString() ?? '';
      final message = result?['message']?.toString() ?? 'تعذر إكمال عملية التحديث.';
      _notice(message);
      if (status == 'installer_opened') {
        // Android now owns the final user-approved installation step.
      }
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر تنزيل أو تثبيت التحديث.');
    } catch (error) {
      if (mounted) _notice(error.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) setState(() => _installingUpdate = false);
    }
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
    await _loadInstalledPlugins();
  }


  Future<void> _loadInstalledPlugins() async {
    try {
      final result = await _cs3.invokeListMethod<dynamic>('listPlugins');
      if (!mounted) return;
      setState(() {
        _installedPlugins = (result ?? const [])
            .whereType<Map>()
            .map((item) => Map<String, dynamic>.from(item))
            .toList(growable: false);
      });
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر قراءة إضافات CS3.');
    } catch (_) {
      // The Android runtime is unavailable in widget-test or non-Android contexts.
    }
  }

  Future<void> _pickAndImportCs3() async {
    try {
      final selection = await FilePicker.platform.pickFiles(
        type: FileType.custom,
        allowedExtensions: const ['cs3'],
        withReadStream: true,
      );
      if (selection == null) return;
      final file = selection.files.single;
      const maxBytes = 20 * 1024 * 1024;
      if (file.size > maxBytes) {
        _notice('يجب ألا يتجاوز حجم ملف CS3 مقدار 20 MB.');
        return;
      }
      Uint8List? bytes = file.bytes;
      if (bytes == null && file.readStream != null) {
        final builder = BytesBuilder(copy: false);
        var total = 0;
        await for (final chunk in file.readStream!) {
          total += chunk.length;
          if (total > maxBytes) throw Exception('حجم ملف CS3 يتجاوز 20 MB.');
          builder.add(chunk);
        }
        bytes = builder.takeBytes();
      }
      if (bytes == null || bytes.isEmpty) {
        _notice('تعذر قراءة الملف المختار. أعد اختياره.');
        return;
      }
      if (bytes.length > maxBytes) {
        _notice('حجم ملف CS3 يتجاوز 20 MB.');
        return;
      }
      final imported = await _cs3.invokeMapMethod<String, dynamic>(
        'importCs3',
        {'bytes': bytes, 'fileName': file.name},
      );
      if (imported == null) throw Exception('لم يرجع محرك CS3 تقرير الفحص.');
      await _finishUnsignedApproval(imported);
      await _loadInstalledPlugins();
      if (mounted) _notice('تم فحص الإضافة وحفظها متوقفة. فعّلها بعد مراجعة التقرير.');
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'فشل استيراد CS3.');
    } catch (error) {
      if (mounted) _notice(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  Future<void> _installCatalogItem(AddonItem item) async {
    try {
      final results = await _cs3.invokeListMethod<dynamic>('addUrl', {
        'url': item.url,
        'name': item.name,
        'description': item.description,
        'version': item.version,
        'iconUrl': item.iconUrl,
        'tvTypes': item.tvTypes,
        'repoUrl': item.repositoryUrl.isNotEmpty ? item.repositoryUrl : _activeUrl,
      });
      for (final value in results ?? const []) {
        if (value is Map) {
          await _finishUnsignedApproval(Map<String, dynamic>.from(value));
        }
      }
      await _loadInstalledPlugins();
      if (mounted) _notice('اكتمل تنزيل وفحص ملفات الإضافة. لم يتم تشغيلها تلقائياً.');
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر تنزيل الإضافة.');
    } catch (error) {
      if (mounted) _notice(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  Future<void> _finishUnsignedApproval(Map<String, dynamic> report) async {
    if (report['requiresApproval'] != true) return;
    final pluginId = report['pluginId'] as String? ?? '';
    final sha = report['sha256'] as String? ?? '';
    if (pluginId.isEmpty || sha.isEmpty || !mounted) return;
    final approved = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        backgroundColor: AppColors.surface,
        title: const Text('إضافة غير موقعة رقمياً'),
        content: Text(
          'اسم الإضافة: ${report['name'] ?? 'غير معروف'}\n\nبصمة SHA-256:\n$sha'
          '\n\nهذه البصمة تتحقق من عدم تغير الملف بعد موافقتك، لكنها لا تثبت هوية الناشر ولا أن الكود آمن. '
          'ملفات CS3 تعمل داخل عملية التطبيق وليست معزولة بصندوق حماية. هل توافق على هذه النسخة المحددة؟',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(dialogContext, false), child: const Text('رفض')),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('أوافق على هذه البصمة'),
          ),
        ],
      ),
    );
    if (approved == true) {
      await _cs3.invokeMethod('approveUnsigned', {'pluginId': pluginId, 'sha256': sha});
      await _loadInstalledPlugins();
    }
  }

  Future<void> _togglePlugin(Map<String, dynamic> plugin, bool enabled) async {
    final pluginId = plugin['pluginId'] as String? ?? '';
    if (pluginId.isEmpty) return;
    if (enabled) {
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          backgroundColor: AppColors.surface,
          title: const Text('تأكيد تشغيل الإضافة'),
          content: Text(
            'سيتم تشغيل ${plugin['name'] ?? 'الإضافة'} داخل عملية 64 TV وبصلاحيات التطبيق. '
            'محرك CS3 لا يوفر عزلاً أمنياً للكود. لا تشغّل إلا الملفات التي تثق بمصدرها.',
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(dialogContext, false), child: const Text('إلغاء')),
            FilledButton(
              style: FilledButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
              onPressed: () => Navigator.pop(dialogContext, true),
              child: const Text('تشغيل'),
            ),
          ],
        ),
      );
      if (confirmed != true) return;
    }
    try {
      await _cs3.invokeMethod('setEnabled', {'pluginId': pluginId, 'enabled': enabled});
      await _loadInstalledPlugins();
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر تغيير حالة الإضافة.');
    }
  }

  Future<void> _refreshPlugin(Map<String, dynamic> plugin) async {
    final pluginId = plugin['pluginId']?.toString() ?? '';
    if (pluginId.isEmpty) return;
    try {
      await _cs3.invokeListMethod<dynamic>('refreshPlugin', {'pluginId': pluginId});
      await _loadInstalledPlugins();
      final refreshed = _installedPlugins.cast<Map<String, dynamic>?>().firstWhere(
        (entry) => entry?['pluginId']?.toString() == pluginId,
        orElse: () => null,
      );
      final stage = refreshed?['runtimeStage']?.toString() ?? '';
      final error = (refreshed?['runtimeError'] ?? refreshed?['lastError'])?.toString();
      if (!mounted) return;
      if (stage == 'ERROR') {
        _notice(error?.isNotEmpty == true ? error! : 'فشل تحديث محتوى الإضافة.');
      } else if (stage == 'CACHED') {
        _notice('تعذر جلب محتوى جديد؛ ما زالت النسخة المحفوظة متاحة.');
      } else {
        _notice('اكتمل تحديث محتوى الإضافة.');
      }
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر تحديث محتوى الإضافة.');
    } catch (error) {
      if (mounted) _notice(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  Future<void> _setPluginRouting(
    Map<String, dynamic> plugin,
    Set<String> sections, {
    required bool manual,
  }) async {
    final pluginId = plugin['pluginId']?.toString() ?? '';
    if (pluginId.isEmpty) return;
    try {
      await _cs3.invokeMethod('updatePluginRouting', {
        'pluginId': pluginId,
        'sections': sections.toList(),
        'manual': manual,
      });
      await _loadInstalledPlugins();
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر حفظ توجيه الإضافة.');
    } catch (error) {
      if (mounted) _notice(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  Future<void> _removePlugin(Map<String, dynamic> plugin) async {
    final pluginId = plugin['pluginId'] as String? ?? '';
    if (pluginId.isEmpty) return;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        backgroundColor: AppColors.surface,
        title: const Text('حذف الإضافة'),
        content: Text('هل تريد حذف ${plugin['name'] ?? 'هذه الإضافة'} وبياناتها المخزنة؟'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(dialogContext, false), child: const Text('إلغاء')),
          FilledButton(onPressed: () => Navigator.pop(dialogContext, true), child: const Text('حذف')),
        ],
      ),
    );
    if (confirmed != true) return;
    try {
      await _cs3.invokeMethod('removePlugin', {'pluginId': pluginId});
      await _loadInstalledPlugins();
    } on PlatformException catch (error) {
      if (mounted) _notice(error.message ?? 'تعذر حذف الإضافة.');
    }
  }

  Future<void> _useCustomUrl() async {
    final uri = Uri.tryParse(_urlController.text.trim());
    if (uri == null || (uri.scheme != 'https' && uri.scheme != 'http') || uri.host.isEmpty) {
      setState(() => _error = 'أدخل رابط HTTP أو HTTPS صالحاً.');
      return;
    }
    final url = uri.toString();
    if (uri.path.toLowerCase().endsWith('.cs3')) {
      try {
        final results = await _cs3.invokeListMethod<dynamic>('addUrl', {'url': url});
        for (final value in results ?? const []) {
          if (value is Map) await _finishUnsignedApproval(Map<String, dynamic>.from(value));
        }
        await _loadInstalledPlugins();
        if (mounted) _notice('تم تنزيل وفحص ملف CS3 من الرابط وحفظه متوقفاً.');
      } on PlatformException catch (error) {
        if (mounted) _notice(error.message ?? 'تعذر تنزيل ملف CS3 من الرابط.');
      } catch (error) {
        if (mounted) _notice(error.toString().replaceFirst('Exception: ', ''));
      }
      return;
    }
    setState(() => _activeUrl = url);
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('64tv.cs3.catalog_url', url);
    await _loadCatalog();
  }

  @override
  void dispose() {
    _repository.dispose();
    _updateRepository.dispose();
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
                detail: _checkingUpdate ? 'جارٍ فحص أحدث إصدار...' : _installingUpdate ? 'جار تنزيل التحديث والتحقق منه...' : 'فحص الإصدار وتنزيل APK والتحقق من توقيعه قبل التثبيت.',
                onTap: (_checkingUpdate || _installingUpdate) ? null : _checkForUpdates,
              ),
              const SizedBox(height: 10),
              _adminAction(
                icon: Icons.upload_file_rounded,
                title: 'رفع إضافة CS3',
                detail: 'اختيار الملف وفحصه يحتاجان إلى جسر Android الخاص بمحرك CloudStream.',
                onTap: _pickAndImportCs3,
              ),
              const SizedBox(height: 22),
              const Text('رابط مستودع أو ملف CS3', style: TextStyle(color: AppColors.goldBright, fontSize: 19, fontWeight: FontWeight.bold)),
              const SizedBox(height: 8),
              TextField(
                controller: _urlController,
                textDirection: TextDirection.ltr,
                decoration: InputDecoration(
                  hintText: 'https://example.com/plugins.json أو plugin.cs3',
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
              const SizedBox(height: 22),
              Row(children: [
                const Expanded(child: Text('إضافات CS3 المثبتة', style: TextStyle(color: AppColors.goldBright, fontSize: 19, fontWeight: FontWeight.bold))),
                IconButton(onPressed: _loadInstalledPlugins, icon: const Icon(Icons.refresh)),
              ]),
              if (_installedPlugins.isEmpty)
                _message('لم تُضف أي ملفات CS3 بعد.'),
              ..._installedPlugins.map(_installedPluginTile),
              const SizedBox(height: 14),
              const Text(
                'تنبيه أمني: تنزيل الإضافة لا يشغّلها تلقائياً. افحص تقرير التوافق، وراجع مصدر الملف وبصمته، ثم فعّلها يدوياً. كود CS3 يعمل داخل عملية التطبيق وليس في صندوق حماية معزول.',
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

  Widget _adminAction({required IconData icon, required String title, required String detail, required VoidCallback? onTap}) =>
      Card(
        color: AppColors.surface,
        child: ListTile(
          autofocus: title == 'تحديث التطبيق',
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
              actions: [
                TextButton(onPressed: () => Navigator.pop(context), child: const Text('إغلاق')),
                FilledButton(
                  style: FilledButton.styleFrom(backgroundColor: AppColors.gold, foregroundColor: Colors.black),
                  onPressed: () {
                    Navigator.pop(context);
                    _installCatalogItem(item);
                  },
                  child: const Text('تنزيل وفحص'),
                ),
              ],
            ),
          ),
        ),
      );


  Widget _installedPluginTile(Map<String, dynamic> plugin) {
    final enabled = plugin['enabled'] == true;
    final signed = plugin['hasSignature'] == true;
    final approved = plugin['userApprovedUnsigned'] == true &&
        plugin['approvedSha256'] == plugin['sha256'];
    final status = plugin['runtimeStage']?.toString() ?? 'IDLE';
    final error = (plugin['runtimeError'] ?? plugin['lastError'])?.toString();
    final trustLabel = signed ? 'توقيع موثّق' : (approved ? 'موافَق على البصمة' : 'غير موقعة');
    final sections = (plugin['sections'] as List<dynamic>? ?? const [])
        .map((value) => value.toString()).toSet();
    final manualRouting = plugin['isManualRouting'] == true;
    const routeOptions = [
      ('LIVE', 'البث'),
      ('MOVIE', 'الأفلام'),
      ('SERIES', 'المسلسلات'),
    ];
    return Card(
      color: AppColors.surface,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            const Icon(Icons.extension_rounded, color: AppColors.gold),
            const SizedBox(width: 10),
            Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(plugin['name']?.toString() ?? 'إضافة CS3', style: const TextStyle(fontWeight: FontWeight.bold)),
              Text('الحالة: $status • $trustLabel',
                  style: const TextStyle(color: AppColors.muted, fontSize: 11)),
            ])),
            if (enabled)
              IconButton(
                tooltip: 'تحديث محتوى الإضافة',
                onPressed: () => _refreshPlugin(plugin),
                icon: const Icon(Icons.refresh_rounded, color: AppColors.gold),
              ),
            Switch(
              value: enabled,
              activeColor: AppColors.gold,
              onChanged: (value) => _togglePlugin(plugin, value),
            ),
            IconButton(
              tooltip: 'حذف الإضافة',
              onPressed: () => _removePlugin(plugin),
              icon: const Icon(Icons.delete_outline_rounded, color: Colors.orangeAccent),
            ),
          ]),
          if ((plugin['compatibilityNote']?.toString() ?? '').isNotEmpty)
            Padding(
              padding: const EdgeInsets.only(left: 8, right: 8, bottom: 6),
              child: Text(plugin['compatibilityNote'].toString(),
                  style: const TextStyle(color: AppColors.muted, fontSize: 11)),
            ),
          if (error != null && error.isNotEmpty)
            Padding(
              padding: const EdgeInsets.only(left: 8, right: 8, bottom: 6),
              child: Text(error, style: const TextStyle(color: Colors.orangeAccent, fontSize: 11)),
            ),
          Padding(
            padding: const EdgeInsets.only(left: 8, right: 8, bottom: 6),
            child: Wrap(
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: 6,
              runSpacing: 4,
              children: [
                const Text('توجيه الأقسام:', style: TextStyle(color: AppColors.muted, fontSize: 11)),
                ...routeOptions.map((option) => FilterChip(
                      label: Text(option.$2),
                      selected: sections.contains(option.$1),
                      onSelected: (selected) {
                        final next = Set<String>.from(sections);
                        if (selected) {
                          next.add(option.$1);
                        } else {
                          next.remove(option.$1);
                        }
                        _setPluginRouting(plugin, next, manual: true);
                      },
                    )),
                ActionChip(
                  label: const Text('تلقائي'),
                  avatar: Icon(manualRouting ? Icons.auto_mode : Icons.check, size: 15),
                  onPressed: () => _setPluginRouting(plugin, const {}, manual: false),
                ),
              ],
            ),
          ),
          if (!signed && !approved)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: TextButton(
                onPressed: () => _finishUnsignedApproval(plugin),
                child: const Text('مراجعة بصمة SHA-256 والموافقة'),
              ),
            ),
        ]),
      ),
    );
  }

  Widget _message(String text, {bool isError = false}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 14),
        child: Text(text, style: TextStyle(color: isError ? Colors.orangeAccent : AppColors.muted)),
      );

  void _notice(String message) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }
}
