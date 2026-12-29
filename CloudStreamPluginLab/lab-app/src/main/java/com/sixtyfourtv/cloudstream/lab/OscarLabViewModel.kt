package com.sixtyfourtv.cloudstream.lab

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OscarLabViewModel(application: Application) : AndroidViewModel(application) {

    private val session = OscarLabSession()
    private val _uiState = MutableStateFlow(OscarLabUiState())
    val uiState: StateFlow<OscarLabUiState> = _uiState.asStateFlow()

    private var pendingBytes: ByteArray? = null
    private var lastProbedErrorLinkId: String? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun appendLog(level: LabLogLevel, rawMessage: String) {
        val entry = LabLogEntry(
            timestamp = timeFormat.format(Date()),
            level = level,
            message = LabLogSanitizer.redact(rawMessage)
        )
        _uiState.update { state ->
            state.copy(logs = (state.logs + entry).takeLast(250))
        }
    }

    fun onFilePicked(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                appendLog(LabLogLevel.INFO, "جارٍ قراءة الملف المختار من الهاتف...")
                val (fileName, bytes) = withContext(Dispatchers.IO) {
                    val name = resolveDisplayName(uri) ?: uri.lastPathSegment ?: "OscarTv.cs3"
                    val data = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    name to data
                }
                if (bytes == null || bytes.isEmpty()) {
                    appendLog(LabLogLevel.ERROR, "تعذّر قراءة الملف أو الملف فارغ.")
                    _uiState.update { it.copy(statusMessage = "تعذّر قراءة الملف المختار.") }
                    return@launch
                }

                session.unload(::appendLog)
                pendingBytes = bytes
                val info = withContext(Dispatchers.IO) { session.inspectArchive(fileName, bytes) }

                val hashNote = if (info.matchesKnownHash) "يطابق SHA-256 المرجعي" else "بصمة SHA-256 مختلفة عن المرجع"
                val sigNote = if (info.hasSignature) "موقّع" else "غير موقّع"
                appendLog(
                    if (info.hasValidDex && info.oscarAbiReady) LabLogLevel.SUCCESS else LabLogLevel.WARN,
                    "تم فحص '$fileName' (${info.fileSizeBytes}B) — ${info.name ?: "?"} v${info.version ?: "?"} | $sigNote | $hashNote"
                )
                if (info.missingAbiSymbols.isNotEmpty()) {
                    appendLog(LabLogLevel.ERROR, "نواقص ABI: ${info.missingAbiSymbols.joinToString()}")
                }
                if (info.settingsUiMissingSymbols.isNotEmpty()) {
                    appendLog(
                        LabLogLevel.WARN,
                        "عناصر إعدادات UI فقط (لا تمنع استخراج القنوات): ${info.settingsUiMissingSymbols.joinToString()}"
                    )
                }

                _uiState.update {
                    OscarLabUiState(
                        phase = PluginLoadPhase.FILE_INSPECTED,
                        statusMessage = if (info.oscarAbiReady && info.hasValidDex) {
                            "تم فحص الملف بنجاح — اضغط «تحميل الإضافة»."
                        } else {
                            "الملف غير صالح أو توجد نواقص ABI — راجع سجل التشخيص."
                        },
                        pluginInfo = info,
                        hasPendingBytes = true,
                        logs = it.logs
                    )
                }
            } catch (t: Throwable) {
                val msg = LabLogSanitizer.redact("${t::class.java.simpleName}: ${t.message}")
                appendLog(LabLogLevel.ERROR, "خطأ عند قراءة الملف: $msg")
                _uiState.update { it.copy(statusMessage = "خطأ في قراءة الملف: $msg") }
            }
        }
    }

    fun onRequestLoadPlugin() {
        val info = _uiState.value.pluginInfo ?: return
        if (pendingBytes == null) {
            appendLog(LabLogLevel.WARN, "لا يوجد ملف محمّل في الذاكرة. اختر الملف مجدداً.")
            return
        }
        if (!info.hasSignature) {
            _uiState.update { it.copy(showUnsignedConfirmDialog = true) }
        } else {
            executeLoad(userConfirmedUnsigned = false)
        }
    }

    fun onDismissUnsignedDialog() {
        _uiState.update { it.copy(showUnsignedConfirmDialog = false) }
        appendLog(LabLogLevel.INFO, "تم إلغاء تحميل الإضافة غير الموقّعة.")
    }

    fun onConfirmUnsignedLoad() {
        _uiState.update { it.copy(showUnsignedConfirmDialog = false) }
        appendLog(LabLogLevel.WARN, "أكد المستخدم تشغيل الإضافة غير الموقّعة داخل وضع المختبر المعزول.")
        executeLoad(userConfirmedUnsigned = true)
    }

    private fun executeLoad(userConfirmedUnsigned: Boolean) {
        val bytes = pendingBytes ?: return
        val info = _uiState.value.pluginInfo ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = PluginLoadPhase.LOADING,
                    statusMessage = "جارٍ تحميل DEX وتنفيذ Plugin.load..."
                )
            }
            val result = session.loadPlugin(
                context = getApplication(),
                cs3Bytes = bytes,
                info = info,
                userConfirmedUnsigned = userConfirmedUnsigned,
                onLog = ::appendLog
            )
            if (result.success) {
                _uiState.update { state ->
                    state.copy(
                        phase = PluginLoadPhase.LOADED,
                        statusMessage = "تم تحميل الإضافة وتسجيل '${result.registeredApiName}'.",
                        pluginInfo = state.pluginInfo?.copy(
                            registeredApiName = result.registeredApiName,
                            supportedTypes = result.supportedTypes,
                            mainPageCount = result.mainPageCount
                        )
                    )
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        phase = PluginLoadPhase.FAILED,
                        statusMessage = result.error ?: "فشل تحميل الإضافة."
                    )
                }
            }
        }
    }

    fun onUnloadPlugin() {
        session.unload(::appendLog)
        _uiState.update { state ->
            state.copy(
                phase = if (pendingBytes != null) PluginLoadPhase.FILE_INSPECTED else PluginLoadPhase.NO_FILE,
                statusMessage = "تم تفريغ الإضافة.",
                pluginInfo = state.pluginInfo?.copy(
                    registeredApiName = null,
                    supportedTypes = emptySet(),
                    mainPageCount = 0
                ),
                categories = emptyList(),
                selectedCategoryIndex = 0,
                visibleItemsLimit = DEFAULT_VISIBLE_ITEMS_LIMIT,
                selectedChannel = null,
                availableEpisodes = emptyList(),
                selectedEpisode = null,
                extractedLinks = emptyList(),
                playerState = PlayerState()
            )
        }
    }

    fun onExtractCategories() {
        if (!session.isLoaded) {
            appendLog(LabLogLevel.WARN, "حمّل الإضافة أولاً قبل استخراج التصنيفات.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtractingCategories = true,
                    statusMessage = "جارٍ استخراج جميع الصفحات والتصنيفات..."
                )
            }
            val result = session.extractCategories(::appendLog)
            _uiState.update { state ->
                state.copy(
                    isExtractingCategories = false,
                    categories = result.categories,
                    selectedCategoryIndex = 0,
                    visibleItemsLimit = DEFAULT_VISIBLE_ITEMS_LIMIT,
                    selectedChannel = null,
                    availableEpisodes = emptyList(),
                    selectedEpisode = null,
                    extractedLinks = emptyList(),
                    statusMessage = if (result.categories.isNotEmpty()) {
                        "تم استخراج ${result.categories.size} تصنيف (${result.categories.sumOf { it.items.size }} عنصر فريد عبر ${result.pagesFetched} صفحة)."
                    } else {
                        result.errors.firstOrNull() ?: "لم يتم استخراج أي تصنيفات."
                    }
                )
            }
        }
    }

    fun onSelectCategory(index: Int) {
        _uiState.update { state ->
            state.copy(
                selectedCategoryIndex = index.coerceIn(0, (state.categories.size - 1).coerceAtLeast(0)),
                visibleItemsLimit = DEFAULT_VISIBLE_ITEMS_LIMIT
            )
        }
    }

    fun onShowMoreItems() {
        _uiState.update { state ->
            val total = state.selectedCategory?.items?.size ?: return@update state
            val nextLimit = (state.visibleItemsLimit + DEFAULT_VISIBLE_ITEMS_LIMIT).coerceAtMost(total)
            state.copy(visibleItemsLimit = nextLimit)
        }
    }

    fun onShowAllItems() {
        _uiState.update { state ->
            val total = state.selectedCategory?.items?.size ?: return@update state
            state.copy(visibleItemsLimit = total.coerceAtLeast(DEFAULT_VISIBLE_ITEMS_LIMIT))
        }
    }

    fun onSelectChannel(channel: LabChannelItem) {
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                availableEpisodes = emptyList(),
                selectedEpisode = null,
                extractedLinks = emptyList()
            )
        }
        appendLog(LabLogLevel.INFO, "تم اختيار: ${channel.name} [${channel.typeName}]")
    }

    fun onPlaySelectedChannel() {
        val channel = _uiState.value.selectedChannel ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtractingLinks = true,
                    extractedLinks = emptyList(),
                    availableEpisodes = emptyList(),
                    selectedEpisode = null,
                    playerState = PlayerState(
                        phase = PlaybackPhase.EXTRACTING,
                        activeChannelName = channel.name
                    )
                )
            }

            val res = session.extractLinksForChannel(channel, ::appendLog)
            val firstLink = res.links.firstOrNull()
            if (firstLink == null) {
                val err = res.error ?: "لم تُعد الإضافة أي رابط بث لهذه القناة."
                _uiState.update {
                    it.copy(
                        isExtractingLinks = false,
                        availableEpisodes = res.episodes,
                        selectedEpisode = res.episodes.firstOrNull(),
                        playerState = PlayerState(
                            phase = PlaybackPhase.ERROR,
                            activeChannelName = channel.name,
                            errorMessage = err
                        )
                    )
                }
                return@launch
            }

            lastProbedErrorLinkId = null
            _uiState.update {
                it.copy(
                    isExtractingLinks = false,
                    availableEpisodes = res.episodes,
                    selectedEpisode = res.episodes.firstOrNull(),
                    extractedLinks = res.links,
                    playerState = PlayerState(
                        phase = PlaybackPhase.BUFFERING,
                        activeChannelName = channel.name,
                        activeLink = firstLink
                    )
                )
            }
            // Disabled automatic HTTP probe during startup to avoid racing ExoPlayer / consuming one-time tokens.
        }
    }

    fun onSelectEpisode(episode: LabEpisodeItem) {
        val channelName = _uiState.value.selectedChannel?.name ?: episode.name
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedEpisode = episode,
                    isExtractingLinks = true,
                    extractedLinks = emptyList(),
                    playerState = PlayerState(
                        phase = PlaybackPhase.EXTRACTING,
                        activeChannelName = "$channelName — ${episode.name}"
                    )
                )
            }
            val res = session.extractLinksForEpisode(episode, ::appendLog)
            val firstLink = res.links.firstOrNull()
            if (firstLink == null) {
                val err = res.error ?: "لا توجد روابط بث لهذه الحلقة."
                _uiState.update {
                    it.copy(
                        isExtractingLinks = false,
                        playerState = PlayerState(
                            phase = PlaybackPhase.ERROR,
                            activeChannelName = "$channelName — ${episode.name}",
                            errorMessage = err
                        )
                    )
                }
                return@launch
            }
            lastProbedErrorLinkId = null
            _uiState.update {
                it.copy(
                    isExtractingLinks = false,
                    extractedLinks = res.links,
                    playerState = PlayerState(
                        phase = PlaybackPhase.BUFFERING,
                        activeChannelName = "$channelName — ${episode.name}",
                        activeLink = firstLink
                    )
                )
            }
            // Disabled automatic HTTP probe during startup to avoid racing ExoPlayer / consuming one-time tokens.
        }
    }

    fun onSelectStreamLink(link: LabStreamLink) {
        lastProbedErrorLinkId = null
        appendLog(LabLogLevel.INFO, "تم اختيار السيرفر: ${link.label}")
        _uiState.update { state ->
            state.copy(
                playerState = state.playerState.copy(
                    phase = PlaybackPhase.BUFFERING,
                    activeLink = link,
                    errorMessage = null,
                    httpProbeSummary = null
                )
            )
        }
        // Disabled automatic HTTP probe during startup to avoid racing ExoPlayer / consuming one-time tokens.
    }

    private fun probeLinkInBackground(link: LabStreamLink) {
        viewModelScope.launch(Dispatchers.IO) {
            val probe = LabPluginRunner.probeStreamReachability(link.url, link.headers)
            val headerKeys = link.headers.keys.joinToString().ifBlank { "none" }
            val summary = "فحص HTTP (بعد الخطأ): ${probe.note} | contentType=${probe.contentType ?: "-"} | format=${probe.playlistFormat ?: "-"} | headerKeys=[$headerKeys]"
            appendLog(
                if (probe.reachable) LabLogLevel.INFO else LabLogLevel.WARN,
                "$summary (فحص HTTP لا يُغني عن التشغيل الفعلي في ExoPlayer)"
            )
            _uiState.update { state ->
                if (state.playerState.activeLink?.id == link.id) {
                    state.copy(playerState = state.playerState.copy(httpProbeSummary = summary))
                } else {
                    state
                }
            }
        }
    }

    fun onPlayerStateChanged(phase: PlaybackPhase, errorMessage: String?) {
        _uiState.update { state ->
            state.copy(
                playerState = state.playerState.copy(
                    phase = phase,
                    errorMessage = errorMessage
                )
            )
        }
        when (phase) {
            PlaybackPhase.PLAYING -> {
                lastProbedErrorLinkId = null
                appendLog(LabLogLevel.SUCCESS, "ExoPlayer: بدء تشغيل الفيديو فعلياً.")
            }
            PlaybackPhase.ERROR -> {
                if (!errorMessage.isNullOrBlank()) {
                    appendLog(LabLogLevel.ERROR, "ExoPlayer: $errorMessage")
                }
                val failedLink = _uiState.value.playerState.activeLink
                if (failedLink != null && lastProbedErrorLinkId != failedLink.id) {
                    lastProbedErrorLinkId = failedLink.id
                    probeLinkInBackground(failedLink)
                }
            }
            else -> Unit
        }
    }

    fun onStopPlayer() {
        lastProbedErrorLinkId = null
        _uiState.update { it.copy(playerState = PlayerState()) }
        appendLog(LabLogLevel.INFO, "تم إيقاف المشغل.")
    }

    fun onClearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun exportLogsText(): String {
        return _uiState.value.logs.joinToString("\n") {
            "[${it.timestamp}] [${it.level.name}] ${it.message}"
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            getApplication<Application>().contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    override fun onCleared() {
        session.unload()
        pendingBytes = null
        super.onCleared()
    }
}
