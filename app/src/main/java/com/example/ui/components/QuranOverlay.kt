package com.example.ui.components

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import com.example.ui.theme.tvFocus
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.tvFocus
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

private fun getJuzArabicName(surahNum: Int): String {
    return when (surahNum) {
        1, 2 -> "الجُزْءُ الأَوَّلُ"
        3 -> "الجُزْءُ الثَّالِثُ"
        4 -> "الجُزْءُ الرَّابِعُ"
        5 -> "الجُزْءُ الخَامِسُ"
        6 -> "الجُزْءُ السَّابِعُ"
        7 -> "الجُزْءُ التَّاسِعُ"
        8, 9 -> "الجُزْءُ العَاشِرُ"
        10, 11 -> "الجُزْءُ الحَادِي عَشَرَ"
        12, 13, 14 -> "الجُزْءُ الثَّانِي عَشَرَ"
        15, 16, 17, 18 -> "الجُزْءُ الخَامِسَ عَشَرَ"
        19, 20, 21 -> "الجُزْءُ السَّادِسَ عَشَرَ"
        22, 23, 24, 25 -> "الجُزْءُ العِشْرُونَ"
        else -> "الجُزْءُ ${toArabicNumerals(((surahNum - 1) / 4) + 1)}"
    }
}

data class QuranReciter(
    val id: Int,
    val name: String,
    val subfolder: String,
    val serverUrl: String,
    val description: String,
    val imageUrl: String,
    val surahQuranFullUrl: String? = null
)

data class SurahItem(
    val number: Int,
    val nameAr: String,
    val nameEn: String,
    val type: String,
    val versesCount: Int
)

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun QuranOverlay(
    onClose: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    // 24 Famous Reciters with requested top order
    val reciters = remember {
        listOf(
            QuranReciter(10, "عبد الرحمن السديس", "sds", "https://server11.mp3quran.net/sds/", "الرئيس العام لشؤون الحرمين الشريفين - تلاوة مباركة عريقة وشهيرة", "https://www.assabile.com/media/photo/full_size/abdurrahman-as-sudais-40.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%B3%D8%AF%D9%8A%D8%B3.mp3"),
            QuranReciter(2, "مشاري بن راشد العفاسي", "afs", "https://server8.mp3quran.net/afs/", "صوت شجي مفعم بالهدوء والسكينة والوقار يريح القلوب", "https://www.assabile.com/media/photo/full_size/mishary-rashid-alafasy-42.png", "https://download.surahquran.com/quran/And-half-full/%D8%B9%D9%86-%D8%B7%D8%B1%D9%8A%D9%82-%D8%A7%D9%84%D8%B9%D9%81%D8%A7%D8%B3%D9%8A.mp3"),
            QuranReciter(12, "محمود خليل الحصري", "husr", "https://server13.mp3quran.net/husr/", "شيخ المقارئ المصرية الأسبق - منارة التجويد والتلاوة المتقنة الأصيلة", "https://www.assabile.com/media/photo/full_size/mahmoud-khalil-al-hussary-12.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%AD%D8%B5%D8%B1%D9%8A.mp3"),
            QuranReciter(11, "محمد صديق المنشاوي", "minsh", "https://server10.mp3quran.net/minsh/", "صاحب الصوت الباكي والترتيل العبقري - شيخ قراء العالم العربي والإسلامي", "https://www.assabile.com/media/photo/full_size/mohamed-siddiq-el-minshawi-10.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D9%85%D9%86%D8%B3%D8%A7%D9%88%D9%8I.mp3"),
            QuranReciter(3, "ماهر المعيقلي", "maher", "https://server12.mp3quran.net/maher/", "إمام الحرم المكي الشريف - صاحب التلاوة المؤثرة والباكية والمتميزة", "https://www.assabile.com/media/photo/full_size/maher-al-mueaqly-1.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D9%85%D8%B9%D9%8A%D9%82%D9%84%D9%8A.mp3"),
            QuranReciter(24, "محمود علي البنا", "bna", "https://server8.mp3quran.net/bna/", "تلاوة خاشعة متميزة من أعذب الأصوات الندية المصرية", "https://www.assabile.com/media/photo/full_size/mahmoud-ali-al-banna-21.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%A8%D9%86%D8%A7.mp3"),
            QuranReciter(6, "ياسر الدوسري", "yasser", "https://server11.mp3quran.net/yasser/", "إمام المسجد الحرام بمكة - عذوبة النغمة وإتقان مخارج الحروف والمقامات", "https://www.assabile.com/media/photo/full_size/yasser-al-dosari-808.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%AF%D9%88%D8%B3%D8%B1%D9%8I.mp3"),
            QuranReciter(1, "عبد الباسط عبد الصمد", "basit", "https://server7.mp3quran.net/basit/", "تلاوة خاشعة ومجودة ومدرسية بقلم القارئ الأسطوري الراحل", "https://www.assabile.com/media/photo/full_size/abdul-basit-abdul-samad-11.png", "https://download.surahquran.com/quran/And-half-full/%D8%B9%D8%A8%D8%AF_%D8%A4%D9%84%D8%B1%D8%B4%D9%8A%D8%AF_%D9%81%D9%8I.mp3"),
            QuranReciter(4, "سعد الغامدي", "s_gmd", "https://server7.mp3quran.net/s_gmd/", "تلاوة رائعة وعذبة وذات نبرة مسترسلة ومتمكنة في الأداء", "https://www.assabile.com/media/photo/full_size/saad-el-ghamidi-143.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%BA%D8%A7%D9%85%D8%AF%D9%8I.mp3"),
            QuranReciter(5, "أحمد بن علي العجمي", "ajm", "https://server10.mp3quran.net/ajm/", "صوت قوي تملؤه الهيبة والخشوع وتلاوة مريحة للنفس الباحثة عن الراحة", "https://www.assabile.com/media/photo/full_size/ahmed-al-ajmi-6.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%B9%D8%AC%D9%85%D9%8I.mp3"),
            QuranReciter(7, "ناصر القطامي", "qtm", "https://server6.mp3quran.net/qtm/", "صوت رخيم وتلاوة خاشعة مميزة من الرياض", "https://www.assabile.com/media/photo/full_size/nasser-al-qatami-458.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D9%82%D8%B7%D8%A7%D9%85%D9%8I.mp3"),
            QuranReciter(8, "فارس عباد", "frs_a", "https://server8.mp3quran.net/frs_a/", "تلاوة يمنية عذبة تمتاز بالقوة والخشوع وجميل النبرة", "https://www.assabile.com/media/photo/full_size/fares-abbad-24.png", "https://download.surahquran.com/quran/And-half-full/%D9%81%D8%A7%D8%B1%D8%B3_%D8%B9%D8%A8%D8%A7%D8%AF.mp3"),
            QuranReciter(9, "سعود الشريم", "shur", "https://server7.mp3quran.net/shur/", "صاحب الحنجرة الذهبية والأداء السريع الرائع في رحاب مكة المكرمة", "https://www.assabile.com/media/photo/full_size/saud-shuraim-41.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%B4%D8%B1%D9%8A%D9%85.mp3"),
            QuranReciter(10, "عبد الرحمن السديس", "sds", "https://server11.mp3quran.net/sds/", "الرئيس العام لشؤون الحرمين الشريفين - تلاوة مباركة عريقة وشهيرة", "https://www.assabile.com/media/photo/full_size/abdurrahman-as-sudais-40.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%B3%D8%AF%D9%8A%D8%B3.mp3"),
            QuranReciter(11, "محمد صديق المنشاوي", "minsh", "https://server10.mp3quran.net/minsh/", "صاحب الصوت الباكي والترتيل العبقري - شيخ قراء العالم العربي والإسلامي", "https://www.assabile.com/media/photo/full_size/mohamed-siddiq-el-minshawi-10.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D9%85%D9%86%D8%B3%D8%A7%D9%88%D9%8I.mp3"),
            QuranReciter(12, "محمود خليل الحصري", "husr", "https://server13.mp3quran.net/husr/", "شيخ المقارئ المصرية الأسبق - منارة التجويد والتلاوة المتقنة الأصيلة", "https://www.assabile.com/media/photo/full_size/mahmoud-khalil-al-hussary-12.png", "https://download.surahquran.com/quran/And-half-full/%D8%A7%D9%84%D8%AD%D8%B5%D8%B1%D9%8A.mp3"),
            QuranReciter(13, "رعد محمد الكردي", "raad", "https://server16.mp3quran.net/raad/", "تلاوة كردية حديثة شجية تبعث الطمأنينة وتجذب قلوب ملايين الشباب", "https://www.assabile.com/media/photo/full_size/raad-mohammad-al-kurdi-12328.png", "https://download.surahquran.com/quran/And-half-full/%D8%B1%D8%B9%D8%AF_%D8%A7%D9%84%D9%83%D8%B1%D8%AF%D9%8A.mp3"),
            QuranReciter(14, "خالد الجليل", "jlel", "https://server10.mp3quran.net/jlel/", "تلاوة خاشعة مؤثرة جداً وبصوت ندي وعذب يحرك الوجدان ويهز المشاعر", "https://www.assabile.com/media/photo/full_size/khalid-al-jalil-2226.png", "https://download.surahquran.com/quran/And-half-full/%D8%AE%D8%A7%D9%84%D8%AF_%D8%A7%D9%84%D8%AC%D9%84%D9%8A%D9%84.mp3"),
            QuranReciter(15, "هزاع البلوشي", "hazza", "https://server11.mp3quran.net/hazza/", "قارئ عماني صاعد متميز بتلاوته البديعة التي تنقلك لعمق التدبر والسكينة", "https://www.assabile.com/media/photo/full_size/hazza-al-balushi-11880.png", "https://download.surahquran.com/quran/And-half-full/%D9%87%D8%B2%D8%A7%D8%B9_%D8%A7%D9%84%D8%A8%D9%84%D9%88%D8%B4%D9%8I.mp3"),
            QuranReciter(16, "وديع اليمني", "wde3", "https://server6.mp3quran.net/wde3/", "صوت ندي وتلاوة يمنية عذبة تبعث على الراحة والسكينة والهدوء والوقار", "https://www.assabile.com/media/photo/full_size/wadi-al-yamani-6569.png", "https://download.surahquran.com/quran/And-half-full/%D9%88%D8%AF%D9%8A%D8%B9_%D8%A7%D9%84%D9%8A%D9%85%D9%86%D9%8A.mp3"),
            QuranReciter(17, "إسلام صبحي", "shb", "https://server14.mp3quran.net/shb/", "تلاوة شبابية هادئة نالت شهرة واسعة بالخشوع وبث الطمأنينة بالصدور", "https://www.assabile.com/media/photo/full_size/islam-sobhi-12151.png", "https://download.surahquran.com/quran/And-half-full/%D8%A5%D8%B3%D9%84%D8%A7%D9%85_%D8%B5%D8%A8%D8%AD%D9%8I.mp3"),
            QuranReciter(18, "علي جابر", "jabr", "https://server11.mp3quran.net/jabr/", "إمام الحرم المكي الشريف الراحل - منبع الخشوع الحقيقي والأداء الفريد", "https://www.assabile.com/media/photo/full_size/ali-jaber-39.png", "https://download.surahquran.com/quran/And-half-full/%D8%B9%D9%84%D9%8A_%D8%AC%D8%A7%D8%A8%D8%B1.mp3"),
            QuranReciter(19, "صلاح بو خاطر", "bu_khtr", "https://server8.mp3quran.net/bu_khtr/", "تلاوة عذبة هادئة تحاكي جمال المدرسة الحجازية والترتيل الوقور المتقن", "https://www.assabile.com/media/photo/full_size/salah-al-budair-545.png", "https://download.surahquran.com/quran/And-half-full/%D8%B5%D9%84%D8%A7%D8%AD_%D8%A8%D9%88_%D8%AE%D8%A7%D8%B7%D8%B1.mp3"),
            QuranReciter(20, "أبو بكر الشاطري", "shatri", "https://server11.mp3quran.net/shatri/", "صوت دافئ مميز وأداء متقن عالي الجودة في تلاوة المصحف برواية حفص", "https://www.assabile.com/media/photo/full_size/abu-bakr-al-shatri-4.png", "https://download.surahquran.com/quran/And-half-full/%D8%A3%D8%A8%D9%88_%D8%A8%D9%83%D8%B1_%D8%A7%D9%84%D8%B4%D8%A7%D8%AA%D8%B1%D9%8A.mp3"),
            QuranReciter(21, "إدريس أبكر", "abkr", "https://server6.mp3quran.net/abkr/", "نبرة صوت باكية ومؤثرة تفيض خشوعاً وتأسر المستمعين إلى عوائِم الإيمان", "https://www.assabile.com/media/photo/full_size/idrees-abkar-2169.png", "https://download.surahquran.com/quran/And-half-full/%D8%A5%D8%AF%D8%B1%D9%8A%D8%B3_%D8%A3%D8%A8%D9%83%D8%B1.mp3"),
            QuranReciter(22, "منصور السالمي", "mansor", "https://server14.mp3quran.net/mansor/", "أسلوب فريد وتلاوة هادئة خاشعة تريح القلوب المتعبة وتلامس القلوب", "https://www.assabile.com/media/photo/full_size/mansour-al-salimi-11116.png", "https://download.surahquran.com/quran/And-half-full/%D9%85%D9%86%D8%B5%D9%88%D8%B1_%D8%A7%D9%84%D8%B3%D8%A7%D9%84%D9%85%D9%8I.mp3"),
            QuranReciter(23, "عبد الرشيد صوفي", "sof_g", "https://server9.mp3quran.net/sof_g/", "قارئ متمكن وصاحب صوت شجي وقور متمرس بالقراءات العشر والروايات", "https://www.assabile.com/media/photo/full_size/abdirashid-ali-sufi-352.png", "https://download.surahquran.com/quran/And-half-full/%D8%B9%D8%A8%D8%AF_%D8%A7%D9%84%D8%B1%D8%B4%D9%8A%D8%AF_%D8%B5%D9%88%D9%81%D9%8A.mp3")
        )
    }

    // 114 Surah definition list
    val surahs = remember {
        listOf(
            SurahItem(1, "الفاتحة", "Al-Fatihah", "مكية", 7),
            SurahItem(2, "البقرة", "Al-Baqarah", "مدنية", 286),
            SurahItem(3, "آل عمران", "Ali 'Imran", "مدنية", 200),
            SurahItem(4, "النساء", "An-Nisa'", "مدنية", 176),
            SurahItem(5, "المائدة", "Al-Ma'idah", "مدنية", 120),
            SurahItem(6, "الأنعام", "Al-An'am", "مكية", 165),
            SurahItem(7, "الأعراف", "Al-A'raf", "مكية", 206),
            SurahItem(8, "الأنفال", "Al-Anfal", "مدنية", 75),
            SurahItem(9, "التوبة", "At-Tawbah", "مدنية", 129),
            SurahItem(10, "يونس", "Yunus", "مكية", 109),
            SurahItem(11, "هود", "Hud", "مكية", 123),
            SurahItem(12, "يوسف", "Yusuf", "مكية", 111),
            SurahItem(13, "الرعد", "Ar-Ra'd", "مدنية", 43),
            SurahItem(14, "إبراهيم", "Ibrahim", "مكية", 52),
            SurahItem(15, "الحجر", "Al-Hijr", "مكية", 99),
            SurahItem(16, "النحل", "An-Nahl", "مكية", 128),
            SurahItem(17, "الإسراء", "Al-Isra'", "مكية", 111),
            SurahItem(18, "الكهف", "Al-Kahf", "مكية", 110),
            SurahItem(19, "مريم", "Maryam", "مكية", 98),
            SurahItem(20, "طه", "Taha", "مكية", 135),
            SurahItem(21, "الأنبياء", "Al-Anbiya'", "مكية", 112),
            SurahItem(22, "الحج", "Al-Hajj", "مدنية", 78),
            SurahItem(23, "المؤمنون", "Al-Mu'minun", "مكية", 118),
            SurahItem(24, "النور", "An-Nur", "مدنية", 64),
            SurahItem(25, "الفرقان", "Al-Furqan", "مكية", 77),
            SurahItem(26, "الشعراء", "As-Shu'ara'", "مكية", 227),
            SurahItem(27, "النمل", "An-Naml", "مكية", 93),
            SurahItem(28, "القصص", "Al-Qasas", "مكية", 88),
            SurahItem(29, "العنكبوت", "Al-'Ankabut", "مكية", 69),
            SurahItem(30, "الروم", "Ar-Rum", "مكية", 60),
            SurahItem(31, "لقمان", "Luqman", "مكية", 34),
            SurahItem(32, "السجدة", "As-Sajdah", "مكية", 30),
            SurahItem(33, "الأحزاب", "Al-Ahzab", "مدنية", 73),
            SurahItem(34, "سبأ", "Saba'", "مكية", 54),
            SurahItem(35, "فاطر", "Fatir", "مكية", 45),
            SurahItem(36, "يس", "Ya-Sin", "مكية", 83),
            SurahItem(37, "الصافات", "As-Saffat", "مكية", 182),
            SurahItem(38, "ص", "Sad", "مكية", 88),
            SurahItem(39, "الزمر", "Az-Zumar", "مكية", 75),
            SurahItem(40, "غافر", "Ghafir", "مكية", 85),
            SurahItem(41, "فصلت", "Fussilat", "مكية", 54),
            SurahItem(42, "الشورى", "As-Shura", "مكية", 53),
            SurahItem(43, "الزخرف", "Az-Zukhruf", "مكية", 89),
            SurahItem(44, "الدخان", "Ad-Dukhan", "مكية", 59),
            SurahItem(45, "الجاثية", "Al-Jathiyah", "مكية", 37),
            SurahItem(46, "الأحقاف", "Al-Ahqaf", "مكية", 35),
            SurahItem(47, "محمد", "Muhammad", "مدنية", 38),
            SurahItem(48, "الفتح", "Al-Fath", "مدنية", 29),
            SurahItem(49, "الحجرات", "Al-Hujurat", "مدنية", 18),
            SurahItem(50, "ق", "Qaf", "مكية", 45),
            SurahItem(51, "الذاريات", "Ad-Dhariyat", "مكية", 60),
            SurahItem(52, "الطور", "At-Tur", "مكية", 49),
            SurahItem(53, "النجم", "An-Najm", "مكية", 62),
            SurahItem(54, "القمر", "Al-Qamar", "مكية", 55),
            SurahItem(55, "الرحمن", "Ar-Rahman", "مدنية", 78),
            SurahItem(56, "الواقعة", "Al-Waqi'ah", "مكية", 96),
            SurahItem(57, "الحديد", "Al-Hadid", "مدنية", 29),
            SurahItem(58, "المجادلة", "Al-Mujadilah", "مدنية", 22),
            SurahItem(59, "الحشر", "Al-Hashr", "مدنية", 24),
            SurahItem(60, "الممتحنة", "Al-Mumtahanah", "مدنية", 13),
            SurahItem(61, "الصف", "As-Saff", "مدنية", 14),
            SurahItem(62, "الجمعة", "Al-Jumu'ah", "مدنية", 11),
            SurahItem(63, "المنافقون", "Al-Munafiqun", "مدنية", 11),
            SurahItem(64, "التغابن", "At-Taghabun", "مدنية", 18),
            SurahItem(65, "الطلاق", "At-Talaq", "مدنية", 12),
            SurahItem(66, "التحريم", "At-Tahrim", "مدنية", 12),
            SurahItem(67, "الملك", "Al-Mulk", "مكية", 30),
            SurahItem(68, "القلم", "Al-Qalam", "مكية", 52),
            SurahItem(69, "الحاقة", "Al-Haqqah", "مكية", 52),
            SurahItem(70, "المعارج", "Al-Ma'arij", "مكية", 44),
            SurahItem(71, "نوح", "Nuh", "مكية", 28),
            SurahItem(72, "الجن", "Al-Jinn", "مكية", 28),
            SurahItem(73, "المزمل", "Al-Muzzammil", "مكية", 20),
            SurahItem(74, "المدثر", "Al-Muddaththir", "مكية", 56),
            SurahItem(75, "القيامة", "Al-Qiyamah", "مكية", 40),
            SurahItem(76, "الإنسان", "Al-Insan", "مدنية", 31),
            SurahItem(77, "المرسلات", "Al-Mursalat", "مكية", 50),
            SurahItem(78, "النبأ", "An-Naba'", "مكية", 40),
            SurahItem(79, "النازعات", "An-Nazi'at", "مكية", 46),
            SurahItem(80, "عبس", "Abasa", "مكية", 42),
            SurahItem(81, "التكوير", "At-Takwir", "مكية", 29),
            SurahItem(82, "الانفطار", "Al-Infitar", "مكية", 19),
            SurahItem(83, "المطففين", "Al-Mutaffifin", "مكية", 36),
            SurahItem(84, "الانشقاق", "Al-Inshiqaq", "مكية", 25),
            SurahItem(85, "البروج", "Al-Buruj", "مكية", 22),
            SurahItem(86, "الطارق", "An-Tariq", "مكية", 17),
            SurahItem(87, "الأعلى", "Al-A'la", "مكية", 19),
            SurahItem(88, "الغاشية", "Al-Ghashiyah", "مكية", 26),
            SurahItem(89, "الفجر", "Al-Fajr", "مكية", 30),
            SurahItem(90, "البلد", "Al-Balad", "مكية", 20),
            SurahItem(91, "الشمس", "An-Shams", "مكية", 15),
            SurahItem(92, "الليل", "Al-Layl", "مكية", 21),
            SurahItem(93, "الضحى", "Ad-Duha", "مكية", 11),
            SurahItem(94, "الشرح", "As-Sharh", "مكية", 8),
            SurahItem(95, "التين", "At-Tin", "مكية", 8),
            SurahItem(96, "العلق", "Al-'Alaq", "مكية", 19),
            SurahItem(97, "القدر", "Al-Qadr", "مكية", 5),
            SurahItem(98, "البينة", "Al-Bayyinah", "مدنية", 8),
            SurahItem(99, "الزلزلة", "Az-Zalzalah", "مدنية", 8),
            SurahItem(100, "العاديات", "Al-'Adiyat", "مكية", 11),
            SurahItem(101, "القارعة", "Al-Qari'ah", "مكية", 11),
            SurahItem(102, "التكاثر", "Al-Takathur", "مكية", 8),
            SurahItem(103, "العصر", "Al-'Asr", "مكية", 3),
            SurahItem(104, "الهمزة", "Al-Humazah", "مكية", 9),
            SurahItem(105, "الفيل", "Al-Fil", "مكية", 5),
            SurahItem(106, "قريش", "Quraysh", "مكية", 4),
            SurahItem(107, "الماعون", "Al-Ma'un", "مكية", 7),
            SurahItem(108, "الكوثر", "Al-Kauthar", "مكية", 3),
            SurahItem(109, "الكافرون", "Al-Kafirun", "مكية", 6),
            SurahItem(110, "النصر", "An-Nasr", "مدنية", 3),
            SurahItem(111, "المسد", "Al-Masad", "مكية", 5),
            SurahItem(112, "الإخلاص", "Al-Ikhlas", "مكية", 4),
            SurahItem(113, "الفلق", "Al-Falaq", "مكية", 5),
            SurahItem(114, "الناس", "Al-Nas", "مكية", 6)
        )
    }

    // Quran Section states
    var selectedReciter by remember { mutableStateOf<QuranReciter?>(null) }
    var selectedSurah by remember { mutableStateOf<SurahItem?>(null) }
    var quranSearchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var tabState by remember { mutableStateOf("surahs_list") }
    var showRecitersDialog by remember { mutableStateOf(false) }
    var showSurahDialog by remember { mutableStateOf(false) }
    var reciterSearchQuery by remember { mutableStateOf("") }
    var verseSearchQuery by remember { mutableStateOf("") }
    var sidebarSurahSearchQuery by remember { mutableStateOf("") }

    // Pinch-to-Zoom states for vertical Quran page
    var pageScale by remember { mutableFloatStateOf(1f) }
    var pageOffset by remember { mutableStateOf(Offset.Zero) }
    val pageTransformableState = rememberTransformableState { zoomChange, offsetChange, _ ->
        val newScale = (pageScale * zoomChange).coerceIn(1f, 3.5f)
        pageScale = newScale
        if (newScale > 1f) {
            pageOffset += offsetChange
        } else {
            pageOffset = Offset.Zero
        }
    }

    // Audio controller states
    val audioContext = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE ||
                event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                try {
                    if (mediaPlayer?.isPlaying == true) {
                        mediaPlayer?.pause()
                        isPlaying = false
                    }
                } catch (e: Exception) {
                    // ignore
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    var isAudioLoading by remember { mutableStateOf(false) }
    var audioProgress by remember { mutableStateOf(0f) }
    var isRepeatEnabled by remember { mutableStateOf(false) }
    var isFullQuranMode by remember { mutableStateOf(false) }
    var isUserSeeking by remember { mutableStateOf(false) }
    var userSeekValue by remember { mutableStateOf(0f) }
    var playbackSpeed by remember { mutableStateOf(1.0f) }

    fun seekRelative(seconds: Int) {
        try {
            val mp = mediaPlayer
            if (mp != null) {
                val dur = mp.duration
                val cur = mp.currentPosition
                val targetPos = (cur + seconds * 1000).coerceIn(0, if (dur > 0) dur else cur + seconds * 1000)
                mp.seekTo(targetPos)
                if (dur > 0) {
                    audioProgress = targetPos.toFloat() / dur.toFloat()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = speed
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                mediaPlayer?.let { mp ->
                    val params = mp.playbackParams
                    mp.setPlaybackParameters(PlaybackParameters(speed))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Dynamic Verses states for Quran
    var isVersesLoading by remember { mutableStateOf(false) }
    var versesTextList by remember { mutableStateOf<List<String>>(emptyList()) }

    // Helper functions for playback controls
    fun stopMediaPlayer() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
            isPlaying = false
            isAudioLoading = false
            audioProgress = 0f
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun playAudio(reciter: QuranReciter, surah: SurahItem) {
        try {
            isAudioLoading = true
            isPlaying = false
            audioProgress = 0f

            // Clean old
            mediaPlayer?.stop()
            mediaPlayer?.release()

            val fileUrl = if (isFullQuranMode && reciter.surahQuranFullUrl != null) {
                reciter.surahQuranFullUrl
            } else {
                val padNum = surah.number.toString().padStart(3, '0')
                "${reciter.serverUrl}$padNum.mp3"
            }

            mediaPlayer = ExoPlayer.Builder(audioContext).build().apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_READY -> {
                                isAudioLoading = false
                                play()
                                isPlaying = true
                            }
                            Player.STATE_ENDED -> {
                                isPlaying = false
                                if (isRepeatEnabled) {
                                    playAudio(reciter, surah)
                                } else if (surah.number < 114) {
                                    val nextS = surahs.firstOrNull { it.number == surah.number + 1 }
                                    if (nextS != null) {
                                        selectedSurah = nextS
                                        playAudio(reciter, nextS)
                                    }
                                }
                            }
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        isAudioLoading = false
                        isPlaying = false
                    }
                })
                setMediaItem(MediaItem.fromUri(fileUrl))
                prepare()
            }

            // Fetch verses text online
            isVersesLoading = true
            versesTextList = emptyList()
            coroutineScope.launch {
                versesTextList = fetchSurahVerses(surah.number)
                isVersesLoading = false
            }
        } catch (e: Exception) {
            isAudioLoading = false
            isPlaying = false
            e.printStackTrace()
        }
    }

    // Hardware back button handler nested natively - exit directly on single back click!
    BackHandler(enabled = true) {
        stopMediaPlayer()
        onClose()
    }

    // Dispose media player when overlay goes away
    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    // Progress updater loop
    LaunchedEffect(isPlaying, mediaPlayer) {
        while (isPlaying && mediaPlayer != null) {
            try {
                val mp = mediaPlayer
                if (mp != null && mp.isPlaying && mp.duration > 0L && !isUserSeeking) {
                    audioProgress = mp.currentPosition.toFloat() / mp.duration.toFloat()
                }
            } catch (e: Exception) {
                // ignore state failures
            }
            delay(500)
        }
    }

    var showTafsirDialog by remember { mutableStateOf(false) }
    var cinematicEntryComplete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        cinematicEntryComplete = false
        delay(30)
        cinematicEntryComplete = true
    }
    val quranEntryScale by animateFloatAsState(
        targetValue = if (cinematicEntryComplete) 1f else 0.965f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "quran_cinematic_entry_scale"
    )
    val quranEntryAlpha by animateFloatAsState(
        targetValue = if (cinematicEntryComplete) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "quran_cinematic_entry_alpha"
    )


    // Auto-select initial reciter (Sheikh Sudais) & initial surah (Al-Baqarah/Al-Fatihah) for instant exact replica view
    LaunchedEffect(Unit) {
        if (selectedReciter == null) {
            val defaultR = reciters.find { it.name.contains("السديس") } ?: reciters.first()
            val defaultS = surahs.first()
            selectedReciter = defaultR
            selectedSurah = defaultS
            isVersesLoading = true
            coroutineScope.launch {
                versesTextList = fetchSurahVerses(defaultS.number)
                isVersesLoading = false
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = quranEntryAlpha
                    scaleX = quranEntryScale
                    scaleY = quranEntryScale
                }
                .background(Color(0xFF0B1728))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = { /* Intercept all touches */ }
                )
        ) {
            // Background Dark Navy Gradient
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0D1C31),
                                Color(0xFF081220),
                                Color(0xFF050B14)
                            )
                        )
                    )
            )

            // Main Landscape Split View Row:
            // LEFT SIDE (60% width): Vertical Authentic Quran Reading Page with Pinch-to-Zoom
            // RIGHT SIDE (40% width): Verses List Index + Compact Audio Player
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // LEFT SIDE: Portrait Quran Reading Page with Pinch-to-Zoom (60% width)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.60f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Top Bar Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = "Quran Book",
                                tint = Color(0xFFFFD700),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "صفحة المصحف - سورة ${selectedSurah?.nameAr ?: "الفاتحة"}",
                                color = Color(0xFFFFD700),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (pageScale > 1.05f) {
                                // Zoom Reset Button
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF7A1C28))
                                        .border(1.dp, Color(0xFFFFD700), RoundedCornerShape(12.dp))
                                        .clickable {
                                            pageScale = 1f
                                            pageOffset = Offset.Zero
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RestartAlt,
                                        contentDescription = "Reset Zoom",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "إعادة الضبط 1x",
                                        color = Color(0xFFFFD700),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            IconButton(
                                onClick = { isSearchActive = true },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF12223C))
                                    .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.6f), CircleShape)
                                    .tvFocus(shape = CircleShape, scaleFactor = 1.15f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search Surah",
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Authentic Mushaf Decorative Frame Container with Pinch-to-Zoom & Horizontal Swipe Page Flipping
                    var horizontalSwipeOffset by remember { mutableFloatStateOf(0f) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF3B120B)) // Mahogany Wood Outer Frame matching the image
                            .border(3.dp, Color(0xFFC5A059), RoundedCornerShape(12.dp)) // Gold Outer Trim
                            .padding(5.dp)
                            .pointerInput(selectedSurah) {
                                detectHorizontalDragGestures(
                                    onDragStart = { horizontalSwipeOffset = 0f },
                                    onDragEnd = {
                                        if (horizontalSwipeOffset > 60f) {
                                            // Swipe Right -> Previous Surah/Page
                                            val currentNum = selectedSurah?.number ?: 1
                                            if (currentNum > 1) {
                                                val prevSurah = surahs.firstOrNull { it.number == currentNum - 1 }
                                                if (prevSurah != null) {
                                                    selectedSurah = prevSurah
                                                    if (selectedReciter != null && isPlaying) {
                                                        playAudio(selectedReciter!!, prevSurah)
                                                    }
                                                }
                                            }
                                        } else if (horizontalSwipeOffset < -60f) {
                                            // Swipe Left -> Next Surah/Page
                                            val currentNum = selectedSurah?.number ?: 1
                                            if (currentNum < 114) {
                                                val nextSurah = surahs.firstOrNull { it.number == currentNum + 1 }
                                                if (nextSurah != null) {
                                                    selectedSurah = nextSurah
                                                    if (selectedReciter != null && isPlaying) {
                                                        playAudio(selectedReciter!!, nextSurah)
                                                    }
                                                }
                                            }
                                        }
                                        horizontalSwipeOffset = 0f
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        horizontalSwipeOffset += dragAmount
                                    }
                                )
                            }
                    ) {
                        // Ornamental Islamic Border Canvas Pattern around edges
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val goldColor = Color(0xFFC5A059)

                            // Top & Bottom border golden dot pattern
                            var x = 8f
                            while (x < w - 8f) {
                                drawCircle(color = goldColor, radius = 2.5f, center = Offset(x, 6f))
                                drawCircle(color = goldColor, radius = 2.5f, center = Offset(x, h - 6f))
                                x += 14f
                            }

                            // Left & Right border golden dot pattern
                            var y = 8f
                            while (y < h - 8f) {
                                drawCircle(color = goldColor, radius = 2.5f, center = Offset(6f, y))
                                drawCircle(color = goldColor, radius = 2.5f, center = Offset(w - 6f, y))
                                y += 14f
                            }
                        }

                        // Inner Parchment Canvas Box
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFFFFDF5)) // Authentic Parchment paper background
                                .border(2.dp, Color(0xFF8B6B23), RoundedCornerShape(6.dp)) // Double inner border
                                .padding(2.dp)
                                .border(1.dp, Color(0xFF1E150A), RoundedCornerShape(4.dp))
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Top Traditional Banner Header matching reference image:
                                // Left: "سُورَةُ الأَعْرَافِ" | Right: "الجُزْءُ الثَّالِثُ"
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFFAF2DA))
                                        .border(width = 1.dp, color = Color(0xFFC5A059))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Left Surah Banner Box
                                        Box(
                                            modifier = Modifier
                                                .border(1.dp, Color(0xFF8B6B23), RoundedCornerShape(4.dp))
                                                .background(Color(0xFFFFFDF5))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "سُورَةُ ${selectedSurah?.nameAr ?: "الفاتحة"}",
                                                color = Color(0xFF3B120B),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // Right Juz Banner Box
                                        Box(
                                            modifier = Modifier
                                                .border(1.dp, Color(0xFF8B6B23), RoundedCornerShape(4.dp))
                                                .background(Color(0xFFFFFDF5))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = getJuzArabicName(selectedSurah?.number ?: 1),
                                                color = Color(0xFF3B120B),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // Middle: Authentic Uthmani Script Continuous Mushaf Reading View
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .transformable(state = pageTransformableState)
                                            .graphicsLayer(
                                                scaleX = pageScale,
                                                scaleY = pageScale,
                                                translationX = pageOffset.x,
                                                translationY = pageOffset.y
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        if (isVersesLoading) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    CircularProgressIndicator(color = Color(0xFFC5A059), modifier = Modifier.size(32.dp))
                                                    Text("جاري استحضار صفحة القرآن الكريم...", color = Color(0xFF5A4832), fontSize = 12.sp)
                                                }
                                            }
                                        } else if (versesTextList.isEmpty()) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "صفحة المصحف الشريف جاهزة للتلاوة المباركة",
                                                    color = Color(0xFF5A4832),
                                                    fontSize = 13.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        } else {
                                            val currentVerseIndex = if (versesTextList.isNotEmpty()) {
                                                (audioProgress * versesTextList.size).toInt().coerceIn(0, versesTextList.size - 1)
                                            } else 0

                                            val mushafAnnotatedText = remember(versesTextList, currentVerseIndex, isPlaying, selectedSurah) {
                                                buildAnnotatedString {
                                                    versesTextList.forEachIndexed { index, rawText ->
                                                        val verseNumText = toArabicNumerals(index + 1)
                                                        val filteredText = if (index == 0 && rawText.startsWith("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ") && selectedSurah?.number != 1) {
                                                            rawText.substringAfter("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ").trim()
                                                        } else {
                                                            rawText
                                                        }

                                                        val isCurrentActive = (index == currentVerseIndex && isPlaying)
                                                        val verseStart = length

                                                        // Verse text
                                                        append(filteredText)

                                                        // End of Ayah symbol (Unicode \u06DD = ۝) formatted with golden ornament style
                                                        val symbolStart = length
                                                        append(" \u200F\u06DD")
                                                        append(verseNumText)
                                                        append("\u200F ")
                                                        val symbolEnd = length

                                                        val verseEnd = length

                                                        // Golden ornament style for Ayah End Badge (۝)
                                                        addStyle(
                                                            style = SpanStyle(
                                                                color = Color(0xFF8B6B23),
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            start = symbolStart,
                                                            end = symbolEnd
                                                        )

                                                        if (isCurrentActive) {
                                                            addStyle(
                                                                style = SpanStyle(
                                                                    background = Color(0xFFFFE082),
                                                                    color = Color(0xFF3B120B),
                                                                    fontWeight = FontWeight.Bold
                                                                ),
                                                                start = verseStart,
                                                                end = verseEnd
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .verticalScroll(rememberScrollState()),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    // Header: Bismillah
                                                    if (selectedSurah?.number != 9) {
                                                        Text(
                                                            text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                                                            color = Color(0xFF1E150A),
                                                            fontSize = 20.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center,
                                                            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                                                        )
                                                    }

                                                    // Continuous Uthmani Verses Layout in Authentic Mushaf Paragraph Style
                                                    Text(
                                                        text = mushafAnnotatedText,
                                                        color = Color(0xFF1E150A),
                                                        fontSize = 19.sp,
                                                        lineHeight = 38.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Bottom Traditional Oval Page Badge matching reference image
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFFAF2DA))
                                            .border(1.dp, Color(0xFFC5A059), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 16.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = toArabicNumerals((selectedSurah?.number ?: 1) * 2 + 118),
                                            color = Color(0xFF3B120B),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // RIGHT SIDE: Surah List Sidebar Index + Compact Audio Player (40% width)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.40f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Top Part: Surah List Sidebar Index (weight 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E1C31))
                            .border(1.dp, Color(0xFFC5A059).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Title Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FormatListNumbered,
                                        contentDescription = "Surah Index",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "فهرس السور الشريفة (١١٤)",
                                        color = Color(0xFFFFD700),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                // Active Surah Badge
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF162842))
                                        .border(1.dp, Color(0xFFFFD700), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = selectedSurah?.nameAr ?: "الفاتحة",
                                        color = Color(0xFFFFD700),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color(0xFFC5A059).copy(alpha = 0.25f))
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            // Surah Search Input
                            OutlinedTextField(
                                value = sidebarSurahSearchQuery,
                                onValueChange = { sidebarSurahSearchQuery = it },
                                placeholder = { Text("ابحث باسم السورة أو رقمها...", color = Color.Gray, fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(14.dp)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF12223C),
                                    unfocusedContainerColor = Color(0xFF12223C),
                                    focusedBorderColor = Color(0xFFFFD700),
                                    unfocusedBorderColor = Color(0xFFC5A059).copy(alpha = 0.5f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                shape = RoundedCornerShape(8.dp)
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            // List of Surahs for Selection
                            val filteredSurahsList = remember(surahs, sidebarSurahSearchQuery) {
                                val q = sidebarSurahSearchQuery.trim()
                                if (q.isEmpty()) surahs
                                else surahs.filter { it.nameAr.contains(q) || it.nameEn.contains(q, ignoreCase = true) || it.number.toString() == q }
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(bottom = 4.dp)
                            ) {
                                items(filteredSurahsList, key = { it.number }) { surah ->
                                    val isSelected = (surah.number == selectedSurah?.number)

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSelected) Color(0xFF1C3A60) else Color(0xFF12223C)
                                            )
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) Color(0xFFFFD700) else Color(0xFFC5A059).copy(alpha = 0.3f),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .tvFocus(
                                                shape = RoundedCornerShape(8.dp),
                                                focusedBorderColor = Color(0xFFFFD700),
                                                focusedBorderWidth = 3.dp,
                                                scaleFactor = 1.06f
                                            )
                                            .clickable {
                                                selectedSurah = surah
                                                verseSearchQuery = ""
                                                selectedReciter?.let { reciter ->
                                                    playAudio(reciter, surah)
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            // Surah Number
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color(0xFFFFD700) else Color(0xFF0D1C31))
                                                    .border(1.dp, Color(0xFFFFD700), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = toArabicNumerals(surah.number),
                                                    color = if (isSelected) Color.Black else Color(0xFFFFD700),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            // Surah Details
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "سورة ${surah.nameAr}",
                                                    color = if (isSelected) Color(0xFFFFD700) else Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${surah.type} • ${surah.versesCount} آية",
                                                    color = Color.White.copy(alpha = 0.7f),
                                                    fontSize = 10.sp
                                                )
                                            }

                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = "Selected Surah",
                                                    tint = Color(0xFFFFD700),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Part: Compact Audio Player Deck (Halved height)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1C31)),
                        border = BorderStroke(1.dp, Color(0xFFC5A059).copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Top Row: Reciter Button + Repeat Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF13223C))
                                        .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                                        .tvFocus(shape = RoundedCornerShape(14.dp), scaleFactor = 1.08f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                        .clickable { showRecitersDialog = true }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF0A1424))
                                            .border(1.dp, Color(0xFFFFD700), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val photoUrl = selectedReciter?.imageUrl ?: reciters.first().imageUrl
                                        SubcomposeAsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(photoUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = selectedReciter?.name,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            contentScale = ContentScale.Crop,
                                            loading = {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFFD700),
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            },
                                            error = {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFFD700),
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        )
                                    }

                                    Column {
                                        Text(
                                            text = formatShortReciterName(selectedReciter?.name ?: "الشيخ السديس"),
                                            color = Color(0xFFFFD700),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "تغيير القارئ ▾",
                                            color = Color.White.copy(alpha = 0.8f),
                                            fontSize = 9.sp
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    // Tafsir button
                                    Button(
                                        onClick = { showTafsirDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF162842)),
                                        border = BorderStroke(1.dp, Color(0xFFC5A059)),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .height(28.dp)
                                            .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.08f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                    ) {
                                        Text("تفسير", color = Color(0xFFFFD700), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }

                                    // Repeat button
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isRepeatEnabled) Color(0xFFFFD700).copy(alpha = 0.25f) else Color(0xFF13223C))
                                            .border(1.dp, if (isRepeatEnabled) Color(0xFFFFD700) else Color(0xFFC5A059).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                            .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.08f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                            .clickable { isRepeatEnabled = !isRepeatEnabled }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Repeat,
                                            contentDescription = "Repeat",
                                            tint = if (isRepeatEnabled) Color(0xFFFFD700) else Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "تكرار",
                                            color = if (isRepeatEnabled) Color(0xFFFFD700) else Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Compact Slider Bar
                            Slider(
                                value = if (isUserSeeking) userSeekValue else audioProgress,
                                onValueChange = { newValue ->
                                    isUserSeeking = true
                                    userSeekValue = newValue
                                },
                                onValueChangeFinished = {
                                    val mp = mediaPlayer
                                    if (mp != null && mp.duration > 0L) {
                                        val targetMs = (userSeekValue * mp.duration).toLong()
                                        mp.seekTo(targetMs)
                                        audioProgress = userSeekValue
                                    }
                                    isUserSeeking = false
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFFFD700),
                                    activeTrackColor = Color(0xFFFFD700),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(16.dp)
                            )

                            // Playback Controls Row: Prev, Play/Pause, Next, Home
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Prev Surah button
                                Button(
                                    onClick = {
                                        val cur = selectedSurah
                                        if (cur != null && cur.number > 1) {
                                            val prevS = surahs.firstOrNull { it.number == cur.number - 1 }
                                            if (prevS != null) {
                                                selectedSurah = prevS
                                                selectedReciter?.let { playAudio(it, prevS) }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF162842)),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.10f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                ) {
                                    Text("السابق", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }

                                // GOLD PLAY / PAUSE BUTTON
                                Button(
                                    onClick = {
                                        val mp = mediaPlayer
                                        if (mp != null) {
                                            if (mp.isPlaying) {
                                                mp.pause()
                                                isPlaying = false
                                            } else {
                                                mp.start()
                                                isPlaying = true
                                            }
                                        } else {
                                            val activeR = selectedReciter ?: reciters.first()
                                            val activeS = selectedSurah ?: surahs.first()
                                            playAudio(activeR, activeS)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5C158)),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .tvFocus(shape = RoundedCornerShape(14.dp), scaleFactor = 1.12f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isPlaying) "إيقاف" else "تشغيل",
                                            color = Color.Black,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // Next Surah button
                                Button(
                                    onClick = {
                                        val cur = selectedSurah
                                        if (cur != null && cur.number < 114) {
                                            val nextS = surahs.firstOrNull { it.number == cur.number + 1 }
                                            if (nextS != null) {
                                                selectedSurah = nextS
                                                selectedReciter?.let { playAudio(it, nextS) }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF162842)),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.10f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                ) {
                                    Text("التالي", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }

                                // Home Button
                                IconButton(
                                    onClick = {
                                        stopMediaPlayer()
                                        onClose()
                                    },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF162842))
                                        .border(1.dp, Color(0xFFFFD700), CircleShape)
                                        .tvFocus(shape = CircleShape, scaleFactor = 1.15f, focusedBorderColor = Color(0xFFFFD700), focusedBorderWidth = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Home",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Tafsir Modal Dialog
    if (showTafsirDialog) {
        Dialog(onDismissRequest = { showTafsirDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1C31)),
                border = BorderStroke(2.dp, Color(0xFFFFD700)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "التفسير الميسر - سورة ${selectedSurah?.nameAr ?: "البقرة"}",
                        color = Color(0xFFFFD700),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    val activeVerseIndex = if (versesTextList.isNotEmpty()) {
                        (audioProgress * versesTextList.size).toInt().coerceIn(0, versesTextList.size - 1)
                    } else 0

                    val activeVerseText = versesTextList.getOrNull(activeVerseIndex) ?: "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF13233D))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "﴿ الآية ${activeVerseIndex + 1} ﴾\n$activeVerseText",
                            color = Color.White,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text(
                        text = getTafsirSample(selectedSurah?.number ?: 1, activeVerseIndex + 1),
                        color = Color(0xFFE0E0E0),
                        fontSize = 13.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { showTafsirDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(0.5f)
                    ) {
                        Text("إغلاق", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Reciter Selection Dialog
    if (showRecitersDialog) {
        Dialog(
            onDismissRequest = { showRecitersDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1C31)),
                border = BorderStroke(2.dp, Color(0xFFFFD700)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.92f)
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Dialog Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = Color(0xFFFFD700),
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "اختر القارئ المفضل (٢٤ قارئاً من كبار القراء)",
                                color = Color(0xFFFFD700),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = { showRecitersDialog = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق",
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search Reciter Bar
                    OutlinedTextField(
                        value = reciterSearchQuery,
                        onValueChange = { reciterSearchQuery = it },
                        placeholder = { Text("ابحث باسم القارئ المفضل...", color = Color.Gray, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFFFD700)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF13223C),
                            unfocusedContainerColor = Color(0xFF13223C),
                            focusedBorderColor = Color(0xFFFFD700),
                            unfocusedBorderColor = Color(0xFFC5A059).copy(alpha = 0.5f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val filteredReciters = remember(reciters, reciterSearchQuery) {
                        val q = reciterSearchQuery.trim()
                        if (q.isEmpty()) reciters else reciters.filter { it.name.contains(q) }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 10.dp)
                    ) {
                        items(filteredReciters, key = { it.id }) { reciter ->
                            val isSelected = selectedReciter?.id == reciter.id

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) Color(0xFF1B3860) else Color(0xFF12223C)
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color(0xFFFFD700) else Color(0xFFC5A059).copy(alpha = 0.4f)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tvFocus(
                                        shape = RoundedCornerShape(14.dp),
                                        focusedBorderColor = Color(0xFFFFD700),
                                        focusedBorderWidth = 3.5.dp,
                                        scaleFactor = 1.08f
                                    )
                                    .clickable {
                                        selectedReciter = reciter
                                        val activeS = selectedSurah ?: surahs.first()
                                        playAudio(reciter, activeS)
                                        showRecitersDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Sheikh Real Internet Photo
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF0A1424))
                                            .border(1.5.dp, if (isSelected) Color(0xFFFFD700) else Color(0xFFC5A059), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        SubcomposeAsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(reciter.imageUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = reciter.name,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            contentScale = ContentScale.Crop,
                                            loading = {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFFD700),
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            },
                                            error = {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFFD700),
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = reciter.name,
                                            color = Color(0xFFFFD700),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = reciter.description,
                                            color = Color.White.copy(alpha = 0.8f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFFFD700))
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "نشط",
                                                color = Color.Black,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Surah Selection Dialog
    if (showSurahDialog) {
        Dialog(onDismissRequest = { showSurahDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1C31)),
                border = BorderStroke(2.dp, Color(0xFFFFD700)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .fillMaxHeight(0.85f)
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = null,
                                tint = Color(0xFFFFD700),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "فهرس سور القرآن الكريم (١١٤ سورة)",
                                color = Color(0xFFFFD700),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = { showSurahDialog = false },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق",
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    var surahSearchQuery by remember { mutableStateOf("") }
                    OutlinedTextField(
                        value = surahSearchQuery,
                        onValueChange = { surahSearchQuery = it },
                        placeholder = { Text("ابحث عن سورة...", color = Color.Gray, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFFFD700)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF13223C),
                            unfocusedContainerColor = Color(0xFF13223C),
                            focusedBorderColor = Color(0xFFFFD700),
                            unfocusedBorderColor = Color(0xFFC5A059).copy(alpha = 0.5f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val filteredSurahs = remember(surahs, surahSearchQuery) {
                        val q = surahSearchQuery.trim()
                        if (q.isEmpty()) surahs else surahs.filter {
                            it.nameAr.contains(q) || it.nameEn.contains(q, ignoreCase = true) || it.number.toString() == q
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 10.dp)
                    ) {
                        items(filteredSurahs, key = { it.number }) { surah ->
                            val isSelected = selectedSurah?.number == surah.number

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) Color(0xFF1B3860) else Color(0xFF12223C)
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFFFFD700) else Color(0xFFC5A059).copy(alpha = 0.3f)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tvFocus(
                                        shape = RoundedCornerShape(10.dp),
                                        focusedBorderColor = Color(0xFFFFD700),
                                        focusedBorderWidth = 3.dp,
                                        scaleFactor = 1.05f
                                    )
                                    .clickable {
                                        selectedSurah = surah
                                        val activeR = selectedReciter ?: reciters.first()
                                        playAudio(activeR, surah)
                                        showSurahDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF0D1C31))
                                                .border(1.dp, Color(0xFFFFD700), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = toArabicNumerals(surah.number),
                                                color = Color(0xFFFFD700),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Column {
                                            Text(
                                                text = "سورة ${surah.nameAr}",
                                                color = Color(0xFFFFD700),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${surah.type} • ${surah.versesCount} آية",
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFFFFD700),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// REST API core reader for verses text
private suspend fun fetchSurahVerses(surahNumber: Int): List<String> = withContext(Dispatchers.IO) {
    if (com.example.util.SecurityUtils.isSecurityThreatDetected(com.example.SoloIPTVApplication.instance)) {
        throw java.io.IOException("Network blocked due to security threat")
    }
    val list = mutableListOf<String>()
    try {
        val url = URL("https://api.alquran.cloud/v1/surah/$surahNumber")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 4000
        conn.readTimeout = 4000
        if (conn.responseCode == 200) {
            val r = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val sb = java.lang.StringBuilder()
            var line: String?
            while (r.readLine().also { line = it } != null) {
                sb.append(line)
            }
            r.close()
            val json = JSONObject(sb.toString())
            val data = json.getJSONObject("data")
            val ayahs = data.getJSONArray("ayahs")
            for (i in 0 until ayahs.length()) {
                val ayah = ayahs.getJSONObject(i)
                val text = ayah.getString("text")
                list.add(text)
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    list
}

private fun formatShortReciterName(fullName: String): String {
    return when {
        fullName.contains("السديس") -> "الشيخ السديس"
        fullName.contains("العفاسي") -> "الشيخ العفاسي"
        fullName.contains("الحصري") -> "الشيخ الحصري"
        fullName.contains("المنشاوي") -> "الشيخ المنشاوي"
        fullName.contains("المعيقلي") -> "الشيخ المعيقلي"
        fullName.contains("البنا") -> "الشيخ البنا"
        fullName.contains("الدوسري") -> "الشيخ ياسر الدوسري"
        fullName.contains("عبد الباسط") -> "الشيخ عبد الباسط"
        fullName.contains("الغامدي") -> "الشيخ سعد الغامدي"
        fullName.contains("العجمي") -> "الشيخ أحمد العجمي"
        fullName.contains("القطامي") -> "الشيخ ناصر القطامي"
        fullName.contains("عباد") -> "الشيخ فارس عباد"
        fullName.contains("الشريم") -> "الشيخ سعود الشريم"
        fullName.contains("الكردي") -> "الشيخ رعد الكردي"
        fullName.contains("الجليل") -> "الشيخ خالد الجليل"
        fullName.contains("البلوشي") -> "الشيخ هزاع البلوشي"
        fullName.contains("اليمني") -> "الشيخ وديع اليمني"
        fullName.contains("صبحي") -> "الشيخ إسلام صبحي"
        fullName.contains("جابر") -> "الشيخ علي جابر"
        fullName.contains("خاطر") -> "الشيخ صلاح بو خاطر"
        fullName.contains("الشاطري") -> "الشيخ أبو بكر الشاطري"
        fullName.contains("أبكر") -> "الشيخ إدريس أبكر"
        fullName.contains("السالمي") -> "الشيخ منصور السالمي"
        fullName.contains("صوفي") -> "الشيخ عبد الرشيد صوفي"
        else -> if (fullName.startsWith("الشيخ")) fullName else "الشيخ $fullName"
    }
}

private fun toArabicNumerals(number: Int): String {
    val englishDigits = number.toString()
    val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    val sb = StringBuilder()
    for (ch in englishDigits) {
        if (ch in '0'..'9') {
            sb.append(arabicDigits[ch - '0'])
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

private fun getTafsirSample(surahNum: Int, verseNum: Int): String {
    return when (surahNum) {
        1 -> when (verseNum) {
            1 -> "التفسير الميسر: أبدأ قراءتي باسم الله مستعيناً به، (الله) علم على الرب تبارك وتعالى، المعبود بحق دون سواه، وهو أخص أسماء الله تعالى."
            2 -> "التفسير الميسر: الثناء على الله بصفاته التي كلها أوصاف كمال، وبنعمه الظاهرة والباطنة الدينية والدنيوية."
            3 -> "(الرَّحْمَنِ): الذي وسعت رحمته جميع الخلائق، (الرَّحِيمِ): بالمؤمنين."
            4 -> "وهو سبحانه وتعالى المالك المترتب له الملك والتدبير كله يوم القيامة، يوم الجزاء والحساب."
            5 -> "إياك وحدك نعبد، وإياك وحدك نستعين على طاعتك وفي جميع أمورنا."
            6 -> "وفقنا واهدنا إلى الطريق المستقيم والثبات عليه، وهو الإسلام."
            else -> "صراط الذين أنعمت عليهم من النبيين والصديقين والشهداء والصالحين، غير صراط المغضوب عليهم ولا الضالين."
        }
        else -> "التفسير الميسر: هذه الآية الكريمة تبيّن هداية القرآن المجيد وعظمته ونوره للقلوب والصدور، وحثّ المؤمنين على الإيمان بالغيب وإقامة الصلاة والإنفاق مما رزقهم الله تعالى ابتغاء مرضاته وجنته."
    }
}
