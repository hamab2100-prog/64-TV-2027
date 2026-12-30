package com.example.data

import java.util.Locale

/**
 * Groups live channels into stable, user-friendly categories.
 * Classification rules are normalized once; classifyAll is called from Dispatchers.Default.
 */
object ChannelAutoClassifier {
    private val arabicDiacritics = Regex("[\\u064B-\\u065F\\u0670]")
    private val nonLettersOrDigits = Regex("[^\\p{L}\\p{N}]+")
    private val repeatedWhitespace = Regex("\\s+")
    private val leadingDecoration = Regex("""^\\s*[.\\-–—]+\\s*""")
    private val edgeAsterisks = Regex("""^\\*+|\\*+$""")
    private val genericGroups = setOf("other", "default", "live", "قنوات", "عام", "عامه", "غير مصنف")

    private data class CountryRule(val label: String, val markers: List<String>)

    private val countryRules = listOf(
        CountryRule("الجزائر", listOf("algeria", "algerian", "الجزائر", "الجزائري", "entv", "ennahar", "echourouk", "el heddaf", "el bilad", "النهار", "الشروق", "البلاد", "الهداف")),
        CountryRule("تونس", listOf("tunisia", "tunisian", "tunis", "تونس", "التونسية", "el hiwar tounsi", "nessma")),
        CountryRule("مصر", listOf("egypt", "egyptian", "مصر", "المصرية", "mbc masr", "dmc", "cbc", "on tv", "on e", "صدى البلد", "الحياة")),
        CountryRule("المغرب", listOf("morocco", "moroccan", "maroc", "المغرب", "المغربية", "medi1", "arryadia")),
        CountryRule("السعودية", listOf("saudi", "saudi arabia", "السعودية", "السعودي", "ssc")),
        CountryRule("قطر", listOf("qatar", "قطر", "الكاس", "alkass")),
        CountryRule("الإمارات", listOf("uae", "emirates", "emirati", "الإمارات", "ابوظبي", "أبوظبي", "دبي")),
        CountryRule("الكويت", listOf("kuwait", "الكويت", "الكويتية")),
        CountryRule("البحرين", listOf("bahrain", "البحرين", "البحرينية")),
        CountryRule("عُمان", listOf("oman", "سلطنة عمان", "عمان", "العمانية")),
        CountryRule("الأردن", listOf("jordan", "الأردن", "الاردن", "الأردنية", "رؤيا")),
        CountryRule("لبنان", listOf("lebanon", "لبنان", "اللبنانية", "lbc", "mtv lebanon", "الجديد")),
        CountryRule("سوريا", listOf("syria", "syrian", "سوريا", "السورية", "سوري")),
        CountryRule("العراق", listOf("iraq", "iraqi", "العراق", "العراقية", "الشرقية")),
        CountryRule("فلسطين", listOf("palestine", "palestinian", "فلسطين", "الفلسطينية")),
        CountryRule("ليبيا", listOf("libya", "libyan", "ليبيا", "الليبية")),
        CountryRule("السودان", listOf("sudan", "sudanese", "السودان", "السودانية")),
        CountryRule("اليمن", listOf("yemen", "yemeni", "اليمن", "اليمنية")),
        CountryRule("تركيا", listOf("turkey", "turkish", "تركيا", "التركية")),
        CountryRule("فرنسا", listOf("france", "french", "فرنسا", "الفرنسية")),
        CountryRule("بريطانيا", listOf("united kingdom", "britain", "british", "uk tv", "بريطانيا", "البريطانية")),
        CountryRule("أمريكا", listOf("usa", "united states", "american", "أمريكا", "الامريكية", "الأمريكية"))
    )

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace(arabicDiacritics, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .replace(nonLettersOrDigits, " ")
        .trim()
        .replace(repeatedWhitespace, " ")

    private val normalizedCountryRules = countryRules.map { rule -> rule.copy(markers = rule.markers.map(::normalize)) }
    private val cookingMarkers = listOf("cooking", "food", "kitchen", "chef", "recipe", "recipes", "طبخ", "مطبخ", "مأكولات", "وصفات", "شهيوات", "fatafeat", "فتافيت", "samira tv", "سميرة", "sofra", "سفرة").map(::normalize)
    private val sportsMarkers = listOf("sports", "sport", "football", "soccer", "رياضة", "رياضي", "كرة القدم", "الكورة").map(::normalize)
    private val newsMarkers = listOf("news", "news hd", "أخبار", "الاخبار", "الأخبار", "نشرة").map(::normalize)
    private val kidsMarkers = listOf("kids", "children", "cartoon", "cartoons", "كرتون", "أطفال", "اطفال", "صغار", "spacetoon", "space toon", "سبيستون", "طيور الجنة", "براعم", "ماجد", "mbc 3").map(::normalize)
    private val documentaryMarkers = listOf("documentary", "documentaries", "discovery", "national geographic", "وثائقي", "وثائقيات", "animal planet", "history channel", "nat geo").map(::normalize)
    private val religiousMarkers = listOf("quran", "islam", "religion", "religious", "قرآن", "القرآن", "اسلام", "إسلام", "دينية", "ديني", "السنة", "اقرأ", "اقرا", "المجد").map(::normalize)
    private val musicMarkers = listOf("music", "songs", "music tv", "موسيقى", "اغاني", "أغاني", "طرب", "mazzika", "ميلودي").map(::normalize)
    private val entertainmentMarkers = listOf("entertainment", "variety", "comedy", "ترفيه", "منوعات", "كوميديا").map(::normalize)
    private val specialSportsMarkers = listOf("bein sports", "beinsports", "bein max", "bein premium", "bein connect", "bein", "بين سبورت", "بي ان سبورت", "بين ماكس").map(::normalize)
    private val specialAlwanMarkers = listOf("alwan sports", "alwan sport", "alwan", "ألوان سبورت", "الوان سبورت", "ألوان الرياضية", "الوان الرياضية").map(::normalize)

    fun classify(item: PlaylistItem): PlaylistItem {
        if (!item.category.equals("LIVE", ignoreCase = true)) return item
        val group = classifyGroup(item.title, item.groupName)
        return if (group == item.groupName) item else item.copy(groupName = group)
    }

    fun classifyAll(items: List<PlaylistItem>): List<PlaylistItem> = items.map(::classify)

    fun sortGroups(groups: List<String>): List<String> {
        val orderedPrefixes = listOf(
            "beIN SPORTS", "ألوان سبورت", "الجزائر", "تونس", "مصر", "المغرب", "السعودية", "قطر",
            "الإمارات", "الكويت", "البحرين", "عُمان", "الأردن", "لبنان", "سوريا", "العراق",
            "فلسطين", "ليبيا", "السودان", "اليمن", "تركيا", "فرنسا", "بريطانيا", "أمريكا",
            "رياضة", "طبخ", "أخبار", "أطفال", "وثائقيات", "ديني", "موسيقى", "ترفيه", "قنوات أخرى"
        )
        fun rank(group: String): Int = orderedPrefixes.indexOfFirst { prefix ->
            group == prefix || group.startsWith("$prefix •")
        }.let { if (it < 0) orderedPrefixes.size else it }
        return groups.distinct().sortedWith(compareBy<String> { rank(it) }.thenBy { it })
    }

    fun classifyGroup(title: String, sourceGroup: String): String {
        val combined = listOf(normalize(title), normalize(sourceGroup)).filter { it.isNotBlank() }.joinToString(" ")
        if (containsAny(combined, specialSportsMarkers)) return "beIN SPORTS"
        if (containsAny(combined, specialAlwanMarkers)) return "ألوان سبورت"

        val country = normalizedCountryRules.firstOrNull { containsAny(combined, it.markers) }
        val genre = when {
            containsAny(combined, cookingMarkers) -> "طبخ"
            containsAny(combined, sportsMarkers) -> "رياضة"
            containsAny(combined, newsMarkers) -> "أخبار"
            containsAny(combined, kidsMarkers) -> "أطفال"
            containsAny(combined, documentaryMarkers) -> "وثائقيات"
            containsAny(combined, religiousMarkers) -> "ديني"
            containsAny(combined, musicMarkers) -> "موسيقى"
            containsAny(combined, entertainmentMarkers) -> "ترفيه"
            else -> null
        }
        if (country != null) return if (genre == null) country.label else "${country.label} • $genre"
        if (genre != null) return genre

        val original = sourceGroup.trim()
        return if (original.isBlank() || normalize(original) in genericGroups) {
            "قنوات أخرى"
        } else {
            original.replace(edgeAsterisks, "").replace(leadingDecoration, "").trim().ifBlank { "قنوات أخرى" }
        }
    }

    private fun containsAny(text: String, markers: List<String>): Boolean =
        markers.any { marker -> marker.isNotBlank() && text.contains(marker) }
}
