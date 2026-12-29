import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:sixty_four_tv/main.dart';

void main() {
  testWidgets('64 TV home displays the four primary sections', (tester) async {
    SharedPreferences.setMockInitialValues({});
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel('64tv/cs3'),
      (call) async {
        if (call.method == 'getSession') {
          return {'isLoggedIn': true, 'username': 'test', 'plan': 'Test', 'expirationDate': 'Never'};
        }
        return null;
      },
    );
    await tester.pumpWidget(const SixtyFourTvApp());
    await tester.pumpAndSettle();
    expect(find.text('64 TV'), findsOneWidget);
    expect(find.text('البث المباشر'), findsWidgets);
    expect(find.text('الأفلام'), findsWidgets);
    expect(find.text('المسلسلات'), findsWidgets);
    expect(find.text('القرآن الكريم'), findsWidgets);
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel('64tv/cs3'), null,
    );
  });
  testWidgets('64 TV requires subscription login when no session exists', (tester) async {
    SharedPreferences.setMockInitialValues({});
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel('64tv/cs3'),
      (call) async {
        if (call.method == 'getSession') {
          return {'isLoggedIn': false, 'username': 'Guest', 'plan': 'None', 'expirationDate': 'Expired'};
        }
        if (call.method == 'login') {
          return {'success': false, 'isLoggedIn': false};
        }
        return null;
      },
    );
    await tester.pumpWidget(const SixtyFourTvApp());
    await tester.pumpAndSettle();
    expect(find.text('تسجيل الدخول إلى حسابك'), findsOneWidget);
    expect(find.text('رمز الاشتراك'), findsOneWidget);
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel('64tv/cs3'), null,
    );
  });

}
