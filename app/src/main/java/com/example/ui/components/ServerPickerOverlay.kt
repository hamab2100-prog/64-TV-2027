package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.tvFocus

@Composable
fun ServerPickerOverlay(
    visible: Boolean,
    channelTitle: String,
    candidateUrls: List<String>,
    selectedIndex: Int,
    onSelectServer: (Int) -> Unit,
    onDismiss: () -> Unit,
    candidateHasHeaders: List<Boolean> = emptyList()
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(initialScale = 0.94f) + fadeIn(),
                exit = scaleOut(targetScale = 0.94f) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .widthIn(min = 260.dp, max = 380.dp)
                        .heightIn(max = 380.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xF50B1324))
                        .border(1.5.dp, Color(0xFF2E4A7D), RoundedCornerShape(16.dp))
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {}
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Dns,
                                contentDescription = null,
                                tint = Color(0xFFFFD700),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "سيرفرات القناة (${candidateUrls.size})",
                                    color = Color(0xFFFFD700),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (channelTitle.isNotBlank()) {
                                    Text(
                                        text = channelTitle,
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .clip(CircleShape)
                                .tvFocus(shape = CircleShape, scaleFactor = 1.1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق قائمة السيرفرات",
                                tint = Color.White
                            )
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(candidateUrls, key = { idx, url -> "${idx}_$url" }) { idx, url ->
                            val isSelected = idx == selectedIndex
                            val format = when {
                                url.substringBefore('?').endsWith(".m3u8", ignoreCase = true) -> "HLS"
                                url.substringBefore('?').endsWith(".mpd", ignoreCase = true) -> "DASH"
                                else -> "VIDEO"
                            }
                            val isProxy = url.contains("/functions/v1/stream-proxy", ignoreCase = true)
                            val hasHeaders = candidateHasHeaders.getOrNull(idx) == true
                            val sourceSubtitle = when {
                                idx == 0 && isProxy -> "السيرفر الأساسي · قاعدة البيانات / Headers"
                                idx == 0 && hasHeaders -> "السيرفر الأساسي · Headers"
                                idx == 0 -> "السيرفر الأساسي"
                                isProxy -> "قاعدة البيانات / Headers (Proxy)"
                                hasHeaders -> "سيرفر احتياطي · Headers"
                                else -> "سيرفر احتياطي"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) Color(0xFF1E3A8A) else Color(0xFF132036))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) Color(0xFFFFD700) else Color(0xFF1F304D),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .tvFocus(shape = RoundedCornerShape(12.dp), scaleFactor = 1.03f)
                                    .clickable {
                                        onSelectServer(idx)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.PlayArrow,
                                    contentDescription = if (isSelected) "السيرفر الحالي" else "تشغيل السيرفر",
                                    tint = if (isSelected) Color(0xFFFFD700) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "السيرفر ${idx + 1}",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = sourceSubtitle,
                                        color = if (isProxy || hasHeaders) Color(0xFF93C5FD) else Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) Color(0xFFFFD700).copy(alpha = 0.2f) else Color(0xFF1E2D42))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = format,
                                        color = if (isSelected) Color(0xFFFFD700) else Color(0xFF93C5FD),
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
