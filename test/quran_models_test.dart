import 'package:flutter_test/flutter_test.dart';
import 'package:sixty_four_tv/core/models/quran_models.dart';

void main() {
  test('Quran surah model reads Arabic names and ayah counts', () {
    final surah = QuranSurah.fromJson({
      'number': 1,
      'name': 'الفاتحة',
      'numberOfAyahs': 7,
      'revelationType': 'Meccan',
    });
    expect(surah.number, 1);
    expect(surah.name, 'الفاتحة');
    expect(surah.ayahCount, 7);
    expect(surah.revelationType, 'Meccan');
  });

  test('Quran ayah model preserves Arabic verse text and local number', () {
    final ayah = QuranAyah.fromJson({
      'numberInSurah': 2,
      'text': 'الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ',
      'page': 1,
    });
    expect(ayah.number, 2);
    expect(ayah.text, contains('الْحَمْدُ'));
    expect(ayah.page, 1);
  });

  test('reciter builds a padded MP3 Quran URL', () {
    const reciter = QuranReciter(name: 'قارئ', folder: 'afs', server: 8);
    expect(reciter.url(1), 'https://server8.mp3quran.net/afs/001.mp3');
    expect(reciter.url(114), 'https://server8.mp3quran.net/afs/114.mp3');
  });
}
