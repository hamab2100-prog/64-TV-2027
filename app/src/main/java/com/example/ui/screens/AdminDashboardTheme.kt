package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaAccentWarm
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaSage
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceWarm
import com.example.ui.theme.CinemaText
import com.example.ui.theme.CinemaTextMuted
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Approved 64 TV Cinema color tokens mapped strictly for the Admin Dashboard.
 * Dark indigo and violet palette aligned with the supplied streaming reference.
 */
/**
 * Parent-card motion: observes focus moving among descendant controls without
 * adding another focus stop to the D-pad navigation order.
 */
internal fun Modifier.adminSectionMotion(
    scaleFactor: Float = 1.018f,
    liftDp: Dp = 2.dp
): Modifier = composed {
    var containsFocus by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (containsFocus) scaleFactor else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "admin_section_scale"
    )
    val lift by animateFloatAsState(
        targetValue = if (containsFocus) -liftDp.value else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "admin_section_lift"
    )
    this
        .onFocusChanged { containsFocus = it.hasFocus }
        .zIndex(if (containsFocus) 2f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = lift * density
        }
}

internal object AdminPalette {
    val Background = CinemaBackground        // #0E0728
    val Surface = CinemaSurface              // #171033
    val SurfaceElevated = Color(0xFF211A40)  // Raised indigo surface
    val SurfaceWarm = CinemaSurfaceWarm      // #29204D
    val SidebarBg = Color(0xFF0A061C)        // Deep indigo sidebar
    val Border = CinemaBorder                // #514477
    val BorderSubtle = Color(0xFF352A55)
    val TextPrimary = CinemaText             // #F5F2FF
    val TextMuted = CinemaTextMuted          // #B8B1D0
    val AccentRed = CinemaAccent             // #8065D8
    val AccentCopper = CinemaAccentWarm      // #65C8E8
    val AccentCopperSoft = Color(0x2E65C8E8)
    val AccentRedSoft = Color(0x2E8065D8)
    val Sage = CinemaSage                    // #7C877A
    val SageSoft = Color(0x287C877A)
}

internal enum class AdminSectionTab(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String
) {
    // Kept concise for clean sidebar rendering on TV & tablets
    OVERVIEW("لوحة المعلومات", "نظرة شاملة", com.example.ui.screens.AdminIcons.Dashboard, "admin_tab_overview"),
    UPDATES("تحديث التطبيق", "إصدارات 64 TV", com.example.ui.screens.AdminIcons.Updates, "admin_tab_updates"),
    UPLOAD_CS3("إضافات CS3", "رفع وفحص محلي", com.example.ui.screens.AdminIcons.Upload, "admin_tab_upload_cs3"),
    PLUGIN_LINKS("روابط الإضافات", "مستودعات ومصادر", com.example.ui.screens.AdminIcons.Links, "admin_tab_plugin_links"),
    LIVE_CHANNELS("القنوات المباشرة", "تنظيم وإخفاء", com.example.ui.screens.AdminIcons.Live, "admin_tab_live_channels"),
    MEDIA_CATALOG("الأفلام والمسلسلات", "المصادر والتوجيه", com.example.ui.screens.AdminIcons.Media, "admin_tab_media_catalog"),
    SECTION_VISIBILITY("إدارة ظهور الأقسام", "تفعيل وتعطيل وتوجيه الأنمي", com.example.ui.screens.AdminIcons.Visibility, "admin_tab_section_visibility"),
    SUBSCRIBERS("حسابات المشتركين", "إنشاء وإدارة الاشتراكات", com.example.ui.screens.AdminIcons.Subscribers, "admin_tab_subscribers"),
    SETTINGS("إعدادات النظام", "البيئة والمزامنة", com.example.ui.screens.AdminIcons.Settings, "admin_tab_settings"),
    SECURITY_LOG("السجل والأمان", "التشخيص والتحقق", com.example.ui.screens.AdminIcons.Security, "admin_tab_security_log")
}

internal object AdminIcons {
    val Dashboard: ImageVector get() = androidx.compose.material.icons.Icons.Filled.Dashboard
    val Updates: ImageVector get() = androidx.compose.material.icons.Icons.Filled.SystemUpdate
    val Upload: ImageVector get() = androidx.compose.material.icons.Icons.Filled.UploadFile
    val Links: ImageVector get() = androidx.compose.material.icons.Icons.Filled.Hub
    val Live: ImageVector get() = androidx.compose.material.icons.Icons.Filled.LiveTv
    val Media: ImageVector get() = androidx.compose.material.icons.Icons.Filled.MovieFilter
    val Subscribers: ImageVector get() = androidx.compose.material.icons.Icons.Filled.People
    val Settings: ImageVector get() = androidx.compose.material.icons.Icons.Filled.Tune
    val Security: ImageVector get() = androidx.compose.material.icons.Icons.Filled.Security
    val Visibility: ImageVector get() = androidx.compose.material.icons.Icons.Filled.Visibility
}

/**
 * Refined cinematic TV remote focus modifier for Admin Dashboard controls.
 * Produces smooth Scale + Lift + Shadow elevation + warm Copper glow ring without jarring jumpiness.
 */
internal fun Modifier.tvDashboardFocus(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedBorderColor: Color = AdminPalette.AccentCopper,
    glowColor: Color = AdminPalette.AccentCopper.copy(alpha = 0.55f),
    scaleFactor: Float = 1.035f,
    liftDp: Dp = 3.dp,
    borderWidth: Dp = 2.dp
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) scaleFactor else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dash_focus_scale"
    )
    val lift by animateFloatAsState(
        targetValue = if (isFocused) -liftDp.value else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dash_focus_lift"
    )
    val elevation by animateFloatAsState(
        targetValue = if (isFocused) 18f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dash_focus_elevation"
    )

    this
        .zIndex(if (isFocused) 20f else 0f)
        .onFocusChanged { isFocused = it.isFocused }
        .focusable()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = lift * density
            shadowElevation = elevation * density
            this.shape = shape
            clip = false
        }
        .then(
            if (isFocused) {
                Modifier
                    .shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = glowColor,
                        spotColor = glowColor
                    )
                    .border(width = borderWidth, color = focusedBorderColor, shape = shape)
            } else {
                Modifier
            }
        )
}

@Composable
internal fun AdminDashboardCard(
    modifier: Modifier = Modifier,
    containerBrush: Brush? = null,
    containerColor: Color = AdminPalette.Surface,
    borderColor: Color = AdminPalette.BorderSubtle,
    shape: Shape = RoundedCornerShape(16.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.adminSectionMotion(),
        shape = shape,
        color = if (containerBrush != null) Color.Transparent else containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (containerBrush != null) Modifier.background(containerBrush) else Modifier)
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
internal fun AdminKpiCard(
    label: String,
    value: String,
    helper: String,
    icon: ImageVector,
    accentColor: Color = AdminPalette.AccentCopper,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(16.dp)
    val cardBrush = Brush.verticalGradient(
        colors = listOf(
            AdminPalette.SurfaceElevated,
            AdminPalette.Surface
        )
    )
    Surface(
        modifier = modifier
            .heightIn(min = 104.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .tvDashboardFocus(shape = shape, focusedBorderColor = accentColor, glowColor = accentColor.copy(alpha = 0.45f))
                        .clip(shape)
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, AdminPalette.BorderSubtle),
        shadowElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBrush)
        ) {
            // Subtle top warm highlight line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.85f), Color.Transparent)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        color = AdminPalette.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(accentColor.copy(alpha = 0.16f))
                            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = value,
                    color = AdminPalette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = helper,
                    color = AdminPalette.TextMuted.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun AdminStatusPill(
    text: String,
    tint: Color,
    showDot: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = tint.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.38f)),
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tint)
                )
            }
            Text(
                text = text,
                color = tint,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AdminSectionHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(AdminPalette.SurfaceWarm, AdminPalette.Surface)
                    )
                )
                .border(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = AdminPalette.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = AdminPalette.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
internal fun AdminEmptyStateCard(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Default.ExtensionOff,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    AdminDashboardCard(
        containerBrush = Brush.verticalGradient(
            colors = listOf(AdminPalette.SurfaceElevated.copy(alpha = 0.8f), AdminPalette.Surface)
        ),
        borderColor = AdminPalette.BorderSubtle,
        contentPadding = PaddingValues(28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(AdminPalette.AccentCopperSoft)
                    .border(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = AdminPalette.AccentCopper, modifier = Modifier.size(26.dp))
            }
            Text(title, color = AdminPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = AdminPalette.TextMuted, fontSize = 12.sp)
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminPalette.AccentCopper.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tvDashboardFocus(shape = RoundedCornerShape(10.dp))
                ) {
                    Text(actionLabel, color = AdminPalette.AccentCopper, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun adminTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = AdminPalette.TextPrimary,
    unfocusedTextColor = AdminPalette.TextPrimary,
    focusedBorderColor = AdminPalette.AccentCopper,
    unfocusedBorderColor = AdminPalette.Border,
    focusedLabelColor = AdminPalette.AccentCopper,
    unfocusedLabelColor = AdminPalette.TextMuted,
    cursorColor = AdminPalette.AccentCopper,
    focusedContainerColor = AdminPalette.Background.copy(alpha = 0.55f),
    unfocusedContainerColor = AdminPalette.Background.copy(alpha = 0.4f)
)

internal fun formatFileSizeBytes(bytes: Long): String {
    if (bytes <= 0L) return "غير متاح"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}

internal fun extractSafeHost(rawUrl: String): String {
    return try {
        val uri = URI(rawUrl.trim())
        uri.host?.takeIf { it.isNotBlank() } ?: "غير متاح"
    } catch (_: Exception) {
        "غير متاح"
    }
}

internal fun formatTimestampAr(millis: Long): String {
    if (millis <= 0L) return "غير متاح"
    return try {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))
    } catch (_: Exception) {
        "غير متاح"
    }
}
