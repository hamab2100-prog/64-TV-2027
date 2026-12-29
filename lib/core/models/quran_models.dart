class QuranSurah {
  const QuranSurah({required this.number, required this.name, required this.ayahCount});
  final int number;
  final String name;
  final int ayahCount;

  factory QuranSurah.fromJson(Map<String, dynamic> json) => QuranSurah(
        number: (json['number'] as num).toInt(),
        name: json['name'] as String? ?? '',
        ayahCount: (json['numberOfAyahs'] as num?)?.toInt() ?? 0,
      );
}

class QuranAyah {
  const QuranAyah({required this.number, required this.text});
  final int number;
  final String text;

  factory QuranAyah.fromJson(Map<String, dynamic> json) => QuranAyah(
        number: (json['numberInSurah'] as num).toInt(),
        text: json['text'] as String? ?? '',
      );
}

class QuranReciter {
  const QuranReciter({required this.name, required this.folder, required this.server});
  final String name;
  final String folder;
  final int server;

  String url(int surah) =>
      'https://server$server.mp3quran.net/$folder/${surah.toString().padLeft(3, '0')}.mp3';
}
