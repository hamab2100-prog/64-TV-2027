// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/theme/app_colors.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key, required this.onAuthenticated});

  final ValueChanged<Map<String, dynamic>> onAuthenticated;

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  static const _channel = MethodChannel('64tv/cs3');
  final _username = TextEditingController();
  final _code = TextEditingController();
  bool _busy = false;
  bool _obscureCode = true;
  String? _error;

  @override
  void dispose() {
    _username.dispose();
    _code.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_busy) return;
    final username = _username.text.trim();
    final code = _code.text.trim();
    if (username.isEmpty || code.isEmpty) {
      setState(() => _error = 'أدخل اسم المستخدم ورمز الاشتراك.');
      return;
    }
    setState(() { _busy = true; _error = null; });
    try {
      final result = await _channel.invokeMapMethod<String, dynamic>(
        'login',
        {'username': username, 'code': code},
      );
      if (!mounted) return;
      if (result?['success'] == true && result?['isLoggedIn'] == true) {
        widget.onAuthenticated(Map<String, dynamic>.from(result!));
      } else {
        setState(() => _error = 'بيانات الدخول غير صحيحة أو الاشتراك غير مفعّل.');
      }
    } on PlatformException catch (error) {
      if (mounted) setState(() => _error = error.message ?? 'تعذر التحقق من بيانات الدخول.');
    } catch (error) {
      if (mounted) setState(() => _error = error.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: AppColors.background,
    body: SafeArea(
      child: LayoutBuilder(builder: (context, constraints) {
        final compact = constraints.maxWidth < 520;
        return Center(
          child: SingleChildScrollView(
            padding: EdgeInsets.all(compact ? 18 : 32),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 460),
              child: Container(
                padding: EdgeInsets.all(compact ? 22 : 30),
                decoration: BoxDecoration(
                  color: AppColors.surface,
                  borderRadius: BorderRadius.circular(24),
                  border: Border.all(color: AppColors.gold.withValues(alpha: .55)),
                  boxShadow: [
                    BoxShadow(color: AppColors.gold.withValues(alpha: .10), blurRadius: 30, spreadRadius: 2),
                  ],
                ),
                child: Column(mainAxisSize: MainAxisSize.min, children: [
                  Container(
                    width: 82,
                    height: 82,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      border: Border.all(color: AppColors.gold, width: 2),
                      gradient: const LinearGradient(colors: [AppColors.surfaceRaised, AppColors.background]),
                    ),
                    child: const Icon(Icons.live_tv_rounded, color: AppColors.goldBright, size: 42),
                  ),
                  const SizedBox(height: 16),
                  const Text('64 TV', style: TextStyle(color: AppColors.goldBright, fontSize: 30, fontWeight: FontWeight.w900, letterSpacing: 2)),
                  const SizedBox(height: 8),
                  const Text('تسجيل الدخول إلى حسابك', style: TextStyle(fontSize: 17, fontWeight: FontWeight.bold)),
                  const SizedBox(height: 24),
                  TextField(
                    controller: _username,
                    autofocus: true,
                    textInputAction: TextInputAction.next,
                    textDirection: TextDirection.ltr,
                    decoration: const InputDecoration(
                      labelText: 'اسم المستخدم',
                      prefixIcon: Icon(Icons.person_outline_rounded),
                      border: OutlineInputBorder(),
                    ),
                    onSubmitted: (_) => FocusScope.of(context).nextFocus(),
                  ),
                  const SizedBox(height: 14),
                  TextField(
                    controller: _code,
                    obscureText: _obscureCode,
                    textInputAction: TextInputAction.done,
                    textDirection: TextDirection.ltr,
                    decoration: InputDecoration(
                      labelText: 'رمز الاشتراك',
                      prefixIcon: const Icon(Icons.key_rounded),
                      border: const OutlineInputBorder(),
                      suffixIcon: IconButton(
                        onPressed: () => setState(() => _obscureCode = !_obscureCode),
                        icon: Icon(_obscureCode ? Icons.visibility_rounded : Icons.visibility_off_rounded),
                      ),
                    ),
                    onSubmitted: (_) => _submit(),
                  ),
                  if (_error != null) ...[
                    const SizedBox(height: 14),
                    Text(_error!, textAlign: TextAlign.center, style: const TextStyle(color: Colors.orangeAccent)),
                  ],
                  const SizedBox(height: 20),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      onPressed: _busy ? null : _submit,
                      style: FilledButton.styleFrom(
                        backgroundColor: AppColors.gold,
                        foregroundColor: Colors.black,
                        padding: const EdgeInsets.symmetric(vertical: 15),
                      ),
                      icon: _busy
                          ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.black))
                          : const Icon(Icons.login_rounded),
                      label: Text(_busy ? 'جارٍ التحقق...' : 'دخول'),
                    ),
                  ),
                  const SizedBox(height: 12),
                  const Text(
                    'يتطلب استخدام 64 TV حساب اشتراك صالحاً.',
                    textAlign: TextAlign.center,
                    style: TextStyle(color: AppColors.muted, fontSize: 12),
                  ),
                ]),
              ),
            ),
          ),
        );
      }),
    ),
  );
}
