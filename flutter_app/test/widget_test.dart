import 'package:flutter_test/flutter_test.dart';
import 'package:sixty_four_tv/main.dart';

void main() {
  testWidgets('shows the four primary destinations in the shared home shell', (tester) async {
    await tester.pumpWidget(const SixtyFourTvApp());
    expect(find.text('البث المباشر'), findsOneWidget);
    expect(find.text('الأفلام'), findsOneWidget);
    expect(find.text('المسلسلات'), findsOneWidget);
    expect(find.text('القرآن الكريم'), findsOneWidget);
  });
}
