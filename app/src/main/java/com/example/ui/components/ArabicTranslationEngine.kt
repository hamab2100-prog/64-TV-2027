package com.example.ui.components

import java.util.Locale

object ArabicTranslationEngine {

    // Cache of mapped common leagues
    private val leagueTranslations = mapOf(
        "world cup" to "كأس العالم",
        "fifa world cup" to "كأس العالم",
        "world cup - qualification" to "تصفيات كأس العالم",
        "world cup qualification" to "تصفيات كأس العالم",
        "africa cup of nations" to "كأس أمم إفريقيا",
        "africa cup of nations - qualification" to "تصفيات كأس أمم إفريقيا",
        "afcon" to "كأس أمم إفريقيا",
        "uefa champions league" to "دوري أبطال أوروبا",
        "champions league" to "دوري أبطال أوروبا",
        "uefa europa league" to "الدوري الأوروبي",
        "europa league" to "الدوري الأوروبي",
        "uefa conference league" to "دوري المؤتمر الأوروبي",
        "conference league" to "دوري المؤتمر الأوروبي",
        "premier league" to "الدوري الإنجليزي الممتاز",
        "la liga" to "الدوري الإسباني",
        "primera division" to "الدوري الإسباني",
        "serie a" to "الدوري الإيطالي",
        "bundesliga" to "الدوري الألماني",
        "ligue 1" to "الدوري الفرنسي",
        "saudi pro league" to "دوري روشن السعودي",
        "saudi league" to "الدوري السعودي",
        "egyptian premier league" to "الدوري المصري الممتاز",
        "egyptian league" to "الدوري المصري",
        "qatar stars league" to "دوري نجوم قطر",
        "tunisian ligue professionnelle 1" to "الرابطة التونسية المحترفة الأولى",
        "tunisian ligue 1" to "الرابطة التونسية المحترفة الأولى",
        "botola pro" to "البطولة المغربية الاحترافية",
        "morocco botola pro" to "البطولة المغربية الاحترافية",
        "algerian ligue 1" to "الرابطة الجزائرية المحترفة الأولى",
        "algerian league" to "الدوري الجزائري",
        "eredivisie" to "الدوري الهولندي",
        "primeira liga" to "الدوري البرتغالي",
        "super lig" to "الدوري التركي الممتاز",
        "belgian pro league" to "الدوري البلجيكي المحترف",
        "caf champions league" to "دوري أبطال إفريقيا",
        "caf confederation cup" to "كأس الكونفدرالية الإفريقية",
        "nations league" to "دوري الأمم الأوروبية",
        "uefa nations league" to "دوري الأمم الأوروبية",
        "friendlies" to "مباريات ودية دولية",
        "international friendlies" to "مباريات ودية دولية",
        "club friendlies" to "مباريات ودية للأندية"
    )

    // Cache of mapped country and team names
    private val teamTranslations = mapOf(
        // European Clubs
        "real madrid" to "ريال مدريد",
        "barcelona" to "برشلونة",
        "fc barcelona" to "برشلونة",
        "atletico madrid" to "أتلتيكو مدريد",
        "sevilla" to "إشبيلية",
        "real sociedad" to "ريال سوسيداد",
        "real betis" to "ريال بيتيس",
        "villarreal" to "فياريال",
        "athletic club" to "أتلتيك بيلباو",
        "valencia" to "فالنسيا",
        "celta vigo" to "سيلتا فيغو",
        "getafe" to "خيتافي",
        "osasuna" to "أوساسونا",
        "manchester city" to "مانشستر سيتي",
        "manchester united" to "مانشستر يونايتد",
        "liverpool" to "ليفربول",
        "arsenal" to "أرسنال",
        "chelsea" to "تشيلسي",
        "tottenham" to "توتنهام",
        "tottenham hotspur" to "توتنهام",
        "aston villa" to "أستون فيلا",
        "newcastle" to "نيوكاسل",
        "newcastle united" to "نيوكاسل",
        "west ham" to "وست هام",
        "west ham united" to "وست هام",
        "brighton" to "برايتon",
        "everton" to "إيفرتون",
        "leicester" to "ليستر سيتي",
        "leicester city" to "ليستر سيتي",
        "wolves" to "وولفرهامبتون",
        "wolverhampton wanderers" to "وولفرهامبتون",
        "crystal palace" to "كريستال بالاس",
        "brentford" to "برينتفورد",
        "fulham" to "فولهام",
        "bournemouth" to "بورنموث",
        "juventus" to "يوفنتوس",
        "ac milan" to "ميلان",
        "inter" to "إنتر ميلان",
        "inter milan" to "إنتر ميلان",
        "roma" to "روما",
        "as roma" to "روما",
        "lazio" to "لاتسيو",
        "napoli" to "نابولي",
        "atalanta" to "أتالانتا",
        "fiorentina" to "فيورنتينا",
        "bologna" to "بولونيا",
        "monza" to "مونزا",
        "torino" to "تورينو",
        "udinese" to "أودينيزي",
        "empoli" to "إمبولي",
        "bayern munich" to "بايرن ميونخ",
        "fc bayern munich" to "بايرن ميونخ",
        "dortmund" to "بوروسيا دورتموند",
        "borussia dortmund" to "بوروسيا دورتموند",
        "bayer leverkusen" to "باير ليفركوزن",
        "rb leipzig" to "لايبزيغ",
        "eintracht frankfurt" to "آينتراخت فرانكفورت",
        "stuttgart" to "شتوتغارت",
        "vfb stuttgart" to "شتوتغارت",
        "wolfsburg" to "فولفسبورغ",
        "vfl wolfsburg" to "فولفسبورغ",
        "borussia monchengladbach" to "بوروسيا مونشنغلادباخ",
        "monchengladbach" to "بوروسيا مونشنغلادباخ",
        "freiburg" to "فرايبورغ",
        "sc freiburg" to "فرايبورغ",
        "paris saint germain" to "باريس سان جيرمان",
        "paris saint-germain" to "باريس سان جيرمان",
        "psg" to "باريس سان جيرمان",
        "marseille" to "مارسيليا",
        "olympique marseille" to "مارسيليا",
        "lyon" to "ليون",
        "olympique lyon" to "ليون",
        "monaco" to "موناكو",
        "as monaco" to "موناكو",
        "lille" to "ليل",
        "losc lille" to "ليل",
        "lens" to "لانس",
        "rc lens" to "لانس",
        "nice" to "نيس",
        "ogc nice" to "نيس",
        "rennes" to "رين",
        "stade rennais" to "رين",

        // Saudi Clubs
        "al hilal" to "الهلال",
        "alhilal" to "الهلال",
        "al-hilal" to "الهلال",
        "al nassr" to "النصر",
        "alnassr" to "النصر",
        "al-nassr" to "النصر",
        "al ittihad" to "الاتحاد",
        "al-ittihad" to "الاتحاد",
        "al ahli" to "الأهلي السعودي",
        "al-ahli" to "الأهلي السعودي",
        "al shabab" to "الشباب",
        "al-shabab" to "الشباب",
        "al ettifaq" to "الاتفاق",
        "al-ettifaq" to "الاتفاق",
        "al taawon" to "التعاون",
        "al-taawon" to "التعاون",
        "al fateh" to "الفتح",
        "al-fateh" to "الفتح",
        "al fayha" to "الفيحاء",
        "al-fayha" to "الفيحاء",
        "al khaleej" to "الخليج",
        "al riyadh" to "الرياض",
        "damac" to "ضمك",
        "al raed" to "الرائد",
        "al wehda" to "الوحدة",
        "al-wehda" to "الوحدة",
        "al tai" to "الطائي",
        "al-tai" to "الطائي",
        "al akhdoud" to "الأخدود",
        "al-akhdoud" to "الأخدود",
        "al okhdood" to "الأخدود",
        "hazem" to "الحزم",
        "al hazem" to "الحزم",

        // Egyptian Clubs
        "al ahly" to "الأهلي",
        "alahly" to "الأهلي",
        "zamalek" to "الزمالك",
        "pyramids" to "بيراميدز",
        "pyramids fc" to "بيراميدز",
        "future" to "مودرن سبورت",
        "modern future" to "مودرن سبورت",
        "modern sport" to "مودرن سبورت",
        "al masry" to "المصري البورسعيدي",
        "al ittihad al sakandary" to "الاتحاد السكندري",
        "smouha" to "سموحة",
        "ceramica cleopatra" to "سيراميكا كليوباترا",
        "pharco" to "فاركو",
        "ismaily" to "الإسماعيلي",
        "national bank of egypt" to "البنك الأهلي",
        "bank al ahly" to "البنك الأهلي",
        "tala'ea el gaish" to "طلائع الجيش",
        "el gaish" to "طلائع الجيش",
        "arab contractors" to "المقاولون العرب",
        "el dakhleya" to "الداخلية",
        "baladiyat el mahalla" to "بلدية المحلة",
        "el gouna" to "الجونة",
        "gouna" to "الجونة",
        "zed" to "زد إف سي",
        "zed fc" to "زد إف سي",

        // Tunisian Clubs
        "esperance tunis" to "الترجي التونسي",
        "esperance de tunis" to "الترجي التونسي",
        "esperance" to "الترجي",
        "club africain" to "النادي الإفريقي",
        "etoile sahel" to "النجم الساحلي",
        "etoile du sahel" to "النجم الساحلي",
        "cs sfaxien" to "النادي الصفاقسي",
        "sfaxien" to "الصفاقسي",
        "us monastir" to "الاتحاد المنستيري",
        "stade tunisien" to "الملعب التونسي",

        // Moroccan Clubs
        "wydad ac" to "الوداد الرياضي",
        "wydad casablanca" to "الوداد الرياضي",
        "wydad" to "الوداد",
        "raja casablanca" to "الرجاء الرياضي",
        "raja club athletic" to "الرجاء الرياضي",
        "raja" to "الرجاء",
        "far rabat" to "الجيش الملكي",
        "as far" to "الجيش الملكي",
        "rs berkane" to "نهضة بركان",
        "renaissance berkane" to "نهضة بركان",
        "fus rabat" to "الفتح الرباطي",
        "moghreb tetouan" to "المغرب التطواني",
        "ittihad tanger" to "اتحاد طنجة",
        "hassania agadir" to "حسنية أكادير",

        // Algerian Clubs
        "cr belouizdad" to "شباب بلوزداد",
        "usm alger" to "اتحاد الجزائر",
        "mc alger" to "مولودية الجزائر",
        "js kabylie" to "شبيبة القبائل",
        "es setif" to "وفاق سطيف",
        "cs constantine" to "شباب قسنطينة",
        "paradou ac" to "نادي بارادو",
        "mc oran" to "مولودية وهران",
        "asolef" to "جمعية الشلف",
        "aso chlef" to "جمعية الشلف",
        "saoura" to "شبيبة الساورة",
        "js saoura" to "شبيبة الساورة",
        "usm khenchela" to "اتحاد خنشلة",
        "el bayadh" to "مولودية البيض",

        // Qatari Clubs
        "al-sadd" to "السد القطري",
        "al sadd" to "السد القطري",
        "al-duhail" to "الدحيل",
        "al duhail" to "الدحيل",
        "al-rayyan" to "الريان",
        "al rayyan" to "الريان",
        "al-gharafa" to "الغرافة",
        "al gharafa" to "الغرافة",
        "al-arabi" to "العربي",
        "al arabi" to "العربي",
        "al-wakrah" to "الوكرة",
        "al wakrah" to "الوكرة",
        "umm salal" to "أم صلال",
        "قطر" to "نادي قطر",
        "qatar sc" to "نادي قطر",

        // National Teams
        "argentina" to "الأرجنتين",
        "brazil" to "البرازيل",
        "france" to "فرنسا",
        "england" to "إنجلترا",
        "spain" to "إسبانيا",
        "germany" to "ألمانيا",
        "italy" to "إيطاليا",
        "portugal" to "البرتغال",
        "netherlands" to "هولندا",
        "belgium" to "بلجيكا",
        "croatia" to "كرواتيا",
        "morocco" to "المغرب",
        "algeria" to "الجزائر",
        "tunisia" to "تونس",
        "egypt" to "مصر",
        "saudi arabia" to "السعودية",
        "senegal" to "السنغال",
        "cameroon" to "الكاميرون",
        "ivory coast" to "ساحل العاج",
        "nigeria" to "نيجيريا",
        "ghana" to "غانا",
        "mali" to "مالي",
        "mauritania" to "موريتانيا",
        "burkina faso" to "بوركينا فاسو",
        "south africa" to "جنوب أفريقيا",
        "congo dr" to "جمهورية الكونغو",
        "dr congo" to "جمهورية الكونغو",
        "japan" to "اليابان",
        "south korea" to "كوريا الجنوبية",
        "australia" to "أستراليا",
        "qatar" to "قطر",
        "jordan" to "الأردن",
        "uae" to "الإمارات",
        "syria" to "سوريا",
        "iraq" to "العراق",
        "lebanon" to "لبنان",
        "palestine" to "فلسطين",
        "yemen" to "اليمن",
        "oman" to "عمان",
        "bahrain" to "البحرين",
        "kuwait" to "الكويت",
        "usa" to "أمريكا",
        "united states" to "أمريكا",
        "mexico" to "المكسيك",
        "canada" to "كندا",
        "uruguay" to "الأوروغواي",
        "chile" to "تشيلي"
    )

    fun translateLeague(englishLeague: String): String {
        val clean = englishLeague.lowercase(Locale.ROOT).trim()
        
        // Exact match
        leagueTranslations[clean]?.let { return it }

        // Loose starts-with matches
        for ((key, value) in leagueTranslations) {
            if (clean.contains(key) || key.contains(clean)) {
                return value
            }
        }

        // Clean common prefixes but keep original if not matched
        return englishLeague
            .replace("UEFA ", "دوري ")
            .replace("Champions League", "دوري الأبطال")
            .replace("Cup", "كأس")
            .replace("League", "دوري")
    }

    fun translateTeam(englishTeam: String): String {
        val clean = englishTeam.lowercase(Locale.ROOT).trim()

        // Exact match
        teamTranslations[clean]?.let { return it }

        // Loose containing matches
        for ((key, value) in teamTranslations) {
            if (clean == key || clean.startsWith(key) || key.startsWith(clean)) {
                return value
            }
        }

        // Support partial words
        val parts = clean.split(" ")
        for (part in parts) {
            if (part.length > 2) {
                teamTranslations[part]?.let { return it }
            }
        }

        // Return capitalized or simple name fallback if not found
        return englishTeam
    }

    fun translateStatus(status: String, matchMinute: String = ""): String {
        return when (status.uppercase(Locale.ROOT)) {
            "LIVE" -> if (matchMinute.isNotEmpty()) "مباشر ($matchMinute')" else "مباشر الآن"
            "FINISHED" -> "انتهت"
            "SUSPENDED" -> "معلقة"
            "POSTPONED" -> "مؤجلة"
            "CANCELLED" -> "ملغاة"
            else -> "لم تبدأ"
        }
    }

    fun getMatchBadge(home: String, away: String, league: String): String? {
        val h = home.lowercase(Locale.ROOT)
        val a = away.lowercase(Locale.ROOT)
        val l = league.lowercase(Locale.ROOT)

        if (l.contains("final") || l.contains("النهائي") || l.contains("نهائي")) {
            if (l.contains("semi") || l.contains("نصف")) return " نصف النهائي"
            return " النهائي"
        }

        val bigTeams = setOf(
            "real madrid", "barcelona", "atletico madrid",
            "manchester city", "liverpool", "arsenal", "manchester united", "chelsea", "tottenham",
            "bayern munich", "fc bayern munich", "dortmund", "borussia dortmund", "bayer leverkusen",
            "psg", "paris saint germain", "paris saint-germain",
            "juventus", "ac milan", "inter", "inter milan", "roma",
            "al hilal", "al hilal saudi fc", "al-hilal", "al nassr", "al-nassr", "al ittihad", "al-ittihad",
            "al ahly", "al ahly sc", "zamalek",
            "esperance tunis", "esperance de tunis", "club africain",
            "wydad", "wydad ac", "wydad casablanca", "raja", "raja casablanca",
            "cr belouizdad", "usm alger", "mc alger",
            "argentina", "brazil", "france", "england", "spain", "germany", "italy", "portugal", "netherlands",
            "morocco", "algeria", "tunisia", "egypt", "saudi arabia", "senegal"
        )

        val homeIsBig = bigTeams.any { h.contains(it) }
        val awayIsBig = bigTeams.any { a.contains(it) }

        return if (homeIsBig && awayIsBig) {
            " قمة اليوم"
        } else if (homeIsBig || awayIsBig) {
            " مباراة قوية"
        } else {
            null
        }
    }

    fun matchBelongsToCategory(home: String, away: String, league: String, catLabel: String): Boolean {
        val l = league.lowercase(Locale.ROOT)
        val h = home.lowercase(Locale.ROOT)
        val a = away.lowercase(Locale.ROOT)

        return when (catLabel) {
            " أهم المباريات" -> {
                l.contains("world cup") || l.contains("كأس العالم") ||
                l.contains("africa cup") || l.contains("كأس الأمم") || l.contains("afcon") ||
                l.contains("champions league") || l.contains("أبطال") ||
                l.contains("premier league") || l.contains("إنجلترا") ||
                l.contains("la liga") || l.contains("laliga") || l.contains("إسبانيا") ||
                l.contains("serie a") || l.contains("إيطاليا") ||
                l.contains("bundesliga") || l.contains("ألمانيا") ||
                l.contains("ligue 1") || l.contains("فرنسا") ||
                l.contains("saudi") || l.contains("روشن") || l.contains("السعودي") ||
                getMatchBadge(home, away, league) == " قمة اليوم"
            }
            " مباريات المنتخبات" -> {
                l.contains("qualification") || l.contains("تصفيات") || l.contains("qualifiers") ||
                l.contains("friendly") || l.contains("friendlies") || l.contains("ودية") || l.contains("ودى") ||
                l.contains("nations league") || l.contains("الأمم") || l.contains("fifa") || l.contains("دولية") ||
                l.contains("world cup") || l.contains("كأس العالم") || l.contains("afcon") || l.contains("africa cup")
            }
            " البطولات القارية" -> {
                l.contains("champions league") || l.contains("أبطال") || l.contains("championsleague") ||
                l.contains("europa") || l.contains("الدوري الأوروبي") ||
                l.contains("conference league") || l.contains("المؤتمر") ||
                l.contains("confederation") || l.contains("الكونفدرالية") ||
                l.contains("caf")
            }
            " الدوري الجزائري" -> {
                l.contains("algerian") || l.contains("algeria") || l.contains("الجزائر") || l.contains("الجزائري")
            }
            " الدوري المغربي" -> {
                l.contains("botola") || l.contains("المغرب") || l.contains("المغربي")
            }
            " الدوري التونسي" -> {
                l.contains("tunisian") || l.contains("tunisia") || l.contains("تونس") || l.contains("التونسي")
            }
            " الدوري المصري" -> {
                l.contains("egyptian") || l.contains("egypt") || l.contains("مصر") || l.contains("المصري")
            }
            " الدوري القطري" -> {
                l.contains("stars league") || l.contains("دوري نجوم") || l.contains("قطر") || l.contains("qatar")
            }
            " جميع المباريات" -> true
            else -> false
        }
    }
}
