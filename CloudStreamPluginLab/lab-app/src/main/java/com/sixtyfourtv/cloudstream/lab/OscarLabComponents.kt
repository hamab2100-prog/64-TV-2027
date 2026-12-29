package com.sixtyfourtv.cloudstream.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun LabHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = stringResource(R.string.lab_subtitle),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = LabColors.TealDark,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, LabColors.TealAccent.copy(alpha = 0.4f))
        ) {
            Text(
                text = "LAB ONLY",
                style = MaterialTheme.typography.labelMedium,
                color = LabColors.TealAccent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun SecurityWarningCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = LabColors.AmberContainer,
        border = BorderStroke(1.dp, LabColors.AmberWarn.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = stringResource(R.string.cd_security_icon),
                tint = LabColors.AmberWarn,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.security_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = LabColors.AmberWarn
                )
                Text(
                    text = stringResource(R.string.security_banner_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFDE68A)
                )
            }
        }
    }
}

@Composable
fun PluginControlCard(
    state: OscarLabUiState,
    onPickFile: () -> Unit,
    onLoadPlugin: () -> Unit,
    onUnloadPlugin: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = LabColors.SlateSurface,
        border = BorderStroke(1.dp, LabColors.BorderMuted)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "إدارة الإضافة (OscarTv.cs3)",
                    style = MaterialTheme.typography.titleMedium
                )
                PhaseStatusChip(phase = state.phase)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPickFile,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_cs3_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_pick_file),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onLoadPlugin,
                    enabled = state.hasPendingBytes && state.phase != PluginLoadPhase.LOADING && state.phase != PluginLoadPhase.LOADED,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LabColors.EmeraldOk,
                        contentColor = Color(0xFF042014)
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("load_plugin_button")
                ) {
                    if (state.phase == PluginLoadPhase.LOADING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF042014)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(R.string.btn_load_plugin), maxLines = 1)
                }

                if (state.phase == PluginLoadPhase.LOADED) {
                    OutlinedButton(
                        onClick = onUnloadPlugin,
                        border = BorderStroke(1.dp, LabColors.BorderMuted),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("unload_plugin_button")
                    ) {
                        Text(stringResource(R.string.btn_unload_plugin), maxLines = 1)
                    }
                }
            }

            Text(
                text = state.statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = when (state.phase) {
                    PluginLoadPhase.LOADED -> LabColors.EmeraldOk
                    PluginLoadPhase.FAILED -> LabColors.CrimsonError
                    else -> LabColors.TextSecondary
                }
            )

            AnimatedVisibility(visible = state.pluginInfo != null) {
                state.pluginInfo?.let { info ->
                    PluginInfoDetails(info = info)
                }
            }
        }
    }
}

@Composable
private fun PhaseStatusChip(phase: PluginLoadPhase) {
    val (label, bg, fg) = when (phase) {
        PluginLoadPhase.NO_FILE -> Triple("بانتظار ملف", LabColors.ElevatedSlate, LabColors.TextSecondary)
        PluginLoadPhase.FILE_INSPECTED -> Triple("تم الفحص", LabColors.AmberContainer, LabColors.AmberWarn)
        PluginLoadPhase.LOADING -> Triple("جارٍ التحميل", LabColors.TealDark, LabColors.TealAccent)
        PluginLoadPhase.LOADED -> Triple("محمّلة", LabColors.EmeraldContainer, LabColors.EmeraldOk)
        PluginLoadPhase.FAILED -> Triple("فشل", LabColors.CrimsonContainer, LabColors.CrimsonError)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PluginInfoDetails(info: LabPluginInfo) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = LabColors.ElevatedSlate
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InfoRow("الملف", "${info.fileName} (${info.fileSizeBytes} bytes)")
            InfoRow("اسم الإضافة", "${info.name ?: "-"}  |  الإصدار: ${info.version ?: "-"}")
            InfoRow("الكلاس", info.internalClassName ?: "-", mono = true)
            InfoRow(
                "التوقيع",
                if (info.hasSignature) "موقّعة" else "غير موقّعة (META-INF فارغ)"
            )
            InfoRow(
                "SHA-256",
                "${info.sha256.take(20)}... (${if (info.matchesKnownHash) "يطابق المرجع" else "نسخة مختلفة"})",
                mono = true
            )
            InfoRow(
                "توافق ABI",
                if (info.oscarAbiReady) "جاهز لمسار الاستخراج" else "ناقص (${info.missingAbiSymbols.size})"
            )
            if (info.registeredApiName != null) {
                InfoRow("مزود APIHolder", "${info.registeredApiName} (${info.supportedTypes.joinToString()})")
            }
            if (info.settingsUiMissingSymbols.isNotEmpty()) {
                Text(
                    text = "ملاحظة: شاشة إعدادات الإضافة فقط غير مضمّنة (${info.settingsUiMissingSymbols.size}) ولا تمنع استخراج القنوات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LabColors.AmberWarn
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = LabColors.TextSecondary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelMedium.copy(color = LabColors.TextPrimary)
            } else {
                MaterialTheme.typography.bodySmall.copy(color = LabColors.TextPrimary, fontWeight = FontWeight.Medium)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CategoriesAndChannelsCard(
    state: OscarLabUiState,
    onExtractCategories: () -> Unit,
    onSelectCategory: (Int) -> Unit,
    onSelectChannel: (LabChannelItem) -> Unit,
    onPlaySelectedChannel: () -> Unit,
    onSelectEpisode: (LabEpisodeItem) -> Unit,
    onSelectLink: (LabStreamLink) -> Unit,
    onShowMoreItems: () -> Unit = {},
    onShowAllItems: () -> Unit = {}
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = LabColors.SlateSurface,
        border = BorderStroke(1.dp, LabColors.BorderMuted)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        tint = LabColors.TealAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "التصنيفات والقنوات",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (state.categories.isNotEmpty()) {
                    Text(
                        text = "${state.categories.size} تصنيف • ${state.totalChannelsCount} عنصر",
                        style = MaterialTheme.typography.bodySmall,
                        color = LabColors.TealAccent
                    )
                }
            }

            Button(
                onClick = onExtractCategories,
                enabled = state.phase == PluginLoadPhase.LOADED && !state.isExtractingCategories,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("extract_categories_button")
            ) {
                if (state.isExtractingCategories) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جارٍ استخراج التصنيفات...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_extract_categories))
                }
            }

            if (state.categories.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = LabColors.ElevatedSlate
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LiveTv,
                            contentDescription = null,
                            tint = LabColors.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_channels_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.empty_channels_hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                // Category chips row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.categories.forEachIndexed { idx, cat ->
                        val selected = idx == state.selectedCategoryIndex
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(idx) },
                            label = {
                                Text(
                                    text = "${cat.name} (${cat.items.size})",
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LabColors.TealDark,
                                selectedLabelColor = LabColors.TealAccent
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                // Channels list for selected category (windowed progressively to keep UI responsive while retaining all items)
                val items = state.selectedCategory?.items.orEmpty()
                val visibleLimit = state.visibleItemsLimit.coerceAtLeast(DEFAULT_VISIBLE_ITEMS_LIMIT)
                val displayedItems = if (items.size > visibleLimit) items.take(visibleLimit) else items

                if (items.size > DEFAULT_VISIBLE_ITEMS_LIMIT) {
                    Text(
                        text = "يُعرض ${displayedItems.size} من أصل ${items.size} عنصر",
                        style = MaterialTheme.typography.bodySmall,
                        color = LabColors.TextSecondary
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    displayedItems.forEach { channel ->
                        key(channel.id) {
                            val isSelected = state.selectedChannel?.id == channel.id
                            ChannelRow(
                                channel = channel,
                                selected = isSelected,
                                onClick = { onSelectChannel(channel) }
                            )
                        }
                    }
                }

                if (items.size > displayedItems.size) {
                    val remaining = items.size - displayedItems.size
                    val nextStep = remaining.coerceAtMost(DEFAULT_VISIBLE_ITEMS_LIMIT)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onShowMoreItems,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, LabColors.TealAccent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("show_more_items_button")
                        ) {
                            Text(
                                text = "عرض المزيد (+$nextStep)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onShowAllItems,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("show_all_items_button")
                        ) {
                            Text(
                                text = "عرض الكل (${items.size})",
                                maxLines = 1
                            )
                        }
                    }
                }

                // Selected channel action button
                AnimatedVisibility(visible = state.selectedChannel != null) {
                    state.selectedChannel?.let { selected ->
                        Button(
                            onClick = onPlaySelectedChannel,
                            enabled = !state.isExtractingLinks,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LabColors.TealAccent,
                                contentColor = Color(0xFF04201C)
                            ),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("play_channel_button")
                        ) {
                            if (state.isExtractingLinks) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF04201C)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("جارٍ استخراج روابط البث...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_channel_play),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${stringResource(R.string.btn_play_channel)}: ${selected.name}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Episodes picker if TvSeriesLoadResponse returned episodes
                if (state.availableEpisodes.isNotEmpty()) {
                    Text("الحلقات:", style = MaterialTheme.typography.bodySmall, color = LabColors.TealAccent)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.availableEpisodes.forEach { ep ->
                            FilterChip(
                                selected = state.selectedEpisode?.id == ep.id,
                                onClick = { onSelectEpisode(ep) },
                                label = { Text(ep.name, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                // Extracted links/servers switcher
                if (state.extractedLinks.isNotEmpty()) {
                    Text(
                        text = "روابط البث المستخرجة (${state.extractedLinks.size}):",
                        style = MaterialTheme.typography.bodySmall,
                        color = LabColors.EmeraldOk
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.extractedLinks.forEach { link ->
                            FilterChip(
                                selected = state.playerState.activeLink?.id == link.id,
                                onClick = { onSelectLink(link) },
                                label = { Text(link.label, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: LabChannelItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = if (selected) LabColors.TealDark else LabColors.ElevatedSlate,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) LabColors.TealAccent else LabColors.BorderMuted.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.LiveTv,
                    contentDescription = null,
                    tint = if (selected) LabColors.TealAccent else LabColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = LabColors.Obsidian.copy(alpha = 0.7f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = channel.typeName,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (channel.typeName.equals("Live", true)) LabColors.TealAccent else LabColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun PlayerSectionCard(
    playerState: PlayerState,
    retryNonce: Int,
    onStateChanged: (PlaybackPhase, String?) -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = LabColors.SlateSurface,
        border = BorderStroke(1.dp, LabColors.BorderMuted)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "مشغل الفيديو (Media3 HLS / DASH)",
                    style = MaterialTheme.typography.titleMedium
                )
                playerState.activeLink?.let { link ->
                    Surface(
                        color = LabColors.TealDark,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = link.format.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = LabColors.TealAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.small)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val activeLink = playerState.activeLink
                if (activeLink != null) {
                    OscarVideoPlayer(
                        link = activeLink,
                        retryNonce = retryNonce,
                        onStateChanged = onStateChanged,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_player_icon),
                            tint = LabColors.TextSecondary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = when (playerState.phase) {
                                PlaybackPhase.EXTRACTING -> "جارٍ استخراج رابط البث الحقيقي..."
                                PlaybackPhase.ERROR -> "تعذّر تشغيل القناة"
                                else -> "اختر قناة واضغط «تشغيل القناة»"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (playerState.phase == PlaybackPhase.BUFFERING || playerState.phase == PlaybackPhase.EXTRACTING) {
                    CircularProgressIndicator(
                        color = LabColors.TealAccent,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            if (playerState.activeChannelName != null) {
                Text(
                    text = "القناة: ${playerState.activeChannelName} • الحالة: ${playbackPhaseLabel(playerState.phase)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = when (playerState.phase) {
                        PlaybackPhase.PLAYING -> LabColors.EmeraldOk
                        PlaybackPhase.ERROR -> LabColors.CrimsonError
                        else -> LabColors.TextSecondary
                    }
                )
            }

            playerState.activeLink?.let { link ->
                Text(
                    text = LabLogSanitizer.redact(
                        "Headers ممرّرة: ${link.headers.keys.joinToString().ifBlank { "لا يوجد" }} | " +
                            "Referer: ${if (link.referer.isNotBlank()) "موجود" else "غير محدد"}"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = LabColors.TextSecondary
                )
            }

            playerState.httpProbeSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = LabColors.TextSecondary
                )
            }

            if (!playerState.errorMessage.isNullOrBlank()) {
                Surface(
                    color = LabColors.CrimsonContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = LabColors.CrimsonError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = playerState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFECACA)
                        )
                    }
                }
            }

            if (playerState.activeLink != null || playerState.phase == PlaybackPhase.ERROR) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (playerState.activeLink != null) {
                        OutlinedButton(
                            onClick = onRetry,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("retry_player_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_retry_player))
                        }
                    }
                    OutlinedButton(
                        onClick = onStop,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stop_player_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_stop_player))
                    }
                }
            }
        }
    }
}

private fun playbackPhaseLabel(phase: PlaybackPhase): String = when (phase) {
    PlaybackPhase.IDLE -> "متوقف"
    PlaybackPhase.EXTRACTING -> "استخراج الرابط"
    PlaybackPhase.BUFFERING -> "جارٍ التحميل..."
    PlaybackPhase.PLAYING -> "يعمل الآن"
    PlaybackPhase.ENDED -> "انتهى البث"
    PlaybackPhase.ERROR -> "خطأ تشغيل"
}

@Composable
fun DiagnosticLogCard(
    logs: List<LabLogEntry>,
    onCopy: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = LabColors.SlateSurface,
        border = BorderStroke(1.dp, LabColors.BorderMuted)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = LabColors.TealAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "سجل التشخيص (${logs.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row {
                    IconButton(
                        onClick = onCopy,
                        enabled = logs.isNotEmpty(),
                        modifier = Modifier.testTag("copy_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_logs),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onClear,
                        enabled = logs.isNotEmpty(),
                        modifier = Modifier.testTag("clear_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_clear_logs),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = LabColors.BorderMuted)

            if (logs.isEmpty()) {
                Text(
                    text = stringResource(R.string.empty_logs_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = LabColors.Obsidian
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        logs.takeLast(60).reversed().forEach { entry ->
                            val color = when (entry.level) {
                                LabLogLevel.INFO -> LabColors.TextSecondary
                                LabLogLevel.SUCCESS -> LabColors.EmeraldOk
                                LabLogLevel.WARN -> LabColors.AmberWarn
                                LabLogLevel.ERROR -> LabColors.CrimsonError
                            }
                            Text(
                                text = "[${entry.timestamp}] ${entry.message}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = color,
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UnsignedConfirmDialog(
    info: LabPluginInfo,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LabColors.SlateSurface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = stringResource(R.string.cd_security_icon),
                tint = LabColors.AmberWarn
            )
        },
        title = {
            Text(stringResource(R.string.unsigned_dialog_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "الإضافة المختارة (${info.name ?: info.fileName}) غير موقّعة رقمياً. " +
                        "عند الموافقة سيتم تحميل كود DEX الخاص بها وتشغيله بصلاحيات تطبيق المختبر المستقل هذا فقط.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!info.matchesKnownHash) {
                    Text(
                        text = "تنبيه إضافي: بصمة SHA-256 لهذا الملف لا تطابق النسخة المرجعية التي تم فحصها مسبقاً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LabColors.CrimsonError
                    )
                }
                Text(
                    text = "هذا الإجراء مخصص للتجربة داخل Oscar TV Lab ولا يؤثر إطلاقاً على تطبيق 64 TV الرئيسي.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LabColors.AmberWarn
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LabColors.AmberWarn,
                    contentColor = Color(0xFF1F1300)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_unsigned_button")
            ) {
                Text(stringResource(R.string.unsigned_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_unsigned_button")
            ) {
                Text(stringResource(R.string.unsigned_dialog_cancel))
            }
        }
    )
}
