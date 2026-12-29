package com.sixtyfourtv.cloudstream.lab

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LabColors {
    val Obsidian = Color(0xFF0B0E14)
    val SlateSurface = Color(0xFF131823)
    val ElevatedSlate = Color(0xFF1B2230)
    val BorderMuted = Color(0xFF283244)
    val TealAccent = Color(0xFF2DD4BF)
    val TealDark = Color(0xFF0B2E2A)
    val AmberWarn = Color(0xFFF59E0B)
    val AmberContainer = Color(0xFF2B2110)
    val CrimsonError = Color(0xFFEF4444)
    val CrimsonContainer = Color(0xFF2F1518)
    val EmeraldOk = Color(0xFF10B981)
    val EmeraldContainer = Color(0xFF102A22)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
}

private val OscarLabColorScheme = darkColorScheme(
    primary = LabColors.TealAccent,
    onPrimary = Color(0xFF04201C),
    primaryContainer = LabColors.TealDark,
    onPrimaryContainer = LabColors.TealAccent,
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF062133),
    background = LabColors.Obsidian,
    onBackground = LabColors.TextPrimary,
    surface = LabColors.SlateSurface,
    onSurface = LabColors.TextPrimary,
    surfaceVariant = LabColors.ElevatedSlate,
    onSurfaceVariant = LabColors.TextSecondary,
    outline = LabColors.BorderMuted,
    error = LabColors.CrimsonError,
    errorContainer = LabColors.CrimsonContainer,
    onErrorContainer = Color(0xFFFECACA)
)

private val OscarLabTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 28.sp,
        color = LabColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 22.sp,
        color = LabColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = LabColors.TextPrimary
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = LabColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
        lineHeight = 15.sp
    )
)

private val OscarLabShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp)
)

@Composable
fun OscarLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OscarLabColorScheme,
        typography = OscarLabTypography,
        shapes = OscarLabShapes,
        content = content
    )
}
