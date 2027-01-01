package com.example.ui

import android.app.Application
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.example.data.RenderStreamInfo
import com.example.data.RenderMediaItem
import com.example.data.RenderSection
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.PlaylistItem
import com.example.data.toRenderMediaItem
import com.example.data.PlaylistRepository
import com.example.data.SubscriptionManager
import com.example.data.SupabaseAdminAuthRepository
import com.example.data.FootballMatch
import com.example.data.MatchService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class IPTVViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = PlaylistRepository(db.playlistDao())
    val subscriptionManager = SubscriptionManager(application)
    private val adminAuthRepository = SupabaseAdminAuthRepository(application)
    private val supabaseLiveCatalogRepository = com.example.data.SupabaseLiveCatalogRepository()

    private val _supabaseLiveChannels = MutableStateFlow<List<PlaylistItem>>(emptyList())
    val supabaseLiveChannels: StateFlow<List<PlaylistItem>> = _supabaseLiveChannels.asStateFlow()

    private val _supabaseLiveGroups = MutableStateFlow<List<String>>(emptyList())
    val supabaseLiveGroups: StateFlow<List<String>> = _supabaseLiveGroups.asStateFlow()

    private val _isSupabaseLiveLoading = MutableStateFlow(false)
    val isSupabaseLiveLoading: StateFlow<Boolean> = _isSupabaseLiveLoading.asStateFlow()

    private val _supabaseLiveError = MutableStateFlow<String?>(null)
    val supabaseLiveError: StateFlow<String?> = _supabaseLiveError.asStateFlow()

    private val _isSyncingLiveCatalog = MutableStateFlow(false)
    val isSyncingLiveCatalog: StateFlow<Boolean> = _isSyncingLiveCatalog.asStateFlow()

    private val _liveCatalogSyncMessage = MutableStateFlow<String?>(null)
    val liveCatalogSyncMessage: StateFlow<String?> = _liveCatalogSyncMessage.asStateFlow()

    private val _isAdminAuthenticated = MutableStateFlow(false)
    val isAdminAuthenticated: StateFlow<Boolean> = _isAdminAuthenticated.asStateFlow()

    private val _adminRole = MutableStateFlow<String?>(null)
    val adminRole: StateFlow<String?> = _adminRole.asStateFlow()

    // UI States
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _syncStatus = MutableStateFlow("")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    private val _currentCategory = MutableStateFlow("LIVE")
    val currentCategory: StateFlow<String> = _currentCategory.asStateFlow()

    private val _currentGroup = MutableStateFlow<String?>(null)
    val currentGroup: StateFlow<String?> = _currentGroup.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _nowPlaying = MutableStateFlow<PlaylistItem?>(null)
    val nowPlaying: StateFlow<PlaylistItem?> = _nowPlaying.asStateFlow()
    private val _nowPlayingStreamLink = MutableStateFlow<com.sixtyfourtv.cloudstream.lab.LabStreamLink?>(null)
    val nowPlayingStreamLink: StateFlow<com.sixtyfourtv.cloudstream.lab.LabStreamLink?> = _nowPlayingStreamLink.asStateFlow()

    private val _nowPlayingStreamLinks = MutableStateFlow<List<com.sixtyfourtv.cloudstream.lab.LabStreamLink>>(emptyList())
    val nowPlayingStreamLinks: StateFlow<List<com.sixtyfourtv.cloudstream.lab.LabStreamLink>> = _nowPlayingStreamLinks.asStateFlow()
    private val _previewPlaying = MutableStateFlow<PlaylistItem?>(null)
    val previewPlaying: StateFlow<PlaylistItem?> = _previewPlaying.asStateFlow()
    private val _previewStreamLinks = MutableStateFlow<List<com.sixtyfourtv.cloudstream.lab.LabStreamLink>>(emptyList())
    val previewStreamLinks: StateFlow<List<com.sixtyfourtv.cloudstream.lab.LabStreamLink>> = _previewStreamLinks.asStateFlow()

    // Subscription reactive properties
    private val _username = MutableStateFlow(subscriptionManager.getUsername())
    val username: StateFlow<String> = _username.asStateFlow()

    private val _expirationDate = MutableStateFlow(subscriptionManager.getExpirationDate())
    val expirationDate: StateFlow<String> = _expirationDate.asStateFlow()

    private val _subscriptionPlan = MutableStateFlow(subscriptionManager.getSubscriptionPlan())
    val subscriptionPlan: StateFlow<String> = _subscriptionPlan.asStateFlow()

    private val _isLoggedIn = MutableStateFlow(subscriptionManager.isUserLoggedIn())
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _supabaseBucket = MutableStateFlow(subscriptionManager.getSupabaseBucket())
    val supabaseBucket: StateFlow<String> = _supabaseBucket.asStateFlow()

    private val _supabaseUrl = MutableStateFlow(subscriptionManager.getSupabaseUrl())
    val supabaseUrl: StateFlow<String> = _supabaseUrl.asStateFlow()

    private val _supabaseKey = MutableStateFlow(subscriptionManager.getSupabaseKey())
    val supabaseKey: StateFlow<String> = _supabaseKey.asStateFlow()

    private val _supabaseTable = MutableStateFlow(subscriptionManager.getSupabaseTable())
    val supabaseTable: StateFlow<String> = _supabaseTable.asStateFlow()

    private val _supabaseFilename = MutableStateFlow(subscriptionManager.getSupabaseFilename())
    val supabaseFilename: StateFlow<String> = _supabaseFilename.asStateFlow()

    private val _supabaseAdminToken = MutableStateFlow(subscriptionManager.getSupabaseAdminToken())
    val supabaseAdminToken: StateFlow<String> = _supabaseAdminToken.asStateFlow()

    private val _supabaseStorageFiles = MutableStateFlow<List<String>>(emptyList())
    val supabaseStorageFiles: StateFlow<List<String>> = _supabaseStorageFiles.asStateFlow()

    private val addonsRepository by lazy { com.example.data.AddonsRepository() }
    val pluginHost by lazy { com.example.plugins.PluginHostController(getApplication()) }
    private val _supabaseLiveAddonSections = MutableStateFlow<List<com.example.data.LiveAddonSection>>(emptyList())
    private val _supabaseMovieAddonSections = MutableStateFlow<List<com.example.data.LiveAddonSection>>(emptyList())
    private val _supabaseSeriesAddonSections = MutableStateFlow<List<com.example.data.LiveAddonSection>>(emptyList())

    val pluginRegistry: StateFlow<com.sixtyfourtv.cloudstream.runtime.PluginRegistrySnapshot>
        get() = pluginHost.registry
    val pluginRuntimeStates: StateFlow<Map<String, com.sixtyfourtv.cloudstream.runtime.PluginRuntimeState>>
        get() = pluginHost.runtimeStates

    private val _pluginBusy = MutableStateFlow(false)
    val pluginBusy: StateFlow<Boolean> = _pluginBusy.asStateFlow()

    private val _pluginStatusMessage = MutableStateFlow("")
    val pluginStatusMessage: StateFlow<String> = _pluginStatusMessage.asStateFlow()

    private val _isResolvingPluginLink = MutableStateFlow(false)
    val isResolvingPluginLink: StateFlow<Boolean> = _isResolvingPluginLink.asStateFlow()

    private val _pluginPlaybackError = MutableStateFlow<String?>(null)
    val pluginPlaybackError: StateFlow<String?> = _pluginPlaybackError.asStateFlow()

    val liveAddonSections: StateFlow<List<com.example.data.LiveAddonSection>> = combine(
        _supabaseLiveAddonSections,
        pluginHost.catalogVersion,
        pluginHost.registry
    ) { remote, _, _ ->
        val local = pluginHost.buildLiveSections()
        (local + remote).distinctBy { it.addon.slug.trim().lowercase().ifBlank { it.addon.id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val movieAddonSections: StateFlow<List<com.example.data.LiveAddonSection>> = combine(
        _supabaseMovieAddonSections,
        pluginHost.catalogVersion,
        pluginHost.registry
    ) { remote, _, _ ->
        val local = pluginHost.buildMediaSections(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE)
        (local + remote).distinctBy { it.addon.slug.trim().lowercase().ifBlank { it.addon.id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val seriesAddonSections: StateFlow<List<com.example.data.LiveAddonSection>> = combine(
        _supabaseSeriesAddonSections,
        pluginHost.catalogVersion,
        pluginHost.registry
    ) { remote, _, _ ->
        val local = pluginHost.buildMediaSections(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES)
        (local + remote).distinctBy { it.addon.slug.trim().lowercase().ifBlank { it.addon.id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pluginMovies: StateFlow<List<com.example.data.MediaModel>> = combine(
        pluginHost.catalogVersion,
        pluginHost.registry
    ) { _, _ ->
        pluginHost.buildMediaModels(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pluginSeries: StateFlow<List<com.example.data.MediaModel>> = combine(
        pluginHost.catalogVersion,
        pluginHost.registry
    ) { _, _ ->
        pluginHost.buildMediaModels(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val addonJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    // Central content coordinator: the manager-approved catalogs are loaded once here,
    // never as a side effect of entering a presentation screen.
    private val loadedAddonSections = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var selectedContentLoadJob: kotlinx.coroutines.Job? = null
    private var supabaseLiveCatalogLoadJob: kotlinx.coroutines.Job? = null

    private val _language = MutableStateFlow(subscriptionManager.getLanguage())
    val language: StateFlow<String> = _language.asStateFlow()

    private val _isUpdateRequired = MutableStateFlow(false)
    val isUpdateRequired: StateFlow<Boolean> = _isUpdateRequired.asStateFlow()

    private val _updateDownloadUrl = MutableStateFlow("https://github.com/hama-b2100")
    val updateDownloadUrl: StateFlow<String> = _updateDownloadUrl.asStateFlow()

    private val _updateMessage = MutableStateFlow("")
    val updateMessage: StateFlow<String> = _updateMessage.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _downloadStatusText = MutableStateFlow("")
    val downloadStatusText: StateFlow<String> = _downloadStatusText.asStateFlow()

    private val _downloadedBytesText = MutableStateFlow("")
    val downloadedBytesText: StateFlow<String> = _downloadedBytesText.asStateFlow()

    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError.asStateFlow()

    fun changeLanguage(lang: String) {
        subscriptionManager.saveLanguage(lang)
        _language.value = lang
    }

    // Security check flow
    private val _isSecurityThreatActive = MutableStateFlow(false)
    val isSecurityThreatActive: StateFlow<Boolean> = _isSecurityThreatActive.asStateFlow()

    // Loaded streams
    val favoriteItems: StateFlow<List<PlaylistItem>> = combine(
        repository.favoriteItems,
        _isSecurityThreatActive
    ) { items, threat ->
        if (threat) emptyList() else items
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlaylistItems: StateFlow<List<PlaylistItem>> = repository.allItems.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    // All available groups for current category
    val availableGroups: StateFlow<List<String>> = combine(
        _currentCategory.flatMapLatest { category -> repository.getGroupsByCategory(category) },
        _isSecurityThreatActive
    ) { groups, threat ->
        if (threat) emptyList() else groups
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Filtered play items based on active category, active group, and search query
    val pagedAndFilteredItems: StateFlow<List<PlaylistItem>> = combine(
        combine(
            _currentCategory,
            _currentGroup,
            _searchQuery
        ) { category, group, query ->
            Triple(category, group, query)
        }.flatMapLatest { (category, group, query) ->
            if (query.isNotEmpty()) {
                if (category == "DASHBOARD" || category == "ALL") {
                    repository.searchItems(query)
                } else if (category == "FAVORITES") {
                    repository.searchFavoriteItems(query)
                } else {
                    repository.searchItemsByCategory(category, query)
                }
            } else if (group != null) {
                repository.getItemsByCategoryAndGroup(category, group)
            } else {
                repository.getItemsByCategory(category)
            }
        },
        _isSecurityThreatActive
    ) { items, threat ->
        if (threat) emptyList() else items
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Category Counts for Dashboard Display
    val liveCount: StateFlow<Int> = combine(
        repository.getItemsByCategory("LIVE").map { it.size },
        _isSecurityThreatActive
    ) { count, threat ->
        if (threat) 0 else count
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        // Restore the encrypted Supabase administrator session and re-check its server-side role.
        viewModelScope.launch(Dispatchers.IO) {
            val restored = adminAuthRepository.restoreSession()
            if (restored != null) {
                _adminRole.value = restored.role
                _isAdminAuthenticated.value = true
                _username.value = restored.email.ifBlank { restored.role }
                _subscriptionPlan.value = "64 TV ${restored.role.uppercase()}"
                _expirationDate.value = "جلسة حساب الإدارة"
                _isLoggedIn.value = true
            }
        }

        // Monitor security threats periodically (60s interval on Dispatchers.Default to keep UI ultra-smooth)
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                val threat = com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())
                _isSecurityThreatActive.value = threat
                if (threat) {
                    try {
                        repository.clearPlaylist()
                    } catch (e: Exception) {
                        android.util.Log.w("IPTVViewModel", "Clear skipped: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(e.message.orEmpty())}")
                    }
                }
                kotlinx.coroutines.delay(60000)
            }
        }

        // Stagger initial catalog and update checks to ensure instant UI rendering on launch
        viewModelScope.launch(Dispatchers.IO) {
            // Initial security scan before starting network calls
            val isThreat = com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())
            if (isThreat) {
                _isSecurityThreatActive.value = true
                return@launch
            }

            // One-time cleanup of legacy Supabase LIVE channels from Room without touching movies/series/CS3 data
            purgeLegacySupabaseLiveChannelsIfNeeded()

            // Brief initial pause to let Compose draw the first frame cleanly, then sync CS3 plugins & updates
            kotlinx.coroutines.delay(250)
            loadSelectedContentOnce(forceRefresh = false)
            launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(1000)
                checkForUpdates()
            }
        }
    }

    fun checkSecurityThreatNow() {
        viewModelScope.launch(Dispatchers.Default) {
            val threat = com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())
            _isSecurityThreatActive.value = threat
        }
    }

    fun selectCategory(category: String) {
        _currentCategory.value = category
        _currentGroup.value = null // reset group selection
    }

    fun selectGroup(group: String?) {
        _currentGroup.value = group
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSearchActive(active: Boolean) {
        _isSearchActive.value = active
        if (!active) {
            _searchQuery.value = ""
        }
    }

    private fun cleanMovieTitle(title: String): String {
        var cleaned = title.lowercase()
        
        // Remove season and episode patterns (e.g. s01e02, s1 e2, ep12, s3, e5, - م1 ح1, etc.)
        cleaned = cleaned.replace(Regex(""" - م\d+ ح\d+"""), "")
        cleaned = cleaned.replace(Regex("""م\d+ ح\d+"""), "")
        cleaned = cleaned.replace(Regex("""s\d+\s*e\d+"""), "")
        cleaned = cleaned.replace(Regex("""(?:ep|e|episode|الحلقة|حلقة|season|s|الموسم|موسم)\s*\d+"""), "")
        
        // Remove quality and technical tags
        val tags = listOf(
            "1080p", "720p", "4k", "uhd", "fhd", "hd", "sd", "bluray", "webrip", "h264", "h265", "x264", "x265", "hevc",
            "dual audio", "multi", "dubbed", "dub", "subbed", "sub", "arabic", "translated", "مترجم", "مدبلج",
            "كامل", "full", "فيلم الحصري", "بجودة", "عالي", "الدقة",
            "osn", "netflix", "apple tv", "disney+", "amazon", "prime"
        )
        
        // Remove year pattern e.g. (2024) or [2023] or 2022
        cleaned = cleaned.replace(Regex("""\b(19|20)\d{2}\b"""), "")
        
        for (tag in tags) {
            cleaned = cleaned.replace(tag, " ", ignoreCase = true)
        }
        
        // Remove symbols, brackets and extra spaces while preserving ALL Arabic and Latin alphanumeric characters
        cleaned = cleaned.replace(Regex("""[^a-zA-Z0-9\u0600-\u06FF\s]"""), " ")
        cleaned = cleaned.replace(Regex("""\s+"""), " ").trim()
        
        return cleaned
    }

    private fun extractSeasonAndEpisode(title: String): Pair<Int, Int> {
        val lower = title.lowercase()
        
        // Pattern 1: s01e02 or S1E2 or s01 e02 etc.
        val sXeY = Regex("s(\\d+)\\s*e(\\d+)").find(lower)
        if (sXeY != null) {
            val s = sXeY.groupValues[1].toIntOrNull() ?: 1
            val e = sXeY.groupValues[2].toIntOrNull() ?: 1
            return Pair(s, e)
        }
        
        // Pattern 2: ep02 or ep 2 or e02 or e 2
        val epOnly = Regex("\\b(?:ep|e|episode|الحلقة|حلقة)\\s*(\\d+)\\b").find(lower)
        val e = epOnly?.groupValues[1]?.toIntOrNull() ?: 1
        
        // Extract season if any
        val seasonOnly = Regex("\\b(?:season|s|الموسم|موسم)\\s*(\\d+)\\b").find(lower)
        val s = seasonOnly?.groupValues[1]?.toIntOrNull() ?: 1
        
        return Pair(s, e)
    }

    fun setNowPlaying(item: PlaylistItem?) {
        _nowPlaying.value = item
        _nowPlayingStreamLink.value = null
        _nowPlayingStreamLinks.value = emptyList()
    }

    private fun setNowPlaying(item: PlaylistItem, streamLink: com.sixtyfourtv.cloudstream.lab.LabStreamLink) {
        setNowPlaying(item, listOf(streamLink))
    }

    private fun setNowPlaying(item: PlaylistItem, streamLinks: List<com.sixtyfourtv.cloudstream.lab.LabStreamLink>) {
        _nowPlaying.value = item
        _nowPlayingStreamLinks.value = streamLinks
        _nowPlayingStreamLink.value = streamLinks.firstOrNull()
    }

    fun toggleFavorite(item: PlaylistItem) {
        viewModelScope.launch {
            repository.toggleFavorite(item.id, !item.isFavorite)
        }
    }

    // Customer subscription login remains separate from administrator authentication.
    fun login(usernameInput: String, code: String): Boolean {
        val success = subscriptionManager.loginUser(usernameInput, code)
        if (success) {
            _isAdminAuthenticated.value = false
            _adminRole.value = null
            _username.value = subscriptionManager.getUsername()
            _expirationDate.value = subscriptionManager.getExpirationDate()
            _subscriptionPlan.value = subscriptionManager.getSubscriptionPlan()
            _isLoggedIn.value = true
        }
        return success
    }

    suspend fun loginAdmin(email: String, password: String): Result<SupabaseAdminAuthRepository.AdminSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = adminAuthRepository.signIn(email, password)
                _adminRole.value = session.role
                _isAdminAuthenticated.value = true
                _username.value = session.email.ifBlank { session.role }
                _subscriptionPlan.value = "64 TV ${session.role.uppercase()}"
                _expirationDate.value = "جلسة حساب الإدارة"
                _isLoggedIn.value = true
                session
            }
        }

    fun logout() {
        adminAuthRepository.clearSession()
        _isAdminAuthenticated.value = false
        _adminRole.value = null
        subscriptionManager.logout()
        _username.value = subscriptionManager.getUsername()
        _expirationDate.value = subscriptionManager.getExpirationDate()
        _subscriptionPlan.value = subscriptionManager.getSubscriptionPlan()
        _isLoggedIn.value = false
    }

    // Refresh M3U from settings config
    // Sync state with Supabase
    fun syncFavoritesWithSupabase() {
        viewModelScope.launch {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) {
                _syncStatus.value = "تم حظر العملية لحماية السيرفر ️"
                return@launch
            }
            val url = subscriptionManager.getSupabaseUrl()
            val key = subscriptionManager.getSupabaseKey()
            val uName = username.value

            if (url.isEmpty() || key.isEmpty()) {
                _syncStatus.value = "Configuration missing: Enter Supabase credentials."
                return@launch
            }

            _isLoading.value = true
            _syncStatus.value = "Uploading favorites to Supabase..."
            
            // Collect latest favorites list
            val currentFavs = favoriteItems.value
            val uploadResult = repository.syncFavoritesToSupabase(url, key, uName, currentFavs)
            
            if (uploadResult.isSuccess) {
                _syncStatus.value = "Favorites saved to Supabase database! Fetching cloud entries..."
                val downloadResult = repository.syncFavoritesFromSupabase(url, key, uName)
                if (downloadResult.isSuccess) {
                    _syncStatus.value = "Supabase bidirectional sync completed! Channels updated."
                } else {
                    _syncStatus.value = "Uploaded and synced. Cloud load warning: ${downloadResult.exceptionOrNull()?.message}"
                }
            } else {
                _syncStatus.value = "Sync Error: ${uploadResult.exceptionOrNull()?.message}"
            }
            _isLoading.value = false
        }
    }

    fun saveSupabaseConfig(url: String, key: String) {
        subscriptionManager.saveSupabaseSettings(url, key)
        _supabaseUrl.value = url
        _supabaseKey.value = key
    }

    fun saveSupabaseBucket(bucket: String) {
        subscriptionManager.saveSupabaseBucket(bucket)
        _supabaseBucket.value = bucket
    }

    fun saveSupabaseTable(table: String) {
        subscriptionManager.saveSupabaseTable(table)
        _supabaseTable.value = table
    }

    fun saveSupabaseAdminToken(token: String) {
        subscriptionManager.saveSupabaseAdminToken(token)
        _supabaseAdminToken.value = token
    }

    fun saveAllConfig(url: String, key: String, bucket: String, table: String, filename: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _syncStatus.value = "جاري حفظ الإعدادات وتحديث التهيئة..."
            
            subscriptionManager.saveSupabaseSettings(url.trim(), key.trim())
            subscriptionManager.saveSupabaseBucket(bucket.trim())
            subscriptionManager.saveSupabaseTable(table.trim())
            subscriptionManager.saveSupabaseFilename(filename.trim())
            
            _supabaseUrl.value = url.trim()
            _supabaseKey.value = key.trim()
            _supabaseBucket.value = bucket.trim()
            _supabaseTable.value = table.trim()
            _supabaseFilename.value = filename.trim()
            
            _syncStatus.value = "تم حفظ الإعدادات بنجاح! (قنوات البث المباشر تُدار الآن عبر إضافات CS3 فقط)"
            _isLoading.value = false
        }
    }

    fun resetToDemoCredentials() {
        viewModelScope.launch {
            _isLoading.value = true
            _syncStatus.value = "جاري إعادة تعيين البيانات التجريبية..."
            
            val dUrl = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL
            val dKey = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY
            val dBucket = "64 TV"
            val dTable = "servers"
            val dFilename = "text.txt"
            
            subscriptionManager.saveSupabaseSettings(dUrl, dKey)
            subscriptionManager.saveSupabaseBucket(dBucket)
            subscriptionManager.saveSupabaseTable(dTable)
            subscriptionManager.saveSupabaseFilename(dFilename)
            
            _supabaseUrl.value = dUrl
            _supabaseKey.value = dKey
            _supabaseBucket.value = dBucket
            _supabaseTable.value = dTable
            _supabaseFilename.value = dFilename
            
            _syncStatus.value = "تم إعادة ضبط إعدادات السحابة للتحديثات فقط. قنوات البث المباشر تعتمد على إضافات CS3."
            _isLoading.value = false
        }
    }

    fun fetchPlaylistsFromSupabaseStorage() {
        viewModelScope.launch {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) {
                _syncStatus.value = "تم حظر العملية لحماية السيرفر ️"
                return@launch
            }
            val url = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL
            val key = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY
            val bucket = _supabaseBucket.value

            if (url.isEmpty() || key.isEmpty()) {
                _syncStatus.value = "الرجاء كتابة تفاصيل الاتصال بـ Supabase أولاً"
                return@launch
            }

            _isLoading.value = true
            _syncStatus.value = "جاري قراءة ملفات M3U من وحدة التخزين (Storage)..."
            val result = repository.fetchM3uFilesFromSupabaseStorage(url, key, bucket)
            _isLoading.value = false

            if (result.isSuccess) {
                val files = result.getOrDefault(emptyList())
                _supabaseStorageFiles.value = files
                _syncStatus.value = "تم العثور على ${files.size} ملف (M3U) في الاستورج."
            } else {
                _supabaseStorageFiles.value = emptyList()
                _syncStatus.value = "فشل في قراءة ملفات الاستورج: ${result.exceptionOrNull()?.message}"
            }
        }
    }

    fun loadPlaylistFromSupabaseStorage(fileName: String) {
        viewModelScope.launch {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) {
                _syncStatus.value = "تم حظر العملية لحماية السيرفر ️"
                return@launch
            }
            val url = _supabaseUrl.value
            val key = _supabaseKey.value
            val bucket = _supabaseBucket.value

            if (url.isEmpty() || key.isEmpty()) {
                _syncStatus.value = "الرجاء ضبط إعدادات Supabase أولاً"
                return@launch
            }

            _isLoading.value = true
            _syncStatus.value = "جاري تحميل الملف $fileName وقراءة القنوات..."
            
            val contentResult = repository.downloadM3uFileFromSupabaseStorage(url, key, bucket, fileName)
            if (contentResult.isSuccess) {
                val content = contentResult.getOrNull() ?: ""
                val lowerFile = fileName.lowercase()
                val defaultCat = when {
                    lowerFile.contains("movie") || lowerFile.contains("film") || lowerFile.contains("vod") || lowerFile.contains("افلام") || lowerFile.contains("أفلام") -> "MOVIE"
                    lowerFile.contains("series") || lowerFile.contains("show") || lowerFile.contains("مسلسل") || lowerFile.contains("مسمسلات") || lowerFile.contains("مسلسلات") -> "SERIES"
                    else -> "LIVE"
                }
                val count = repository.parseAndInsertM3U(content, defaultCat)
                _syncStatus.value = "نجاح! تم جلب وتشغيل $count قناة من ملف الاستورج: $fileName"
                _currentGroup.value = null
            } else {
                _syncStatus.value = "فشل تحميل الملف: ${contentResult.exceptionOrNull()?.message}"
            }
            _isLoading.value = false
        }
    }

    private var playlistSyncJob: kotlinx.coroutines.Job? = null
    private var lastPlaylistSyncMs: Long = 0L

    private suspend fun purgeLegacySupabaseLiveChannelsIfNeeded() {
        val prefs = getApplication<Application>().getSharedPreferences("solo_iptv_prefs", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean("purged_legacy_supabase_live_v1", false)) return
        try {
            repository.clearLegacyNonPluginLiveItems()
            _supabaseLiveAddonSections.value = emptyList()
            prefs.edit().putBoolean("purged_legacy_supabase_live_v1", true).apply()
            android.util.Log.i("IPTVViewModel", "Purged legacy non-CS3 LIVE channel cache once.")
        } catch (e: Exception) {
            android.util.Log.w("IPTVViewModel", "Legacy LIVE cleanup skipped: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(e.message.orEmpty())}")
        }
    }

    /**
     * Live TV is powered exclusively by enabled CS3 plugins routed to LIVE (e.g. Oscar TV).
     * Never falls back to legacy Supabase channel lists.
     */
    fun refreshLivePlugins(force: Boolean = false): kotlinx.coroutines.Job {
        if (force) {
            playlistSyncJob?.cancel()
        } else {
            playlistSyncJob?.let { if (it.isActive) return it }
        }
        val job = viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val allEnabledPlugins = pluginHost.registry.value.plugins.filter { it.enabled }
                val enabledLivePlugins = allEnabledPlugins.filter {
                    it.allowsSection(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.LIVE)
                }
                if (allEnabledPlugins.isNotEmpty()) {
                    _syncStatus.value = if (enabledLivePlugins.isNotEmpty()) {
                        "جاري تحديث قنوات البث المباشر عبر إضافات CS3..."
                    } else {
                        "لا توجد إضافة بث مباشر (CS3) مفعّلة حالياً. تم بدء مزامنة إضافات الأفلام/المسلسلات."
                    }
                    pluginHost.syncEnabledPluginsAndAwait()
                    lastPlaylistSyncMs = System.currentTimeMillis()
                    if (enabledLivePlugins.isNotEmpty()) {
                        _syncStatus.value = ""
                    }
                } else {
                    _syncStatus.value = "لا توجد إضافة بث مباشر (CS3) مفعّلة حالياً. فعّل إضافة مثل Oscar TV من غرفة المدير."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val safe = com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(e.message ?: "خطأ غير معروف")
                _syncStatus.value = "تعذر تحديث إضافات البث المباشر: $safe"
            } finally {
                _isLoading.value = false
            }
        }
        playlistSyncJob = job
        return job
    }

    /**
     * Kept for source compatibility — redirects strictly to CS3 Live TV refresh.
     * Legacy Supabase Storage TXT/M3U Live TV channel loading has been permanently removed.
     */
    fun loadAllPlaylistsFromSupabaseStorage(forceRefresh: Boolean = false) {
        refreshLivePlugins(force = forceRefresh)
    }

    private fun sectionStateFlow(section: String): MutableStateFlow<List<com.example.data.LiveAddonSection>> {
        return when (section.trim().lowercase()) {
            "movies", "movie" -> _supabaseMovieAddonSections
            "series", "tv" -> _supabaseSeriesAddonSections
            else -> _supabaseLiveAddonSections
        }
    }

    fun adminAccessToken(): String? = adminAuthRepository.currentAccessToken()

    private val _isSavingLivePresentation = MutableStateFlow(false)
    val isSavingLivePresentation: StateFlow<Boolean> = _isSavingLivePresentation.asStateFlow()
    private val _livePresentationMessage = MutableStateFlow<String?>(null)
    val livePresentationMessage: StateFlow<String?> = _livePresentationMessage.asStateFlow()

    fun saveLiveChannelPresentation(groups: List<com.example.data.LivePresentationGroup>) {
        if (_isSavingLivePresentation.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSavingLivePresentation.value = true
            _livePresentationMessage.value = null
            try {
                val token = adminAuthRepository.currentAccessToken()
                    ?: throw IllegalStateException("جلسة المدير غير متاحة. أعد تسجيل الدخول.")
                val result = supabaseLiveCatalogRepository.saveLivePresentation(groups, token)
                result.onSuccess { saved ->
                    _livePresentationMessage.value =
                        "تم حفظ تنظيم " + saved.optInt("channels") + " قناة ضمن " + saved.optInt("groups") + " أقسام."
                    loadSupabaseLiveCatalog(forceRefresh = true).join()
                }.onFailure { error ->
                    _livePresentationMessage.value = error.message ?: "تعذر حفظ تنظيم القنوات."
                }
            } catch (error: Exception) {
                _livePresentationMessage.value = error.message ?: "تعذر حفظ تنظيم القنوات."
            } finally {
                _isSavingLivePresentation.value = false
            }
        }
    }

    fun loadSupabaseLiveCatalog(forceRefresh: Boolean = false): kotlinx.coroutines.Job {
        if (!forceRefresh) {
            supabaseLiveCatalogLoadJob?.let { if (it.isActive) return it }
        } else {
            supabaseLiveCatalogLoadJob?.cancel()
        }
        val job = viewModelScope.launch(Dispatchers.IO) {
            _isSupabaseLiveLoading.value = true
            _supabaseLiveError.value = null
            try {
                val result = supabaseLiveCatalogRepository.fetchCatalog()
                result.onSuccess { catalog ->
                    _supabaseLiveChannels.value = catalog.channels
                    _supabaseLiveGroups.value = catalog.groups
                    _syncStatus.value = "تم تحديث كتالوج Supabase: ${catalog.channels.size} قناة"
                }.onFailure { error ->
                    _supabaseLiveError.value = error.message ?: "تعذر تحميل كتالوج القنوات"
                    _syncStatus.value = _supabaseLiveError.value.orEmpty()
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                _supabaseLiveError.value = error.message ?: "تعذر تحميل كتالوج القنوات"
                _syncStatus.value = _supabaseLiveError.value.orEmpty()
            } finally {
                _isSupabaseLiveLoading.value = false
            }
        }
        supabaseLiveCatalogLoadJob = job
        return job
    }

    suspend fun resolveSupabaseLiveChannel(channel: PlaylistItem): Result<PlaylistItem> =
        withContext(Dispatchers.IO) {
            val token = adminAuthRepository.currentAccessToken()
                ?: return@withContext Result.failure(IllegalStateException("سجّل دخول المدير لتشغيل القنوات."))
            supabaseLiveCatalogRepository.resolveChannel(channel, pluginHost, token)
        }

    /**
     * Publishes loaded movie/series metadata from approved CS3 plugins to the shared
     * Supabase catalog so the Admin Room can grant individual titles to subscribers.
     * Only stable cs3:// references are sent; no resolved stream URLs or headers.
     */
    suspend fun syncInstalledMediaPluginsToSupabase(): Result<String> = withContext(Dispatchers.IO) {
        if (!_isAdminAuthenticated.value) {
            return@withContext Result.failure(IllegalStateException("سجّل دخول المدير قبل مزامنة المحتوى."))
        }
        val accessToken = adminAuthRepository.currentAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("جلسة المدير غير متاحة."))

        // Refresh enabled provider catalogs before taking a snapshot.
        loadSelectedContentOnce(forceRefresh = true).join()
        val movieSkipped = pluginHost.buildMediaCatalogSkippedItems(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE)
        val seriesSkipped = pluginHost.buildMediaCatalogSkippedItems(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES)
        val skippedDetails = (movieSkipped + seriesSkipped).toMutableList()

        val movies = pluginHost.buildMediaCatalogSyncItems(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.MOVIE)
        val series = pluginHost.buildMediaCatalogSyncItems(com.sixtyfourtv.cloudstream.runtime.PluginSectionKey.SERIES)
        if (movies.isEmpty() && series.isEmpty()) {
            val report = if (skippedDetails.isEmpty()) "" else
                "\nSKIPPED_ITEMS:\n" + skippedDetails.take(100).joinToString("\n")
            return@withContext Result.failure(
                IllegalStateException("لا توجد عناصر CS3 صالحة للمزامنة حالياً.$report")
            )
        }

        val repository = com.example.data.SupabaseMediaCatalogRepository()
        var saved = 0
        var skipped = 0
        for ((section, items) in listOf("movies" to movies, "series" to series)) {
            if (items.isEmpty()) continue
            val result = repository.syncRuntimeCatalog(section, items, accessToken)
                .getOrElse { return@withContext Result.failure(it) }
            saved += result.saved
            skipped += result.skipped
            skippedDetails += result.skippedDetails
        }

        val report = buildString {
            append("تمت مزامنة كتالوج CS3: $saved عنصر، وتم تخطي $skipped عنصر.")
            if (skippedDetails.isNotEmpty()) {
                append("\nSKIPPED_ITEMS:\n")
                append(skippedDetails.distinct().take(100).joinToString("\n"))
            }
        }
        Result.success(report)
    }

    /**
     * One action for the subscriber content picker: publish the selected Live, Movies,
     * and Series catalogs into the shared Supabase catalog, then let the picker reload.
     */
    suspend fun syncAllSubscriberCatalogsToSupabase(): Result<String> = withContext(Dispatchers.IO) {
        val messages = mutableListOf<String>()
        var successfulSections = 0

        val liveResult = syncInstalledLiveCatalogForSubscribers()
        liveResult.onSuccess {
            successfulSections++
            messages += "البث المباشر: $it"
        }.onFailure {
            messages += "البث المباشر: ${it.message ?: "لم تتم المزامنة"}"
        }

        val mediaResult = syncInstalledMediaPluginsToSupabase()
        mediaResult.onSuccess {
            successfulSections++
            messages += "الأفلام والمسلسلات: $it"
        }.onFailure {
            messages += "الأفلام والمسلسلات: ${it.message ?: "لم تتم المزامنة"}"
        }

        if (successfulSections == 0) {
            Result.failure(IllegalStateException(messages.joinToString("؛ ")))
        } else {
            Result.success(messages.joinToString("؛ "))
        }
    }

    private suspend fun syncInstalledLiveCatalogForSubscribers(): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!_isAdminAuthenticated.value) {
                throw IllegalStateException("سجّل دخول المدير قبل مزامنة القنوات.")
            }
            val accessToken = adminAuthRepository.currentAccessToken()
                ?: throw IllegalStateException("انتهت جلسة المدير. أعد تسجيل الدخول.")
            // Load every enabled CS3 provider and wait for its full paginated catalog
            // before reading the live sections. Previously this path read the runtime
            // snapshot immediately, so the first sync could see zero channels.
            refreshLivePlugins(force = true).join()
            val entries = pluginHost.buildLiveSections(includeDuplicateChannels = true).flatMap { section ->
                val loaded = section.state as? com.example.data.AddonChannelLoadState.Loaded
                    ?: return@flatMap emptyList()
                loaded.items.mapNotNull { channel ->
                    val ref = com.example.plugins.PluginHostController.decodeRef(channel.url)
                        ?: return@mapNotNull null
                    if (section.addon.sourceUrl.isBlank()) return@mapNotNull null
                    com.example.data.LiveCatalogIngestItem(
                        pluginId = ref.pluginId,
                        itemUrl = ref.targetUrl,
                        title = channel.title,
                        addonSourceUrl = section.addon.sourceUrl,
                        categoryName = channel.groupName,
                        logoUrl = channel.logoUrl
                    )
                }
            }.distinctBy { "${it.pluginId}|${it.itemUrl}" }
            if (entries.isEmpty()) {
                throw IllegalStateException("لم أجد قنوات بث محمّلة من إضافات معتمدة.")
            }
            val result = supabaseLiveCatalogRepository.ingestLiveCatalog(entries, accessToken)
                .getOrElse { throw it }
            val saved = result.optInt("saved_sources")
            val skipped = result.optInt("skipped_items")
            val channels = result.optInt("unique_channels")
            loadSupabaseLiveCatalog(forceRefresh = true).join()
            Result.success("تمت مزامنة $channels قناة و$saved مصدر؛ تم تخطي $skipped.")
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Publishes metadata from already-installed, enabled and loaded CS3 Live plugins.
     * The server stores only the plugin item reference; the plugin resolves its stream
     * locally when a viewer selects the channel.
     */
    fun syncInstalledLivePluginsToSupabase() {
        if (_isSyncingLiveCatalog.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncingLiveCatalog.value = true
            _liveCatalogSyncMessage.value = null
            try {
                if (!_isAdminAuthenticated.value) {
                    throw IllegalStateException("سجّل دخول المدير قبل مزامنة القنوات.")
                }
                val accessToken = adminAuthRepository.currentAccessToken()
                    ?: throw IllegalStateException("انتهت جلسة المدير. أعد تسجيل الدخول.")

                // The button can be used before the Live screen is opened. Perform a
                // complete CS3 discovery first, then export the loaded channel snapshot.
                refreshLivePlugins(force = true).join()
                val entries = pluginHost.buildLiveSections(includeDuplicateChannels = true).flatMap { section ->
                    val loaded = section.state as? com.example.data.AddonChannelLoadState.Loaded
                        ?: return@flatMap emptyList()
                    loaded.items.mapNotNull { channel ->
                        val ref = com.example.plugins.PluginHostController.decodeRef(channel.url)
                            ?: return@mapNotNull null
                        if (section.addon.sourceUrl.isBlank()) return@mapNotNull null
                        com.example.data.LiveCatalogIngestItem(
                            pluginId = ref.pluginId,
                            itemUrl = ref.targetUrl,
                            title = channel.title,
                            addonSourceUrl = section.addon.sourceUrl,
                            categoryName = channel.groupName,
                            logoUrl = channel.logoUrl
                        )
                    }
                }.distinctBy { "${it.pluginId}|${it.itemUrl}" }

                if (entries.isEmpty()) {
                    throw IllegalStateException(
                        "لم أجد قنوات جاهزة. تأكد من تثبيت إضافة بث مباشر معتمدة وانتظر اكتمال تحميلها."
                    )
                }
                val result = supabaseLiveCatalogRepository.ingestLiveCatalog(entries, accessToken)
                    .getOrElse { throw it }
                val saved = result.optInt("saved_sources")
                val skipped = result.optInt("skipped_items")
                val channels = result.optInt("unique_channels")
                _liveCatalogSyncMessage.value =
                    "تمت مزامنة $saved مصدرًا ضمن $channels قناة. العناصر المتجاوزة: $skipped."
                loadSupabaseLiveCatalog(forceRefresh = true)
            } catch (e: Exception) {
                _liveCatalogSyncMessage.value = e.message ?: "تعذرت مزامنة قنوات الإضافات."
            } finally {
                _isSyncingLiveCatalog.value = false
            }
        }
    }

    private fun prettyAddonTitle(addon: com.example.data.SupabaseAddon): String {
        return addon.groupTitle.ifBlank { addon.name }.trim().ifBlank { addon.slug }
    }

    /**
     * Single entry point for loading content approved/enabled by Admin Room.
     * Screens consume the resulting StateFlows and must not start network loading.
     */
    @Synchronized
    fun loadSelectedContentOnce(forceRefresh: Boolean = false): kotlinx.coroutines.Job {
        selectedContentLoadJob?.let { current ->
            if (current.isActive && !forceRefresh) return current
            if (forceRefresh) current.cancel()
        }
        val job = viewModelScope.launch(Dispatchers.IO) {
            refreshLivePlugins(force = forceRefresh).join()
            val sectionJobs = listOf("live_tv", "movies", "series").mapNotNull { section ->
                loadAddonsForSection(section, forceRefresh = forceRefresh)
            }
            sectionJobs.forEach { it.join() }
            loadSupabaseLiveCatalog(forceRefresh = forceRefresh).join()
        }
        selectedContentLoadJob = job
        return job
    }

    @Synchronized
    fun loadAddonsForSection(section: String, forceRefresh: Boolean = false): kotlinx.coroutines.Job? {
        val normalized = when (section.trim().lowercase()) {
            "movies", "movie" -> "movies"
            "series", "tv" -> "series"
            else -> "live_tv"
        }
        if (forceRefresh) {
            addonJobs[normalized]?.cancel()
            loadedAddonSections.remove(normalized)
        } else {
            if (normalized in loadedAddonSections) return null
            addonJobs[normalized]?.let { if (it.isActive) return it }
        }

        val targetFlow = sectionStateFlow(normalized)
        val job = viewModelScope.launch(Dispatchers.IO) {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) return@launch

            // The approved addon catalog always uses the dedicated 64TV-New project.
            val url = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL
            val key = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY

            val addonsResult = addonsRepository.fetchAddonsForSection(url, key, normalized)
            val activeAddons = addonsResult.getOrNull().orEmpty()
            if (addonsResult.isFailure) {
                android.util.Log.w("IPTVViewModel", "Failed loading approved addon metadata ($normalized): ${addonsResult.exceptionOrNull()?.message}")
                return@launch
            }

            val previousBySlug = targetFlow.value.associateBy { it.addon.slug.trim().lowercase() }

            // Publish initial Loading states ONLY for newly discovered addons without wiping valid cached Loaded items.
            if (activeAddons.isNotEmpty()) {
                targetFlow.value = activeAddons.map { addon ->
                    val slugKey = addon.slug.trim().lowercase()
                    val prev = previousBySlug[slugKey]
                    if (prev != null && prev.state is com.example.data.AddonChannelLoadState.Loaded &&
                        prev.state.items.isNotEmpty()
                    ) {
                        prev.copy(addon = addon, displayTitle = prettyAddonTitle(addon))
                    } else {
                        com.example.data.LiveAddonSection(
                            addon = addon,
                            displayTitle = prettyAddonTitle(addon),
                            state = com.example.data.AddonChannelLoadState.Loading
                        )
                    }
                }
            }

            // Invoke POST addon-extractor for this section (and merge with activeAddons while keeping valid cache on error)
            val extractedSections = addonsRepository.fetchExtractedSections(url, key, normalized, activeAddons)
            targetFlow.value = extractedSections
                .map { incoming ->
                    val prev = previousBySlug[incoming.addon.slug.trim().lowercase()]
                    if (incoming.state is com.example.data.AddonChannelLoadState.Error &&
                        prev?.state is com.example.data.AddonChannelLoadState.Loaded &&
                        prev.state.items.isNotEmpty()
                    ) {
                        prev
                    } else {
                        incoming
                    }
                }
                .distinctBy { it.addon.slug.trim().lowercase().ifBlank { it.addon.id } }
            if (targetFlow.value.none { it.state is com.example.data.AddonChannelLoadState.Error }) {
                loadedAddonSections.add(normalized)
            }
        }
        addonJobs[normalized] = job
        return job
    }

    fun retryAddonForSection(section: String, addonId: String) {
        if (pluginHost.registry.value.plugins.any { it.pluginId == addonId }) {
            pluginHost.retryPlugin(addonId)
            return
        }
        val normalized = when (section.trim().lowercase()) {
            "movies", "movie" -> "movies"
            "series", "tv" -> "series"
            else -> "live_tv"
        }
        val targetFlow = sectionStateFlow(normalized)
        val current = targetFlow.value.firstOrNull { it.addon.id == addonId } ?: return
        targetFlow.value = targetFlow.value.map {
            if (it.addon.id == addonId) it.copy(state = com.example.data.AddonChannelLoadState.Loading) else it
        }
        viewModelScope.launch(Dispatchers.IO) {
            // The approved addon catalog always uses the dedicated 64TV-New project.
            val url = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL
            val key = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY
            val updated = addonsRepository.retrySingleAddonSection(current.addon, url, key, normalized)
            targetFlow.value = targetFlow.value.map {
                if (it.addon.id == addonId) updated else it
            }
        }
    }

    fun loadLiveAddons(forceRefresh: Boolean = false) = refreshLivePlugins(force = forceRefresh)

    fun retryLiveAddon(addonId: String) = retryAddonForSection("live_tv", addonId)

    fun refreshAllActiveAddons() {
        viewModelScope.launch(Dispatchers.IO) {
            // First load enabled plugin runtimes and their catalogs; only then publish
            // the CS3 items to Supabase. The previous order tried to sync before the
            // plugins had loaded, which left content_items/content_addon_sources empty.
            loadSelectedContentOnce(forceRefresh = true).join()

            if (_isAdminAuthenticated.value) {
                val token = adminAuthRepository.currentAccessToken()
                if (!token.isNullOrBlank()) {
                    val mediaCatalog = com.example.data.SupabaseMediaCatalogRepository()
                    listOf("movies", "series").forEach { section ->
                        val result = mediaCatalog.syncApprovedCatalog(section, token)
                        result.onFailure { error ->
                            android.util.Log.w(
                                "IPTVViewModel",
                                "Approved media catalog sync failed for $section: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(error.message.orEmpty())}"
                            )
                        }
                    }
                    syncInstalledMediaPluginsToSupabase().onFailure { error ->
                        android.util.Log.w(
                            "IPTVViewModel",
                            "Loaded CS3 media catalog sync failed: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(error.message.orEmpty())}"
                        )
                    }
                }
            }
        }
    }

    fun clearPluginMessages() {
        _pluginStatusMessage.value = ""
        _pluginPlaybackError.value = null
    }

    fun importLocalCs3Plugin(uri: android.net.Uri) {
        viewModelScope.launch {
            _pluginBusy.value = true
            _pluginStatusMessage.value = "جاري فحص ملف CS3 ساكناً..."
            val res = pluginHost.importLocalCs3(uri)
            res.onSuccess { (record, report) ->
                _pluginStatusMessage.value = if (report.hasSignature) {
                    "تم استيراد الإضافة '${record.displayName}' (${report.manifestVersion}) بنجاح."
                } else {
                    "تم فحص '${record.displayName}' (SHA-256: ${report.sha256.take(12)}...). الإضافة غير موقّعة رقمياً — يلزم تأكيدك قبل التفعيل."
                }
            }.onFailure { err ->
                _pluginStatusMessage.value = "خطأ: ${err.message ?: "فشل استيراد ملف الإضافة"}"
            }
            _pluginBusy.value = false
        }
    }

    fun connectPluginUrl(url: String) {
        viewModelScope.launch {
            _pluginBusy.value = true
            _pluginStatusMessage.value = "جاري الاتصال بالرابط وتحليل البيانات..."
            val res = pluginHost.connectAndAddUrl(url)
            _pluginStatusMessage.value = res.getOrElse { "خطأ: ${it.message ?: "فشل الاتصال بالرابط"}" }
            _pluginBusy.value = false
        }
    }

    fun refreshPluginRepository(repoUrl: String) {
        viewModelScope.launch {
            _pluginBusy.value = true
            _pluginStatusMessage.value = "جاري تحديث المستودع..."
            val res = pluginHost.refreshRepository(repoUrl)
            _pluginStatusMessage.value = res.getOrElse { "خطأ: ${it.message ?: "فشل تحديث المستودع"}" }
            _pluginBusy.value = false
        }
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        viewModelScope.launch {
            _pluginBusy.value = true
            val res = pluginHost.setPluginEnabled(pluginId, enabled)
            _pluginStatusMessage.value = res.getOrElse { "تنبيه: ${it.message ?: "تعذر تغيير حالة الإضافة"}" }
            _pluginBusy.value = false
        }
    }

    fun approveUnsignedPlugin(pluginId: String, approved: Boolean) {
        viewModelScope.launch {
            _pluginBusy.value = true
            val res = pluginHost.approveUnsignedPlugin(pluginId, approved)
            _pluginStatusMessage.value = res.getOrElse { "خطأ: ${it.message ?: "تعذر حفظ الموافقة"}" }
            _pluginBusy.value = false
        }
    }

    fun updatePluginRouting(
        pluginId: String,
        sections: Set<com.sixtyfourtv.cloudstream.runtime.PluginSectionKey>,
        manual: Boolean = true
    ) {
        viewModelScope.launch {
            _pluginBusy.value = true
            val res = pluginHost.updatePluginRouting(pluginId, sections, manual)
            _pluginStatusMessage.value = res.getOrElse { "خطأ: ${it.message ?: "تعذر حفظ توزيع الإضافة"}" }
            _pluginBusy.value = false
        }
    }

    fun deletePlugin(pluginId: String) {
        viewModelScope.launch {
            _pluginBusy.value = true
            pluginHost.deletePlugin(pluginId)
            _pluginStatusMessage.value = "تم حذف الإضافة وتنظيف الكاش الخاص بها."
            _pluginBusy.value = false
        }
    }

    fun deletePluginRepository(repoUrl: String) {
        viewModelScope.launch {
            _pluginBusy.value = true
            pluginHost.deleteRepository(repoUrl, removeLinkedPlugins = true)
            _pluginStatusMessage.value = "تم حذف رابط المستودع والإضافات المرتبطة به."
            _pluginBusy.value = false
        }
    }

    /**
     * Resolves a `cs3://` item lazily via `load()` + `loadLinks()` and opens 64 TV's internal ExoPlayer.
     * Non-plugin URLs pass straight to [setNowPlaying].
     */
    private fun toLabStreamLinks(
        playback: com.sixtyfourtv.cloudstream.runtime.PluginPlaybackResult
    ): List<com.sixtyfourtv.cloudstream.lab.LabStreamLink> {
        val mapped = playback.servers.mapIndexed { index, server ->
            val format = when {
                server.isM3u8 -> com.sixtyfourtv.cloudstream.lab.StreamFormat.HLS
                server.isDash -> com.sixtyfourtv.cloudstream.lab.StreamFormat.DASH
                else -> com.sixtyfourtv.cloudstream.lab.StreamFormat.VIDEO
            }
            com.sixtyfourtv.cloudstream.lab.LabStreamLink(
                id = "${playback.pluginId}:${index}:${server.url.hashCode()}",
                label = server.source.ifBlank { playback.title },
                source = server.source.ifBlank { playback.pluginId },
                url = server.url,
                quality = server.quality,
                qualityLabel = server.qualityLabel.ifBlank { if (server.quality > 0) "${server.quality}p" else "Auto" },
                format = format,
                referer = server.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty(),
                headers = server.headers
            )
        }
        if (mapped.isNotEmpty()) return mapped
        val fallbackFormat = when {
            playback.isM3u8 -> com.sixtyfourtv.cloudstream.lab.StreamFormat.HLS
            playback.isDash -> com.sixtyfourtv.cloudstream.lab.StreamFormat.DASH
            else -> com.sixtyfourtv.cloudstream.lab.StreamFormat.VIDEO
        }
        return listOf(com.sixtyfourtv.cloudstream.lab.LabStreamLink(
            id = playback.pluginId + ":" + playback.primaryUrl.hashCode(),
            label = playback.title,
            source = playback.pluginId,
            url = playback.primaryUrl.ifBlank { playback.combinedStreamUrl.substringBefore('|') },
            quality = 0,
            qualityLabel = "Auto",
            format = fallbackFormat,
            referer = playback.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty(),
            headers = playback.headers
        ))
    }

    private suspend fun resolvePluginPlayback(
        item: PlaylistItem
    ): Result<Pair<PlaylistItem, List<com.sixtyfourtv.cloudstream.lab.LabStreamLink>>> = runCatching {
        if (item.url.startsWith("64tv://content/")) {
            val token = adminAuthRepository.currentAccessToken()
                ?: throw IllegalStateException("جلسة التشغيل غير متاحة. أعد تسجيل الدخول.")
            val (playable, streamLink) = com.example.data.SupabaseMediaCatalogRepository()
                .resolveContent(item, token, pluginHost).getOrThrow()
            return@runCatching playable to listOf(streamLink)
        }
        val decoded = com.example.plugins.PluginHostController.decodeRef(item.url)
            ?: throw IllegalArgumentException("مرجع الإضافة غير صالح")
        val playback = pluginHost.resolvePlayableLinks(
            pluginId = decoded.pluginId,
            targetUrl = decoded.targetUrl,
            isEpisodeData = decoded.isEpisodeData
        ).getOrThrow()
        val links = toLabStreamLinks(playback)
        val primary = links.firstOrNull() ?: throw IllegalStateException("لم تُرجع الإضافة روابط بث قابلة للتشغيل")
        item.copy(url = primary.url, title = item.title.ifBlank { playback.title }) to links
    }

    fun previewPluginItem(item: PlaylistItem) {
        viewModelScope.launch(Dispatchers.IO) {
            _isResolvingPluginLink.value = true
            _pluginPlaybackError.value = null
            try {
                val (playable, links) = resolvePluginPlayback(item).getOrThrow()
                _previewPlaying.value = playable
                _previewStreamLinks.value = links
            } catch (error: Exception) {
                _pluginPlaybackError.value =
                    "تعذر تجهيز معاينة البث: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(error.message.orEmpty())}"
            } finally {
                _isResolvingPluginLink.value = false
            }
        }
    }

    fun openPreviewInFullScreen(item: PlaylistItem) {
        val preview = _previewPlaying.value
        if (preview != null && preview.id == item.id && _previewStreamLinks.value.isNotEmpty()) {
            setNowPlaying(preview, _previewStreamLinks.value)
        } else {
            playPluginItem(item)
        }
    }

    fun playPluginItem(item: PlaylistItem) {
        if (!item.url.startsWith("64tv://content/") &&
            com.example.plugins.PluginHostController.decodeRef(item.url) == null
        ) {
            setNowPlaying(item)
            return
        }

        // Open the native player immediately with a silent black surface. The stream is
        // attached as soon as the plugin resolver returns its playable links.
        _pluginPlaybackError.value = null
        _isResolvingPluginLink.value = true
        setNowPlaying(item)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (playable, links) = resolvePluginPlayback(item).getOrThrow()
                if (_nowPlaying.value?.id == item.id) setNowPlaying(playable, links)
            } catch (error: Exception) {
                if (_nowPlaying.value?.id == item.id) setNowPlaying(null)
                _pluginPlaybackError.value =
                    "تعذر تشغيل هذا العمل: ${com.sixtyfourtv.cloudstream.runtime.PluginLogSanitizer.redact(error.message.orEmpty())}"
            } finally {
                _isResolvingPluginLink.value = false
            }
        }
    }

    suspend fun loadPluginSeriesDetails(
        refUrl: String
    ): Result<com.sixtyfourtv.cloudstream.runtime.PluginSeriesDetail> {
        val decoded = com.example.plugins.PluginHostController.decodeRef(refUrl)
            ?: return Result.failure(IllegalArgumentException("مرجع الإضافة غير صالح"))
        return pluginHost.resolveSeriesDetails(decoded.pluginId, decoded.targetUrl)
    }

    fun clearPluginPlaybackError() {
        _pluginPlaybackError.value = null
    }

    internal fun isJwtToken(value: String): Boolean {
        val clean = value.trim()
        return clean.startsWith("eyJ") && clean.count { it == '.' } == 2
    }

    /**
     * Connects directly to Supabase REST and storage endpoints to see if a newer version of the APK
     * is available, and displays a non-bypassable overlay prompt if so.
     */
    fun checkForUpdates() {
        viewModelScope.launch(Dispatchers.IO) {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) {
                return@launch
            }
            val url = _supabaseUrl.value
            val key = _supabaseKey.value
            val bucket = _supabaseBucket.value
            val currentVersion = "1.0.0"

            if (url.isEmpty() || key.isEmpty()) return@launch

            // 1. Direct REST check under 'app_updates' table (highest priority)
            try {
                var restUrl = url.removeSuffix("/")
                if (!restUrl.contains("/rest/v1")) {
                    restUrl = "$restUrl/rest/v1"
                }

                val client = okhttp3.OkHttpClient.Builder()
                    .addInterceptor(com.example.util.SecurityInterceptor())
                    .build()
                val requestBuilder = okhttp3.Request.Builder()
                    .url("$restUrl/app_updates?select=*&order=id.desc&limit=1")
                    .get()
                    .header("apikey", key)
                if (isJwtToken(key)) {
                    requestBuilder.header("Authorization", "Bearer $key")
                }
                val request = requestBuilder.build()

                var foundInAppUpdates = false

                withContext(Dispatchers.IO) {
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyContent = response.body?.string() ?: "[]"
                            val array = org.json.JSONArray(bodyContent)
                            if (array.length() > 0) {
                                val obj = array.getJSONObject(0)
                                val latestVersionCode = obj.optLong("latest_version_code", 0L)
                                val downloadUrl = obj.optString("update_url", "")
                                
                                val currentVersionCode = com.example.BuildConfig.VERSION_CODE
                                if (latestVersionCode > currentVersionCode) {
                                    _updateDownloadUrl.value = downloadUrl
                                    _updateMessage.value = if (_language.value == "ar") {
                                        "يتوفر تحديث جديد إجباري للتطبيق (الإصدار: $latestVersionCode). يرجى التحديث الآن لتجنب انقطاع الخدمة والتمكن من مشاهدة القنوات."
                                    } else {
                                        "A mandatory new update is available (Version: $latestVersionCode). Please install the latest version to watch channels without interruption."
                                    }
                                    _isUpdateRequired.value = true
                                    foundInAppUpdates = true
                                } else {
                                    foundInAppUpdates = true // Found but no update needed
                                }
                            }
                        }
                    }
                }
                if (foundInAppUpdates) return@launch
            } catch (e: Exception) {
                android.util.Log.d("IPTVViewModel", "Database table 'app_updates' check bypassed: ${e.message}")
            }

            // 2. A. Check for update.json file in storage bucket
            try {
                val updateFileResult = repository.downloadM3uFileFromSupabaseStorage(url, key, bucket, "update.json")
                if (updateFileResult.isSuccess) {
                    val content = updateFileResult.getOrNull() ?: ""
                    val json = org.json.JSONObject(content)
                    val requiredVersion = json.optString("required_version", "1.0.0")
                    val downloadUrl = json.optString("download_url", "https://github.com/hama-b2100")
                    val messageAr = json.optString("message_ar", "يتوفر تحديث جديد إجباري للتطبيق. يرجى التحديث الآن لتتمكن من تشغيل القنوات والاستمرارية.")
                    val messageEn = json.optString("message_en", "A mandatory new update is available. Please update now to watch channels.")
                    
                    if (isVersionNewer(requiredVersion, currentVersion)) {
                        _updateDownloadUrl.value = downloadUrl
                        _updateMessage.value = if (_language.value == "ar") messageAr else messageEn
                        _isUpdateRequired.value = true
                        return@launch
                    }
                }
            } catch (e: Exception) {
                android.util.Log.d("IPTVViewModel", "Bucket update check bypassed: ${e.message}")
            }

            // 3. B. Direct REST fallback check under 'updates' or 'settings' tables
            try {
                var restUrl = url.removeSuffix("/")
                if (!restUrl.contains("/rest/v1")) {
                    restUrl = "$restUrl/rest/v1"
                }

                val client = okhttp3.OkHttpClient.Builder()
                    .addInterceptor(com.example.util.SecurityInterceptor())
                    .build()
                val requestBuilder = okhttp3.Request.Builder()
                    .url("$restUrl/updates")
                    .get()
                    .header("apikey", key)
                if (isJwtToken(key)) {
                    requestBuilder.header("Authorization", "Bearer $key")
                }
                val request = requestBuilder.build()

                withContext(Dispatchers.IO) {
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyContent = response.body?.string() ?: "[]"
                            val array = org.json.JSONArray(bodyContent)
                            if (array.length() > 0) {
                                val obj = array.getJSONObject(0)
                                val requiredVersion = obj.optString("required_version", "1.0.0")
                                val downloadUrl = obj.optString("download_url", "https://github.com/hama-b2100")
                                val messageAr = obj.optString("message_ar", "يتوفر تحديث جديد إجبارى على السيرفر. يرجى تحميل النسخة الأحدث الآن.")
                                val messageEn = obj.optString("message_en", "A mandatory database update is available. Please install the latest APK version.")
                                
                                if (isVersionNewer(requiredVersion, currentVersion)) {
                                    _updateDownloadUrl.value = downloadUrl
                                    _updateMessage.value = if (_language.value == "ar") messageAr else messageEn
                                    _isUpdateRequired.value = true
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.d("IPTVViewModel", "Database table 'updates' check bypassed: ${e.message}")
            }
        }
    }

    fun saveAppUpdateToSupabase(versionCode: Long, url: String, adminToken: String? = null, callback: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val projectUrl = com.example.data.SupabaseAdminAuthRepository.PROJECT_URL
            val publishableKey = com.example.data.SupabaseAdminAuthRepository.PUBLISHABLE_KEY
            val bearerToken = adminToken?.trim().orEmpty()
            val cleanUpdateUrl = url.trim()

            if (bearerToken.isBlank()) {
                callback(false, "سجّل الدخول بحساب المدير قبل نشر التحديث.")
                return@launch
            }
            if (versionCode < 1L || !cleanUpdateUrl.startsWith("https://", ignoreCase = true)) {
                callback(false, "رقم الإصدار أو رابط APK غير صالح. يجب أن يبدأ الرابط بـ HTTPS.")
                return@launch
            }

            val payload = org.json.JSONObject()
                .put("latest_version_code", versionCode)
                .put("update_url", cleanUpdateUrl)
            val client = okhttp3.OkHttpClient.Builder()
                .addInterceptor(com.example.util.SecurityInterceptor())
                .build()
            val request = okhttp3.Request.Builder()
                .url("${projectUrl.removeSuffix("/")}/rest/v1/app_updates")
                .post(
                    payload.toString().toRequestBody(
                        "application/json; charset=utf-8".toMediaType()
                    )
                )
                .header("apikey", publishableKey)
                .header("Authorization", "Bearer $bearerToken")
                .header("Content-Type", "application/json")
                .build()

            withContext(Dispatchers.IO) {
                try {
                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string().orEmpty()
                        withContext(Dispatchers.Main) {
                            if (response.isSuccessful) {
                                callback(true, "تم نشر تحديث التطبيق وتسجيل العملية في سجل الإدارة.")
                            } else {
                                val message = when (response.code) {
                                    401 -> "انتهت جلسة المدير. سجّل الدخول مجدداً."
                                    403 -> "الحساب لا يملك صلاحية نشر تحديث التطبيق."
                                    429 -> "تم تجاوز حد النشر. انتظر دقيقة ثم أعد المحاولة."
                                    else -> "تعذّر نشر التحديث (HTTP ${response.code})."
                                }
                                android.util.Log.w("IPTVViewModel", "App update publish rejected: HTTP ${response.code}, bodyLength=${body.length}")
                                callback(false, message)
                            }
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        callback(false, "تعذّر الاتصال بخدمة نشر التحديث.")
                    }
                }
            }
        }
    }

    fun publishForcedUpdate(versionCode: Long, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        _updateDownloadUrl.value = cleanUrl
        _updateMessage.value = if (_language.value == "ar") {
            "يتوفر تحديث جديد إجباري للتطبيق (الإصدار: $versionCode). اضغط على تحديث الآن لتحميل النسخة الجديدة وتثبيتها مباشرة من داخل التطبيق."
        } else {
            "A mandatory new update is available (Version: $versionCode). Tap Update Now to download and install directly inside the app."
        }
        _downloadError.value = null
        _downloadProgress.value = 0f
        _downloadedBytesText.value = ""
        _downloadStatusText.value = ""
        _isUpdateRequired.value = versionCode > com.example.BuildConfig.VERSION_CODE
    }

    fun downloadAndInstallApk(apkUrl: String) {
        if (_isDownloadingUpdate.value) return
        viewModelScope.launch {
            _isDownloadingUpdate.value = true
            _downloadProgress.value = 0f
            _downloadedBytesText.value = ""
            _downloadStatusText.value = if (_language.value == "ar") {
                "جاري تجهيز رابط التحميل..."
            } else {
                "Preparing download link..."
            }
            _downloadError.value = null

            withContext(Dispatchers.IO) {
                try {
                    val client = okhttp3.OkHttpClient.Builder()
                        .followRedirects(true)
                        .followSslRedirects(true)
                        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
                        .build()

                    var targetUrl = com.example.util.ApkUpdateResolver.resolveDirectApkUrl(client, apkUrl.trim())
                    if (targetUrl.isEmpty() || !targetUrl.startsWith("http")) {
                        _downloadError.value = "رابط التحديث غير صالح."
                        _isDownloadingUpdate.value = false
                        return@withContext
                    }

                    val cacheDir = getApplication<Application>().cacheDir
                    val apkFile = java.io.File(cacheDir, "update.apk")
                    if (apkFile.exists()) {
                        apkFile.delete()
                    }

                    var redirectsLeft = 3
                    var downloadedOk = false
                    while (redirectsLeft > 0 && !downloadedOk) {
                        redirectsLeft--
                        _downloadStatusText.value = if (_language.value == "ar") {
                            "جاري تحميل التحديث..."
                        } else {
                            "Downloading update..."
                        }

                        val request = okhttp3.Request.Builder()
                            .url(targetUrl)
                            .header("User-Agent", com.example.util.ApkUpdateResolver.BROWSER_USER_AGENT)
                            .get()
                            .build()

                        client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                _downloadError.value = "فشل تحميل التحديث من الرابط (رمز ${response.code})."
                                _isDownloadingUpdate.value = false
                                return@withContext
                            }

                            val contentType = response.header("Content-Type").orEmpty().lowercase()
                            val body = response.body
                            if (body == null) {
                                _downloadError.value = "ملف التحديث فارغ أو غير متاح."
                                _isDownloadingUpdate.value = false
                                return@withContext
                            }

                            // If server returned an HTML landing page (e.g. MediaFire/Drive/file host), extract direct APK link
                            if (contentType.contains("text/html")) {
                                val html = body.string()
                                val extracted = com.example.util.ApkUpdateResolver.extractDirectUrlFromHtml(
                                    html = html,
                                    sourceUrl = response.request.url.toString()
                                )
                                if (!extracted.isNullOrBlank() && extracted != targetUrl) {
                                    targetUrl = extracted
                                    return@use
                                }
                                _downloadError.value = "الرابط يشير إلى صفحة ويب وليس ملف APK مباشر. يمكنك التنزيل عبر المتصفح."
                                _isDownloadingUpdate.value = false
                                return@withContext
                            }

                            val contentLength = body.contentLength()
                            body.byteStream().use { inputStream ->
                                java.io.FileOutputStream(apkFile).use { outputStream ->
                                    val buffer = ByteArray(16384)
                                    var bytesRead: Int
                                    var totalBytesRead = 0L

                                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                                        outputStream.write(buffer, 0, bytesRead)
                                        totalBytesRead += bytesRead
                                        val downloadedMb = totalBytesRead / (1024f * 1024f)
                                        if (contentLength > 0) {
                                            val ratio = (totalBytesRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                            val totalMb = contentLength / (1024f * 1024f)
                                            _downloadProgress.value = ratio
                                            _downloadedBytesText.value = String.format(java.util.Locale.US, "%.1f / %.1f MB", downloadedMb, totalMb)
                                        } else {
                                            _downloadedBytesText.value = String.format(java.util.Locale.US, "%.1f MB", downloadedMb)
                                        }
                                    }
                                    outputStream.flush()
                                }
                            }

                            if (!com.example.util.ApkUpdateResolver.isValidApkArchive(apkFile)) {
                                if (apkFile.exists()) apkFile.delete()
                                _downloadError.value = "الملف الذي تم تنزيله ليس ملف APK صالحاً. تأكد من صحة رابط التحميل."
                                _isDownloadingUpdate.value = false
                                return@withContext
                            }

                            _downloadProgress.value = 1f
                            _downloadStatusText.value = if (_language.value == "ar") {
                                "اكتمل التحميل 100% — جاري فتح التثبيت..."
                            } else {
                                "Download complete 100% — Opening installer..."
                            }
                            downloadedOk = true
                        }
                    }

                    if (downloadedOk) {
                        withContext(Dispatchers.Main) {
                            _isDownloadingUpdate.value = false
                            triggerApkInstallation(apkFile)
                        }
                    } else if (_downloadError.value == null) {
                        _downloadError.value = "تعذر استخراج رابط التحميل المباشر من هذا الموقع."
                        _isDownloadingUpdate.value = false
                    }
                } catch (e: Exception) {
                    _downloadError.value = "حدث خطأ أثناء تحميل التحديث: ${e.message}"
                    _isDownloadingUpdate.value = false
                }
            }
        }
    }

    private fun triggerApkInstallation(file: java.io.File) {
        val context = getApplication<Application>()
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                _downloadError.value = "يرجى السماح للتطبيق بتثبيت التحديثات من الإعدادات ثم الضغط على تحديث الآن مرة أخرى."
                val settingsIntent = android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                return
            }

            val apkUri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            _downloadError.value = "فشل فتح شاشة التثبيت التلقائي: ${e.message}"
            android.util.Log.e("IPTVViewModel", "Installation trigger failed", e)
        }
    }

    private fun isVersionNewer(reqVer: String, currVer: String): Boolean {
        try {
            val reqParts = reqVer.split(".").map { it.toIntOrNull() ?: 0 }
            val currParts = currVer.split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(reqParts.size, currParts.size)
            for (i in 0 until maxLen) {
                val reqPart = reqParts.getOrNull(i) ?: 0
                val currPart = currParts.getOrNull(i) ?: 0
                if (reqPart > currPart) return true
                if (reqPart < currPart) return false
            }
        } catch (e: Exception) {
            return reqVer != currVer
        }
        return false
    }

    // Football Matches Live Engine states
    private val _todayMatches = MutableStateFlow<List<FootballMatch>>(emptyList())
    val todayMatches: StateFlow<List<FootballMatch>> = _todayMatches.asStateFlow()

    private val _isMatchesLoading = MutableStateFlow(false)
    val isMatchesLoading: StateFlow<Boolean> = _isMatchesLoading.asStateFlow()

    private val _matchPrediction = MutableStateFlow<com.example.data.MatchPrediction?>(null)
    val matchPrediction: StateFlow<com.example.data.MatchPrediction?> = _matchPrediction.asStateFlow()

    private val _isPredictionLoading = MutableStateFlow(false)
    val isPredictionLoading: StateFlow<Boolean> = _isPredictionLoading.asStateFlow()

    private var liveTimerJob: kotlinx.coroutines.Job? = null

    init {
        startLiveMatchesTimer()
    }

    private fun startLiveMatchesTimer() {
        liveTimerJob?.cancel()
        liveTimerJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                kotlinx.coroutines.delay(120000) // Periodic update of live matches from API (every 2 minutes)
                withContext(Dispatchers.Main) {
                    loadTodayMatches(forceRefresh = true)
                }
            }
        }
    }

    fun loadMatchPrediction(homeTeam: String, awayTeam: String, leagueName: String) {
        viewModelScope.launch {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) {
                return@launch
            }
            _isPredictionLoading.value = true
            _matchPrediction.value = null
            withContext(Dispatchers.IO) {
                try {
                    val prediction = MatchService.fetchRealMatchPrediction(homeTeam, awayTeam, leagueName)
                    _matchPrediction.value = prediction
                } catch (e: Exception) {
                    android.util.Log.e("IPTVViewModel", "Error loading match prediction: ${e.message}", e)
                    _matchPrediction.value = null
                }
            }
            _isPredictionLoading.value = false
        }
    }

    fun loadTodayMatches(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            if (com.example.util.SecurityUtils.isSecurityThreatDetected(getApplication())) {
                return@launch
            }
            _isMatchesLoading.value = true
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            val currentDate = sdf.format(java.util.Date())

            withContext(Dispatchers.IO) {
                try {
                    // Clear matches of other days to save local database footprint
                    db.footballMatchDao().deleteOldMatches(currentDate)

                    var dbMatches = db.footballMatchDao().getMatchesByDate(currentDate)

                    if (dbMatches.isEmpty() || forceRefresh) {
                        val online = MatchService.fetchRealTodayMatches(currentDate)
                        if (online.isNotEmpty()) {
                            db.footballMatchDao().clearAllMatches()
                            db.footballMatchDao().insertAll(online)
                            dbMatches = online
                        }
                    }

                    _todayMatches.value = dbMatches
                } catch (e: Exception) {
                    android.util.Log.e("IPTVViewModel", "Error loading matches: ${e.message}", e)
                    _todayMatches.value = emptyList()
                }
            }
            _isMatchesLoading.value = false
        }
    }
}
