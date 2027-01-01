package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.example.data.AppSectionSettingsStore
import com.sixtyfourtv.cloudstream.runtime.RegisteredPluginRecord

@Composable
internal fun AdminSectionVisibilityScreen(
    plugins: List<RegisteredPluginRecord>
) {
    val context = LocalContext.current
    val revision = AppSectionSettingsStore.revision
    val sections = listOf(
        Triple("LIVE", "البث المباشر", "إظهار أو إخفاء قسم القنوات المباشرة."),
        Triple("MOVIE", "الأفلام", "إظهار أو إخفاء قسم الأفلام."),
        Triple("SERIES", "المسلسلات", "إظهار أو إخفاء قسم المسلسلات."),
        Triple("ANIME", "ANIME", "قسم مستقل لأعمال الأنمي المعلّمة أو الموجّهة إليه."),
        Triple("QURAN", "القرآن الكريم", "إظهار أو إخفاء مدخل القرآن من الواجهة.")
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
            border = BorderStroke(1.dp, AdminBorderDark),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("التحكم في أقسام التطبيق", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "عطّل أي قسم لإخفائه من شريط التنقل وبطاقات الصفحة الرئيسية. إعادة التفعيل تعيده مباشرة دون حذف محتواه.",
                    color = AdminTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
        sections.forEach { (key, title, description) ->
            val enabled = AppSectionSettingsStore.isSectionVisible(context, key)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
                border = BorderStroke(1.dp, AdminBorderDark),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        if (enabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null,
                        tint = if (enabled) AdminSuccessGreen else AdminTextMuted,
                        modifier = Modifier.size(21.dp)
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(description, color = AdminTextMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { AppSectionSettingsStore.setSectionVisible(context, key, it) }
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
            border = BorderStroke(1.dp, AdminBorderDark),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("توجيه الإضافات إلى ANIME", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "فعّل الخيار أمام الإضافة إذا كان محتواها أنمي. ستُنقل عناصرها إلى قسم ANIME بدلاً من عرضها ضمن الأفلام أو المسلسلات. وتبقى العناصر التي تعلّمها الإضافة تلقائياً كأنمي ضمن القسم أيضاً.",
                    color = AdminTextMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }
        if (plugins.isEmpty()) {
            Text("لا توجد إضافات مسجلة حالياً.", color = AdminTextMuted, fontSize = 12.sp)
        } else {
            plugins.sortedBy { it.displayName.lowercase() }.forEach { plugin ->
                val routed = AppSectionSettingsStore.isPluginRoutedToAnime(context, plugin.pluginId)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AdminSurfaceDark),
                    border = BorderStroke(1.dp, AdminBorderDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(plugin.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (routed) "المحتوى موجّه إلى ANIME" else "المسار الأصلي للإضافة", color = AdminTextMuted, fontSize = 10.sp)
                        }
                        Switch(
                            checked = routed,
                            onCheckedChange = { AppSectionSettingsStore.setPluginRoutedToAnime(context, plugin.pluginId, it) }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
