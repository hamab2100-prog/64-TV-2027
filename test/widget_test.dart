import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:sixty_four_tv/main.dart';

void main() {
  testWidgets('64 TV home displays the four primary sections', (tester) async {
    SharedPreferences.setMockInitialValues({});
    await tester.pumpWidget(const SixtyFourTvApp());
    await tester.pumpAndSettle();
    expect(find.text('64 TV'), findsOneWidget);
    expect(find.text('البث المباشر'), findsWidgets);
    expect(find.text('الأفلام'), findsWidgets);
    expect(find.text('المسلسلات'), findsWidgets);
    expect(find.text('القرآن الكريم'), findsWidgets);
  });

}
