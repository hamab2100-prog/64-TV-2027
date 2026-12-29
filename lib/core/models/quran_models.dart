class QuranSurah {
  const QuranSurah({required this.number, required this.name, required this.ayahCount, this.revelationType = ''});
  final int number;
  final String name;
  final int ayahCount;
  final String revelationType;

  factory QuranSurah.fromJson(Map<String, dynamic> json) => QuranSurah(
        number: (json['number'] as num).toInt(),
        name: json['name'] as String? ?? '',
        ayahCount: (json['numberOfAyahs'] as num?)?.toInt() ?? 0,
        revelationType: json['revelationType'] as String? ?? '',
      );
}

class QuranAyah {
  const QuranAyah({required this.number, required this.text, this.page = 0});
  final int number;
  final String text;
  final int page;

  factory QuranAyah.fromJson(Map<String, dynamic> json) => QuranAyah(
        number: (json['numberInSurah'] as num).toInt(),
        text: json['text'] as String? ?? '',
        page: (json['page'] as num?)?.toInt() ?? 0,
      );
}

class QuranReciter {
  const QuranReciter({required this.name, required this.folder, required this.server, this.imageUrl = ''});
  final String name;
  final String folder;
  final int server;
  final String imageUrl;

  String url(int surah) =>
      'https://server$server.mp3quran.net/$folder/${surah.toString().padLeft(3, '0')}.mp3';
}
