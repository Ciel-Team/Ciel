@file:androidx.media3.common.util.UnstableApi

package app.ciel.haze.ui

import app.ciel.haze.data.ai.AiMusic
import app.ciel.haze.data.ai.AiMusicStore
import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ciel.haze.R
import app.ciel.haze.auth.AuthStore
import app.ciel.haze.auth.SignedIn
import app.ciel.haze.auth.GoogleAccountSession
import app.ciel.haze.auth.YouTubeProfile
import app.ciel.haze.auth.profileId
import app.ciel.haze.auth.sessionId
import app.ciel.haze.auth.adjacentProfile
import app.ciel.haze.data.ContentCountries
import app.ciel.haze.data.AppUpdateChecker
import app.ciel.haze.data.webdav.WebDavConfig
import app.ciel.haze.data.webdav.WebDavRepository
import app.ciel.haze.data.smb.SmbConfig
import app.ciel.haze.data.LocalMediaRepository
import app.ciel.haze.data.LikeState
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.YouTubeSearch
import app.ciel.haze.data.PersonalFeed
import app.ciel.haze.data.TopPicks
import app.ciel.haze.data.AppleArtistPhotos
import app.ciel.haze.data.model.ArtistRef
import app.ciel.haze.data.model.TopPick
import app.ciel.haze.data.stats.ListeningStats
import app.ciel.haze.data.stats.ReplayPeriod
import app.ciel.haze.data.stats.TasteProfile
import android.util.Log
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException
import app.ciel.haze.data.model.SPOTIFY_PENDING_PREFIX
import app.ciel.haze.data.spotify.SPOTIFY_PAGE_PREFIX
import app.ciel.haze.data.model.isMatchPending
import app.ciel.haze.data.spotify.SpotifyMatches
import app.ciel.haze.data.spotify.SpotifyLibrary
import app.ciel.haze.data.spotify.SpotifyTrack
import app.ciel.haze.data.lyrics.EmbeddedLyrics
import app.ciel.haze.data.lyrics.LyricLine
import app.ciel.haze.data.lyrics.LyricsRepository
import app.ciel.haze.data.lyrics.LyricsSource
import app.ciel.haze.data.account.SignInGate
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.ui.navigation.AppNavigator
import app.ciel.haze.data.innertube.Innertube
import app.ciel.haze.data.innertube.PlaybackTracker
import app.ciel.haze.data.innertube.StreamResolver
import app.ciel.haze.auth.CapturedSession
import app.ciel.haze.auth.WebSessionMode
import app.ciel.haze.auth.BrowserSession
import app.ciel.haze.data.model.Account
import app.ciel.haze.data.model.AccountChannel
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.DetailPage
import app.ciel.haze.data.model.HomeChip
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.withoutRepeatsOf
import app.ciel.haze.data.model.LibraryPage
import app.ciel.haze.data.model.LibraryState
import app.ciel.haze.data.model.LikeStatus
import app.ciel.haze.data.model.MoodGenre
import app.ciel.haze.data.model.MoodGenreSection
import app.ciel.haze.data.model.PlaylistPrivacy
import app.ciel.haze.data.model.SearchFilter
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.KeyedMix
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.SongMenu
import app.ciel.haze.data.model.SubscriptionState
import app.ciel.haze.data.model.UiState
import app.ciel.haze.data.model.UserPlaylist
import app.ciel.haze.data.model.SearchHistoryEntity
import app.ciel.haze.data.model.EntityType
import app.ciel.haze.data.settings.SearchHistory
import app.ciel.haze.download.Downloads
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.data.sources.SourceFeeds
import app.ciel.haze.data.sources.UnifiedFeed
import app.ciel.haze.data.sources.addon.AddonAuth
import app.ciel.haze.data.sources.SourceResolver
import app.ciel.haze.data.sources.TrackMatcher
import app.ciel.haze.playback.AudioCache
import app.ciel.haze.playback.BoundedContextRequests
import app.ciel.haze.playback.DirectSourceGate
import app.ciel.haze.playback.contextEntryKey
import app.ciel.haze.playback.StreamChoice
import app.ciel.haze.ui.screens.CACHE_FOLDER_BROWSE_ID
import app.ciel.haze.data.LocalGroup
import app.ciel.haze.data.LocalGroups
import app.ciel.haze.data.GuestLibrary
import app.ciel.haze.data.OfflinePlaylists
import app.ciel.haze.data.PlaylistLook
import app.ciel.haze.data.PlaylistLooks
import app.ciel.haze.data.spotify.LocalPlaylistStore
import app.ciel.haze.ui.components.PlaylistEdit
import app.ciel.haze.data.matchesSearch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class SearchSource { YOUTUBE, LIBRARY, ADDONS, VIDEO }

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val authStore = AuthStore(app)

    private val _signedIn = SignedIn.state(app)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    private val _home = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    // _home stays YouTube-only (Top Picks and paging read it); what Home shows also mixes in the addons' rows.
    val home: StateFlow<UiState<List<HomeShelf>>> =
        combine(_home, SourceFeeds.feeds, SourceRegistry.configs) { youtube, feeds, configs -> withAddonShelves(youtube, feeds.home, configs) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, _home.value)
            .withoutAi { it.mapData(AiMusic::visibleShelves) }

    private fun withAddonShelves(
        youtube: UiState<List<HomeShelf>>,
        rows: List<SourceFeeds.Row>,
        configs: List<app.ciel.haze.data.sources.SourceConfig>,
    ): UiState<List<HomeShelf>> {
        val enabled = configs.filter { it.enabled }.mapTo(HashSet()) { it.id }
        val res = getApplication<Application>().resources
        val extras = rows.mapNotNull { row ->
            row.songs.filter { SourceRegistry.parseTrackKey(it.videoId)?.first in enabled }
                .map { ShelfItem(it.title, it.artist, it.thumbnailUrl, it.videoId, null) }
                .takeIf { it.isNotEmpty() }
                ?.let { HomeShelf(if (row.title in SourceFeeds.FALLBACK_ARTISTS) row.title else res.getString(R.string.home_more_from, row.title), it) }
        }
        return when (youtube) {
            is UiState.Success -> UiState.Success(UnifiedFeed.merge(youtube.data, extras))
            is UiState.Error -> if (extras.isEmpty()) youtube else UiState.Success(UnifiedFeed.merge(emptyList(), extras))
            UiState.Loading -> youtube
        }
    }

    private var homeContinuation: String? = null

    private val homeSeenTitles = mutableSetOf<String>()

    private val _homeChips = MutableStateFlow<List<HomeChip>>(emptyList())
    val homeChips: StateFlow<List<HomeChip>> = _homeChips.asStateFlow()

    private val _selectedHomeChip = MutableStateFlow<HomeChip?>(null)
    val selectedHomeChip: StateFlow<HomeChip?> = _selectedHomeChip.asStateFlow()

    private val _homeChipFeed = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val homeChipFeed: StateFlow<UiState<List<HomeShelf>>> = _homeChipFeed.withoutAi { it.mapData(AiMusic::visibleShelves) }
    private var homeChipContinuation: String? = null
    private val homeChipSeenTitles = mutableSetOf<String>()
    private val _homeChipLoadingMore = MutableStateFlow(false)
    val homeChipLoadingMore: StateFlow<Boolean> = _homeChipLoadingMore.asStateFlow()
    private var homeChipJob: Job? = null

    private val _homeLoadingMore = MutableStateFlow(false)

    private val _homePendingShelves = MutableStateFlow(0)

    val homeLoadingMore: StateFlow<Boolean> =
        combine(_homeLoadingMore, _homePendingShelves) { paging, pending -> paging || pending > 0 }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _homeRecentlyPlayedLoading = MutableStateFlow(false)
    val homeRecentlyPlayedLoading: StateFlow<Boolean> = _homeRecentlyPlayedLoading.asStateFlow()
    private val homeLoadGeneration = AtomicLong(0L)

    private val _topPicks = MutableStateFlow<List<TopPick>?>(null)
    val topPicks: StateFlow<List<TopPick>?> = _topPicks.asStateFlow()
    private val _topPicksLoading = MutableStateFlow(false)
    val topPicksLoading: StateFlow<Boolean> = _topPicksLoading.asStateFlow()
    private var topPicksJob: Job? = null

    private val _explore = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val explore: StateFlow<UiState<List<MoodGenreSection>>> = _explore.asStateFlow()

    private val _exploreReleases = MutableStateFlow<List<HomeShelf>>(emptyList())
    // Radios of the listener's seeds that Home has no room for, shown above Explore's chart shelves.
    private val _explorePersonal = MutableStateFlow<List<HomeShelf>>(emptyList())
    val exploreReleases: StateFlow<List<HomeShelf>> =
        combine(_explorePersonal, _exploreReleases, AiMusicStore.revision) { personal, releases, _ ->
            AiMusic.visibleShelves(personal + releases)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _recentStations = MutableStateFlow<List<ShelfItem>>(emptyList())
    val recentStations: StateFlow<List<ShelfItem>> = _recentStations.withoutAi { items -> items.filterNot(AiMusic::hides) }

    private val _mixes = MutableStateFlow<UiState<List<KeyedMix>>>(UiState.Loading)
    val mixes: StateFlow<UiState<List<KeyedMix>>> = _mixes.withoutAi { it.mapData { mixes -> mixes.filterNot { mix -> AiMusic.hides(mix.item) } } }

    private val _selectedMoodGenre = MutableStateFlow<MoodGenre?>(null)
    val selectedMoodGenre: StateFlow<MoodGenre?> = _selectedMoodGenre.asStateFlow()

    private val _moodGenreShelves = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val moodGenreShelves: StateFlow<UiState<List<HomeShelf>>> = _moodGenreShelves.withoutAi { it.mapData(AiMusic::visibleShelves) }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val results: StateFlow<UiState<List<SearchResult>>?> = _results.withoutAi { it?.mapData(AiMusic::visibleResults) }

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _searchLoadingMore = MutableStateFlow(false)
    val searchLoadingMore: StateFlow<Boolean> = _searchLoadingMore.asStateFlow()

    private val _searchScrollReset = MutableStateFlow(0)
    val searchScrollReset: StateFlow<Int> = _searchScrollReset.asStateFlow()

    private var searchSubmitted = false

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _typeaheadResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val typeaheadResults: StateFlow<List<SearchResult>> = _typeaheadResults.withoutAi(AiMusic::visibleResults)

    private val _searchSource = MutableStateFlow(SearchSource.YOUTUBE)
    val searchSource: StateFlow<SearchSource> = _searchSource.asStateFlow()

    private val _addonResults = MutableStateFlow<UiState<List<Song>>?>(null)
    val addonResults: StateFlow<UiState<List<Song>>?> = _addonResults.withoutAi { it?.mapData(AiMusic::visible) }
    private var addonSearchJob: Job? = null
    private val _videoResults = MutableStateFlow<UiState<List<Song>>?>(null)
    private val _videoChannels = MutableStateFlow<List<YouTubeSearch.Channel>>(emptyList())
    val videoChannels: StateFlow<List<YouTubeSearch.Channel>> = _videoChannels.asStateFlow()
    private val _subscribedChannels = MutableStateFlow<Set<String>>(emptySet())
    val subscribedChannels: StateFlow<Set<String>> = _subscribedChannels.asStateFlow()

    /** Subscribe from the YouTube search row; flips at once and flips back if YouTube refuses. */
    fun toggleChannelSubscription(channelId: String, name: String = "", photo: String? = null) {
        if (!_signedIn.value) {
            GuestLibrary.toggleFollowed(ShelfItem(name, "", photo, videoId = null, browseId = channelId))
            return
        }
        val target = channelId !in _subscribedChannels.value
        _subscribedChannels.value = if (target) _subscribedChannels.value + channelId else _subscribedChannels.value - channelId
        viewModelScope.launch {
            if (YtMusicRepository.setSubscribed(channelId, target).isSuccess) {
                libraryStale = true
            } else {
                _subscribedChannels.value = if (target) _subscribedChannels.value - channelId else _subscribedChannels.value + channelId
            }
        }
    }
    val videoResults: StateFlow<UiState<List<Song>>?> = _videoResults.withoutAi { it?.mapData(AiMusic::visible) }
    private var videoSearchJob: Job? = null
    private var videoQuery: String? = null

    val addonSearchHistory: StateFlow<List<String>> = SearchHistory.addonRecent

    fun removeAddonSearch(query: String) = SearchHistory.removeAddonQuery(query)

    fun clearAddonSearchHistory() = SearchHistory.clearAddonQueries()

    private val _librarySongs = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)

    val libraryResults: StateFlow<UiState<List<Song>>?> = combine(_librarySongs, _query) { state, query ->
        val term = query.trim()
        when {
            term.isEmpty() -> null
            state is UiState.Success -> UiState.Success(state.data.filter { it.matchesSearch(term) })
            else -> state
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val searchRequests = MutableSharedFlow<SearchRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val suggestRequests = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val newestRequestId = AtomicLong(0L)

    private data class SearchCacheEntry(
        val rows: List<SearchResult>,
        val continuation: String?,
    )

    private data class SearchSession(
        val key: String,
        val requestId: Long,
        val filter: SearchFilter,
        val continuation: String?,
    )

    private val searchCache = LruCache<String, SearchCacheEntry>(SEARCH_CACHE_ENTRIES)
    private var searchSession: SearchSession? = null

    private val _lyrics = MutableStateFlow<List<LyricLine>?>(null)
    val lyrics: StateFlow<List<LyricLine>?> = _lyrics.asStateFlow()

    private val _lyricsSource = MutableStateFlow<LyricsSource?>(null)
    val lyricsSource: StateFlow<LyricsSource?> = _lyricsSource.asStateFlow()

    private val _lyricsChecked = MutableStateFlow(false)
    val lyricsChecked: StateFlow<Boolean> = _lyricsChecked.asStateFlow()

    private var lyricsJob: Job? = null
    private val manualLyricsJobs = mutableMapOf<LyricsSource, Job>()

    private val _lyricsProviderStates = MutableStateFlow(
        LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED },
    )
    val lyricsProviderStates: StateFlow<Map<LyricsSource, LyricsProviderState>> =
        _lyricsProviderStates.asStateFlow()

    private val lyricsProviderResults = ConcurrentHashMap<LyricsSource, LyricsRepository.Result>()

    private data class LyricsRequest(
        val videoId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val album: String?,
    )

    private var currentLyricsRequest: LyricsRequest? = null
    private var lyricsGeneration = 0L
    private var selectedLyricsSource: LyricsSource? = null

    private var lyricsFor: List<Any>? = null

    fun loadLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        localUri: String? = null,
    ) {
        val sources = if (AppSettings.syncedLyrics.value) {
            AppSettings.lyricsSources.value
        } else {
            emptySet()
        }
        val key = lyricsLookupKey(
            videoId, sources, AppSettings.lyricsSourceOrder.value, AppSettings.prioritizeSyllableSync.value,
        )
        if (lyricsFor == key) return
        if (localUri == null && durationMs <= 0L) return
        lyricsFor = key
        lyricsGeneration += 1
        val generation = lyricsGeneration
        currentLyricsRequest = LyricsRequest(videoId, title, artist, durationMs, album)
        selectedLyricsSource = null
        manualLyricsJobs.values.forEach(Job::cancel)
        manualLyricsJobs.clear()
        lyricsProviderResults.clear()
        _lyricsProviderStates.value =
            LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED }
        _lyrics.value = null
        _lyricsSource.value = null
        lyricsJob?.cancel()
        if (sources.isEmpty()) {
            _lyricsChecked.value = true
            return
        }
        _lyricsChecked.value = false
        lyricsJob = viewModelScope.launch {
            var embeddedPlain: List<LyricLine>? = null
            if (localUri != null) {
                EmbeddedLyrics.forUri(getApplication(), localUri)?.let { embedded ->
                    _lyrics.value = embedded
                    _lyricsSource.value = null
                    _lyricsChecked.value = true
                    if (EmbeddedLyrics.isSynced(embedded)) return@launch
                    embeddedPlain = embedded
                }
            }
            if (durationMs <= 0L) {
                lyricsFor = null
                return@launch
            }
            val found = LyricsRepository.lyrics(
                videoId, title, artist, durationMs, album, sources,
                AppSettings.lyricsSourceOrder.value, AppSettings.prioritizeSyllableSync.value,
                onSourceStarted = { source -> providerStarted(generation, source) },
                onSourceResult = { source, result ->
                    providerFinished(generation, source, result)
                },
                onSourceCancelled = { source -> providerCancelled(generation, source) },
            )
            val picked = selectedLyricsSource?.let(lyricsProviderResults::get)
            val selected = picked
                ?: found?.takeIf { embeddedPlain == null || EmbeddedLyrics.isSynced(it.lines) }
            if (selected == null && embeddedPlain != null) {
                _lyrics.value = embeddedPlain
                _lyricsSource.value = null
            } else {
                _lyrics.value = selected?.lines
                _lyricsSource.value = selected?.source
            }
            _lyricsChecked.value = true
        }
    }

    fun selectLyricsProvider(source: LyricsSource) {
        val request = currentLyricsRequest ?: return
        when (_lyricsProviderStates.value[source]) {
            LyricsProviderState.FOUND -> {
                selectedLyricsSource = source
                lyricsProviderResults[source]?.let(::showLyricsResult)
            }
            LyricsProviderState.FETCHING -> {
                selectedLyricsSource = source
            }
            LyricsProviderState.NOT_FETCHED, null -> {
                selectedLyricsSource = source
                fetchLyricsProvider(request, lyricsGeneration, source)
            }
            LyricsProviderState.NOT_FOUND -> Unit
        }
    }

    private fun fetchLyricsProvider(
        request: LyricsRequest,
        generation: Long,
        source: LyricsSource,
    ) {
        if (manualLyricsJobs[source]?.isActive == true) return
        manualLyricsJobs[source] = viewModelScope.launch {
            LyricsRepository.lyrics(
                videoId = request.videoId,
                title = request.title,
                artist = request.artist,
                durationMs = request.durationMs,
                album = request.album,
                sources = setOf(source),
                order = listOf(source),
                prioritizeSyllableSync = false,
                onSourceStarted = { provider -> providerStarted(generation, provider) },
                onSourceResult = { provider, result ->
                    providerFinished(generation, provider, result)
                },
                onSourceCancelled = { provider -> providerCancelled(generation, provider) },
            )
        }
    }

    private fun providerStarted(generation: Long, source: LyricsSource) {
        if (generation != lyricsGeneration) return
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FETCHING) }
    }

    private fun providerFinished(
        generation: Long,
        source: LyricsSource,
        result: LyricsRepository.Result?,
    ) {
        if (generation != lyricsGeneration) return
        if (result == null) {
            _lyricsProviderStates.update { it + (source to LyricsProviderState.NOT_FOUND) }
            return
        }
        lyricsProviderResults[source] = result
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FOUND) }
        if (selectedLyricsSource == source) showLyricsResult(result)
    }

    private fun providerCancelled(generation: Long, source: LyricsSource) {
        if (generation != lyricsGeneration) return
        _lyricsProviderStates.update { states ->
            if (states[source] == LyricsProviderState.FETCHING) {
                states + (source to LyricsProviderState.NOT_FETCHED)
            } else {
                states
            }
        }
        if (selectedLyricsSource == source) {
            currentLyricsRequest?.let { fetchLyricsProvider(it, generation, source) }
        }
    }

    private fun showLyricsResult(result: LyricsRepository.Result) {
        _lyrics.value = result.lines
        _lyricsSource.value = result.source
        _lyricsChecked.value = true
    }

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val _channels = MutableStateFlow<List<AccountChannel>>(emptyList())
    val channels: StateFlow<List<AccountChannel>> = _channels.asStateFlow()

    private val _channelsLoading = MutableStateFlow(false)

    private val _selectedChannelKey = MutableStateFlow(
        authStore.activeSession?.activeProfileId ?: authStore.channelPageId ?: authStore.channelDataSyncId,
    )

    private val _selectedChannelName = MutableStateFlow(
        authStore.activeSession?.profiles?.firstOrNull { it.profileId == authStore.activeProfileId }?.name
            ?: authStore.channelName,
    )
    val selectedChannelName: StateFlow<String?> = _selectedChannelName.asStateFlow()

    private val _googleAccounts = MutableStateFlow(authStore.sessions)
    val googleAccounts: StateFlow<List<GoogleAccountSession>> = _googleAccounts.asStateFlow()
    private val _activeAccountId = MutableStateFlow(authStore.activeSession?.accountId)
    val activeAccountId: StateFlow<String?> = _activeAccountId.asStateFlow()
    private val _activeProfileId = MutableStateFlow(authStore.activeProfileId)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _history = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)
    val history: StateFlow<UiState<List<Song>>> = _history.asStateFlow()

    private val _library = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    val library: StateFlow<UiState<LibraryPage>> = _library.asStateFlow()

    private data class ListenerSnapshot(
        val account: Account?, val library: UiState<LibraryPage>,
        val history: UiState<List<Song>>, val playlists: List<UserPlaylist>,
        val owned: Map<String, Boolean>,
    )
    private val listenerCache = mutableMapOf<String, ListenerSnapshot>()

    private val _accountSwitching = MutableStateFlow(false)

    private val _detailStack = MutableStateFlow<List<DetailPage>>(emptyList())
    val detailStack: StateFlow<List<DetailPage>> = _detailStack.asStateFlow()

    val navigator = AppNavigator(
        detailDepth = { _detailStack.value.size },
        popDetail = ::closeDetail,
        clearDetails = ::clearDetail,
    )

    private val fillInJobs = mutableMapOf<String, Job>()

    private val _releaseLibrary = MutableStateFlow<Map<String, LibraryState>>(emptyMap())

    val releaseLibrary: StateFlow<Map<String, LibraryState>> = _releaseLibrary.asStateFlow()

    fun loadReleaseLibrary(browseId: String) {
        if (browseId in _releaseLibrary.value) return
        if (!_signedIn.value) {
            _releaseLibrary.value += (browseId to LibraryState(browseId, GuestLibrary.isSaved(browseId)))
            return
        }
        viewModelScope.launch {
            YtMusicRepository.releaseLibraryState(browseId).getOrNull()?.let { state ->
                _releaseLibrary.value += (browseId to state)
            }
        }
    }

    fun toggleReleaseLibrary(browseId: String) {
        if (!_signedIn.value) {
            val card = _detailStack.value.asSequence()
                .flatMap { it.sections.asSequence() }
                .flatMap { it.items.asSequence() }
                .firstOrNull { it.browseId == browseId } ?: return
            val saved = GuestLibrary.toggleSaved(card)
            _releaseLibrary.value += (browseId to LibraryState(browseId, saved))
            return
        }
        viewModelScope.launch {
            val current = _releaseLibrary.value[browseId]
                ?: YtMusicRepository.releaseLibraryState(browseId).getOrNull()
                ?: return@launch
            val target = !current.saved
            _releaseLibrary.value += (browseId to current.copy(saved = target))
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                libraryStale = true
            } else {
                _releaseLibrary.value += (browseId to current)
            }
        }
    }


    val updateAvailable: StateFlow<AppUpdateChecker.UpdateInfo?> = AppUpdateChecker.available

    val likeStatuses: StateFlow<Map<String, LikeStatus>> =
        combine(_library, LikeState.overrides) { library, overrides ->
            val liked = (library as? UiState.Success)?.data?.likedSongs
                ?.associate { it.videoId to LikeStatus.LIKE }
                .orEmpty()
            liked + overrides
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun likeStatusOf(videoId: String): LikeStatus =
        likeStatuses.value[videoId] ?: LikeStatus.INDIFFERENT

    fun setLike(videoId: String, status: LikeStatus) {
        val previous = likeStatusOf(videoId)
        if (previous == status) return
        LikeState.set(videoId, status)
        app.ciel.haze.connect.LanConnect.announceLike(videoId, status)
        when (status) {
            LikeStatus.LIKE -> app.ciel.haze.ai.TasteFeedback.record(app.ciel.haze.ai.TasteFeedback.Kind.LIKE, videoId)
            LikeStatus.DISLIKE -> app.ciel.haze.ai.TasteFeedback.record(app.ciel.haze.ai.TasteFeedback.Kind.DISLIKE, videoId)
            else -> Unit
        }
        // Signed out, the rating stays on this phone (and in your taste); YouTube only hears of it when signed in.
        if (!_signedIn.value) return
        viewModelScope.launch {
            YtMusicRepository.rate(videoId, status).fold(
                onSuccess = {
                    libraryStale = true
                    if (status != LikeStatus.LIKE) dropFromLikedLists(videoId)
                    val unliked = previous == LikeStatus.LIKE &&
                        status == LikeStatus.INDIFFERENT
                    if (unliked) forgetFromLibrary(videoId)
                },
                onFailure = {
                    LikeState.set(videoId, previous)
                    if (status == LikeStatus.LIKE) dropFromLikedLists(videoId)
                },
            )
        }
    }

    private suspend fun forgetFromLibrary(videoId: String): Boolean {
        val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return false
        val token = menu.removeFromLibraryToken?.takeIf { menu.inLibrary } ?: return false
        if (YtMusicRepository.setLibraryStatus(token).isFailure) return false
        _songMenu.value = _songMenu.value?.copy(inLibrary = false)
        return true
    }

    private fun dropFromLikedLists(videoId: String) {
        val library = (_library.value as? UiState.Success)?.data
        if (library != null && library.likedSongs.any { it.videoId == videoId }) {
            _library.value = UiState.Success(
                library.copy(likedSongs = library.likedSongs.filterNot { it.videoId == videoId }),
            )
        }
        _detailStack.value = _detailStack.value.map { page ->
            val songs = (page.songs as? UiState.Success)?.data
            if (page.browseId != YtMusicRepository.LIKED_MUSIC || songs == null) {
                page
            } else {
                page.copy(songs = UiState.Success(songs.filterNot { it.videoId == videoId }))
            }
        }
    }

    fun toggleLike(song: Song) {
        if (song.localUri != null || !_signedIn.value) app.ciel.haze.data.OfflinePlaylists.toggleLike(song)
        else toggleLike(song.videoId)
    }

    fun toggleLike(videoId: String) = setLike(
        videoId,
        if (likeStatusOf(videoId) == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE,
    )

    fun toggleDislike(videoId: String): LikeStatus? {
        val previous = likeStatusOf(videoId)
        setLike(
            videoId,
            if (previous == LikeStatus.DISLIKE) {
                LikeStatus.INDIFFERENT
            } else {
                LikeStatus.DISLIKE
            },
        )
        return previous
    }

    fun toggleLibrary(browseId: String) {
        val page = _detailStack.value.firstOrNull { it.browseId == browseId } ?: return
        if (!_signedIn.value) {
            setSavedOnPage(browseId, GuestLibrary.toggleSaved(page.asCard()))
            return
        }
        val current = page.library ?: return
        val target = !current.saved
        setSavedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                libraryStale = true
            } else {
                setSavedOnPage(browseId, current.saved)
            }
        }
    }

    fun toggleSubscription(browseId: String) {
        val page = _detailStack.value.firstOrNull { it.browseId == browseId } ?: return
        if (!_signedIn.value) {
            setSubscribedOnPage(browseId, GuestLibrary.toggleFollowed(page.asCard()))
            return
        }
        val current = page.subscription ?: return
        val target = !current.subscribed
        setSubscribedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSubscribed(current.channelId, target).isSuccess) {
                libraryStale = true
            } else {
                setSubscribedOnPage(browseId, current.subscribed)
            }
        }
    }

    private fun DetailPage.asCard() = ShelfItem(
        title = title,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl,
        videoId = null,
        browseId = browseId,
    )

    private fun setSubscribedOnPage(browseId: String, subscribed: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val subscription = page.subscription
            if (page.browseId != browseId || subscription == null) {
                page
            } else {
                page.copy(subscription = subscription.copy(subscribed = subscribed))
            }
        }
    }

    private fun setSavedOnPage(browseId: String, saved: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val library = page.library
            if (page.browseId != browseId || library == null) {
                page
            } else {
                page.copy(library = library.copy(saved = saved))
            }
        }
    }

    private val _songMenu = MutableStateFlow<SongMenu?>(null)
    val songMenu: StateFlow<SongMenu?> = _songMenu.asStateFlow()

    private var songMenuJob: Job? = null

    private var likedSyncJob: Job? = null

    fun loadSongMenu(videoId: String?) {
        songMenuJob?.cancel()
        _songMenu.value = null
        if (videoId == null || !_signedIn.value) return
        songMenuJob = viewModelScope.launch {
            val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return@launch
            _songMenu.value = menu
            LikeState.rememberStated(videoId, menu.likeStatus)
        }
    }

    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _playlistsLoading = MutableStateFlow(false)
    val playlistsLoading: StateFlow<Boolean> = _playlistsLoading.asStateFlow()

    fun loadPlaylists() {
        if (!_signedIn.value || _playlistsLoading.value) return
        val identity = listenerKey()
        _playlistsLoading.value = true
        viewModelScope.launch {
            YtMusicRepository.userPlaylists().onSuccess { if (identity == listenerKey()) _playlists.value = it }
            if (identity == listenerKey()) _playlistsLoading.value = false
        }
    }

    private fun editPlaylistShelf(edit: (List<ShelfItem>) -> List<ShelfItem>) {
        val page = (_library.value as? UiState.Success)?.data ?: return
        val existing = page.shelves.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
        val items = edit(existing?.items.orEmpty())
        if (items == existing?.items) return
        val shelves = when {
            existing == null && items.isEmpty() -> return
            existing == null ->
                listOf(HomeShelf(YtMusicRepository.PLAYLISTS_SHELF, items)) + page.shelves
            items.isEmpty() -> page.shelves.filterNot { it === existing }
            else -> page.shelves.map { if (it === existing) existing.copy(items = items) else it }
        }
        _library.value = UiState.Success(page.copy(shelves = shelves))
    }

    private fun setPlaylistTitle(playlist: UserPlaylist, title: String) {
        _playlists.value = _playlists.value.map {
            if (it.playlistId == playlist.playlistId) it.copy(title = title) else it
        }
        editPlaylistShelf { items ->
            items.map { if (it.browseId == playlist.browseId) it.copy(title = title) else it }
        }
        _detailStack.value = _detailStack.value.map {
            if (it.browseId == playlist.browseId) it.copy(title = title) else it
        }
    }

    fun addToPlaylists(
        playlists: List<UserPlaylist>,
        song: Song,
        onResult: (added: Int, alreadyThere: Int, failed: Int) -> Unit = { _, _, _ -> },
    ) {
        if (!requireSignIn() || playlists.isEmpty()) return
        viewModelScope.launch {
            val outcomes = playlists.map { addOne(it, song) }
            onResult(
                outcomes.count { it == AddOutcome.ADDED },
                outcomes.count { it == AddOutcome.ALREADY_THERE },
                outcomes.count { it == AddOutcome.FAILED },
            )
        }
    }

    fun addSongsToPlaylists(
        playlists: List<UserPlaylist>,
        songs: List<Song>,
        onResult: (added: Int, alreadyThere: Int, failed: Int) -> Unit = { _, _, _ -> },
    ) {
        if (songs.isEmpty()) return onResult(0, 0, 0)
        if (!requireSignIn() || playlists.isEmpty()) return onResult(0, 0, songs.size)
        viewModelScope.launch {
            var addedCount = 0
            var alreadyThereCount = 0
            var failedCount = 0
            val uniqueSongs = songs.distinctBy { it.videoId }
            playlists.forEach { playlist ->
                val openSongs = (_detailStack.value.firstOrNull { it.browseId == playlist.browseId }
                    ?.songs as? UiState.Success)?.data
                val known = openSongs ?: YtMusicRepository.allSongs(playlist.browseId).getOrNull()
                val knownIds = known?.mapTo(HashSet()) { it.videoId }
                val missing = uniqueSongs.filterNot { it.videoId in knownIds.orEmpty() }
                alreadyThereCount += uniqueSongs.size - missing.size
                missing.chunked(50).forEach { chunk ->
                    YtMusicRepository.addToPlaylist(playlist.playlistId, chunk.map { it.videoId }).fold(
                        onSuccess = { returned ->
                            libraryStale = true
                            addedCount += chunk.size
                            chunk.forEach { song ->
                                appendToOpenPlaylist(playlist.browseId, song, returned[song.videoId])
                            }
                        },
                        onFailure = { failedCount += chunk.size },
                    )
                }
            }
            onResult(addedCount, alreadyThereCount, failedCount)
        }
    }

    private enum class AddOutcome { ADDED, ALREADY_THERE, FAILED }

    private suspend fun addOne(playlist: UserPlaylist, song: Song): AddOutcome {
        val openSongs = (_detailStack.value.firstOrNull { it.browseId == playlist.browseId }
            ?.songs as? UiState.Success)?.data
        val known = openSongs
            ?: YtMusicRepository.allSongs(playlist.browseId).getOrNull()
        if (known?.any { it.videoId == song.videoId } == true) return AddOutcome.ALREADY_THERE
        return YtMusicRepository.addToPlaylist(playlist.playlistId, listOf(song.videoId)).fold(
            onSuccess = { added ->
                libraryStale = true
                appendToOpenPlaylist(playlist.browseId, song, added[song.videoId])
                AddOutcome.ADDED
            },
            onFailure = { AddOutcome.FAILED },
        )
    }

    fun createPlaylist(title: String, privacy: PlaylistPrivacy, song: Song? = null) {
        if (!_signedIn.value) {
            OfflinePlaylists.create(title.trim().ifBlank { text(R.string.new_playlist) }, listOfNotNull(song))
            return
        }
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        viewModelScope.launch {
            YtMusicRepository.createPlaylist(
                title = name,
                privacy = privacy,
                videoIds = listOfNotNull(song?.videoId),
            ).fold(
                onSuccess = { playlistId ->
                    publishCreatedPlaylist(
                        playlistId = playlistId,
                        title = name,
                        subtitle = if (song != null) "1 song" else "",
                        thumbnailUrl = song?.thumbnailUrl,
                    )
                },
                onFailure = {},
            )
        }
    }

    fun createPlaylist(
        title: String,
        privacy: PlaylistPrivacy,
        songs: List<Song>,
        onResult: (added: Int, alreadyThere: Int, failed: Int) -> Unit,
    ) {
        if (songs.isEmpty()) {
            onResult(0, 0, 0)
            return
        }
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        if (!_signedIn.value) {
            OfflinePlaylists.create(name, songs)
            onResult(songs.distinctBy { it.videoId }.size, 0, 0)
            return
        }
        val uniqueSongs = songs.distinctBy { it.videoId }
        viewModelScope.launch {
            val initial = uniqueSongs.take(50)
            val playlistId = YtMusicRepository.createPlaylist(
                title = name,
                privacy = privacy,
                videoIds = initial.map { it.videoId },
            ).getOrNull()
            if (playlistId == null) {
                onResult(0, 0, songs.size)
                return@launch
            }
            val accepted = initial.mapTo(HashSet()) { it.videoId }
            uniqueSongs.drop(50).chunked(50).forEach { chunk ->
                if (YtMusicRepository.addToPlaylist(playlistId, chunk.map { it.videoId }).isSuccess) {
                    accepted.addAll(chunk.map { it.videoId })
                }
            }
            publishCreatedPlaylist(
                playlistId = playlistId,
                title = name,
                subtitle = getApplication<Application>().resources.getQuantityString(
                    R.plurals.song_count_plural, accepted.size, accepted.size,
                ),
                thumbnailUrl = uniqueSongs.firstOrNull { it.videoId in accepted }?.thumbnailUrl,
            )
            val counted = HashSet<String>()
            var added = 0
            var alreadyThere = 0
            var failed = 0
            songs.forEach { song ->
                when {
                    song.videoId !in accepted -> failed++
                    counted.add(song.videoId) -> added++
                    else -> alreadyThere++
                }
            }
            onResult(added, alreadyThere, failed)
        }
    }

    private fun publishCreatedPlaylist(
        playlistId: String,
        title: String,
        subtitle: String,
        thumbnailUrl: String?,
    ) {
        setPlaylistOwned("VL$playlistId", true)
        libraryStale = true
        val created = UserPlaylist(
            playlistId = playlistId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
        )
        _playlists.value = listOf(created) +
            _playlists.value.filterNot { it.playlistId == created.playlistId }
        editPlaylistShelf { items ->
            listOf(
                ShelfItem(
                    title = created.title,
                    subtitle = created.subtitle,
                    thumbnailUrl = created.thumbnailUrl,
                    videoId = null,
                    browseId = created.browseId,
                ),
            ) + items.filterNot { it.browseId == created.browseId }
        }
    }

    fun createPlaylistWithVideoIds(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String>,
        songs: List<Song> = emptyList(),
        onResult: ((browseId: String?, title: String, savedLocally: Boolean) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val saved = savePlaylist(title, privacy, videoIds, songs)
            onResult?.invoke(saved.browseId, saved.title, saved.savedLocally)
        }
    }

    /** For a caller that has to know how it went. Leaving the caller doesn't stop the save. */
    suspend fun createPlaylistAndReport(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String>,
        songs: List<Song>,
    ): PlaylistSave = viewModelScope.async { savePlaylist(title, privacy, videoIds, songs) }.await()

    private suspend fun savePlaylist(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String>,
        songs: List<Song>,
    ): PlaylistSave {
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
            if (authStore.isSignedIn) {
                val batches = playlistImportBatches(videoIds)
                return YtMusicRepository.createPlaylist(
                    title = name,
                    privacy = privacy,
                    videoIds = batches.firstOrNull().orEmpty(),
                ).fold(
                    onSuccess = { playlistId ->
                        val unsaved = addBatches(batches.drop(1)) { chunk ->
                            YtMusicRepository.addToPlaylist(playlistId, chunk).isSuccess
                        }
                        setPlaylistOwned("VL$playlistId", true)
                        libraryStale = true
                        val created = UserPlaylist(
                            playlistId = playlistId,
                            title = name,
                            subtitle = "${batches.sumOf { it.size } - unsaved} songs",
                            thumbnailUrl = null,
                        )
                        _playlists.value = listOf(created) +
                            _playlists.value.filterNot { it.playlistId == created.playlistId }
                        editPlaylistShelf { items ->
                            listOf(
                                ShelfItem(
                                    title = created.title,
                                    subtitle = created.subtitle,
                                    thumbnailUrl = created.thumbnailUrl,
                                    videoId = null,
                                    browseId = created.browseId,
                                ),
                            ) + items.filterNot { it.browseId == created.browseId }
                        }
                        PlaylistSave(created.browseId, created.title, savedLocally = false, unsaved = unsaved)
                    },
                    onFailure = {
                        val local = app.ciel.haze.data.spotify.LocalPlaylistStore.savePlaylist(name, songs)
                        PlaylistSave(local.browseId, local.title, savedLocally = true, refused = true)
                    },
                )
            } else {
                val local = app.ciel.haze.data.spotify.LocalPlaylistStore.savePlaylist(name, songs)
                return PlaylistSave(local.browseId, local.title, savedLocally = true)
            }
    }

    fun removeFromPlaylist(browseId: String, song: Song) {
        val setVideoId = song.setVideoId ?: return
        if (!requireSignIn()) return
        val playlistId = browseId.removePrefix("VL")
        viewModelScope.launch {
            YtMusicRepository.removeFromPlaylist(
                playlistId,
                listOf(setVideoId to song.videoId),
            ).fold(
                onSuccess = {
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        val songs = (page.songs as? UiState.Success)?.data
                        if (page.browseId != browseId || songs == null) {
                            page
                        } else {
                            page.copy(
                                songs = UiState.Success(
                                    songs.filterNot { it.setVideoId == setVideoId },
                                ),
                            )
                        }
                    }
                },
                onFailure = {},
            )
        }
    }

    fun addSuggestedSong(browseId: String, song: Song) {
        if (app.ciel.haze.data.spotify.LocalPlaylistStore.getPlaylist(browseId) != null) {
            app.ciel.haze.data.spotify.LocalPlaylistStore.addSong(browseId, song)
            _detailStack.value = _detailStack.value.map { page ->
                if (page.browseId != browseId) page
                else page.copy(suggestedSongs = page.suggestedSongs.filterNot { it.videoId == song.videoId })
            }
            appendToOpenPlaylist(browseId, song, null)
            return
        }
        if (!requireSignIn()) return
        _detailStack.value = _detailStack.value.map { page ->
            if (page.browseId != browseId) page
            else page.copy(suggestedSongs = page.suggestedSongs.filterNot { it.videoId == song.videoId })
        }
        appendToOpenPlaylist(browseId, song, null)
        if (browseId == YtMusicRepository.LIKED_MUSIC || browseId == "LM") {
            setLike(song.videoId, LikeStatus.LIKE)
            return
        }
        viewModelScope.launch {
            YtMusicRepository.addToPlaylist(browseId.removePrefix("VL"), listOf(song.videoId)).fold(
                onSuccess = { added ->
                    libraryStale = true
                    val setVideoId = added[song.videoId] ?: return@fold
                    updateOpenSongs(browseId) { songs ->
                        songs.map { if (it.videoId == song.videoId && it.setVideoId == null) it.copy(setVideoId = setVideoId) else it }
                    }
                },
                onFailure = {
                    updateOpenSongs(browseId) { songs -> songs.filterNot { it.videoId == song.videoId && it.setVideoId == null } }
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != browseId) page else page.copy(suggestedSongs = listOf(song) + page.suggestedSongs)
                    }
                },
            )
        }
    }

    private fun updateOpenSongs(browseId: String, change: (List<Song>) -> List<Song>) {
        _detailStack.value = _detailStack.value.map { page ->
            val songs = (page.songs as? UiState.Success)?.data
            if (page.browseId != browseId || songs == null) page else page.copy(songs = UiState.Success(change(songs)))
        }
    }

    private fun appendToOpenPlaylist(browseId: String, song: Song, setVideoId: String?) {
        val added = song.copy(setVideoId = setVideoId)
        _detailStack.value = _detailStack.value.map { page ->
            if (page.browseId != browseId) return@map page
            val songs = when (val state = page.songs) {
                is UiState.Success -> state.data
                is UiState.Error -> if (state.message == text(R.string.no_tracks_here)) emptyList() else return@map page
                UiState.Loading -> return@map page
            }
            if (songs.any { it.videoId == song.videoId }) return@map page
            page.copy(
                songs = UiState.Success(
                    songs + added.copy(
                        thumbnailUrl = added.thumbnailUrl ?: page.thumbnailUrl,
                    ),
                ),
            )
        }
    }

    fun renamePlaylist(playlist: UserPlaylist, title: String) {
        if (!requireSignIn()) return
        val name = title.trim()
        if (name.isBlank() || name == playlist.title) return
        viewModelScope.launch {
            YtMusicRepository.renamePlaylist(playlist.playlistId, name).fold(
                onSuccess = {
                    setPlaylistTitle(playlist, name)
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    /**
     * Saves the edit form. Your own YouTube Music playlists keep their name and description there, so every device
     * shows them. Everything else, and every cover, is kept on this phone.
     */
    fun editPlaylist(browseId: String, title: String, about: String, edit: PlaylistEdit) {
        viewModelScope.launch {
            val name = edit.name.trim().takeIf { it.isNotEmpty() && it != title }
            val words = edit.about.trim().takeIf { it != about.trim() }
            runCatching {
                val old = PlaylistLooks[browseId] ?: PlaylistLook()
                var look = when {
                    // A song's picture is already on the web; a picked one is kept here.
                    edit.cover?.scheme?.startsWith("http") == true -> old.copy(cover = edit.cover.toString())
                    edit.cover != null -> old.copy(cover = PlaylistLooks.keepCover(getApplication(), edit.cover))
                    edit.dropCover -> old.copy(cover = null)
                    else -> old
                }
                val mine = _playlists.value.firstOrNull { it.browseId == browseId }
                val imported = LocalPlaylistStore.playlists.value.any { it.browseId == browseId }
                if (OfflinePlaylists.isOfflinePlaylist(browseId) || imported) {
                    if (name != null) {
                        if (imported) LocalPlaylistStore.renamePlaylist(browseId, name)
                        else OfflinePlaylists.rename(browseId, name)
                        retitleDetail(browseId, name)
                    }
                    if (words != null) look = look.copy(about = words.ifEmpty { null })
                } else if (_signedIn.value && mine != null && (_playlistOwned.value[browseId]
                        ?: (YtMusicRepository.playlistOwned(browseId).getOrThrow() == true))
                ) {
                    if (name != null || words != null) {
                        YtMusicRepository.describePlaylist(mine.playlistId, name, words).getOrThrow()
                        if (name != null) setPlaylistTitle(mine, name)
                        if (words != null) {
                            _detailStack.value = _detailStack.value.map {
                                if (it.browseId == browseId) it.copy(description = words) else it
                            }
                        }
                        libraryStale = true
                    }
                } else {
                    // Someone else's: an empty field shows their words again.
                    look = look.copy(
                        title = if (edit.name.isBlank()) null else name ?: look.title,
                        about = if (words == null) look.about else words.ifEmpty { null },
                    )
                }
                PlaylistLooks.set(browseId, look)
            }.onFailure {
                Toast.makeText(getApplication(), R.string.playlist_edit_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun loadPlaylistEntries(playlist: UserPlaylist, onResult: (Result<List<Song>>) -> Unit) {
        if (!_signedIn.value) return onResult(Result.failure(IllegalStateException("signed out")))
        viewModelScope.launch {
            onResult(YtMusicRepository.playlistEntries(playlist.browseId))
        }
    }

    fun reorderPlaylist(
        playlist: UserPlaylist,
        original: List<Song>,
        reordered: List<Song>,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (!requireSignIn()) return onResult(false)
        viewModelScope.launch {
            YtMusicRepository.reorderPlaylist(
                playlist.playlistId,
                current = original.mapNotNull { it.setVideoId },
                target = reordered.mapNotNull { it.setVideoId },
            ).fold(
                onSuccess = {
                    libraryStale = true
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != playlist.browseId || page.songs !is UiState.Success) {
                            page
                        } else {
                            page.copy(songs = UiState.Success(reordered.withArtwork(page.thumbnailUrl)))
                        }
                    }
                    onResult(true)
                },
                onFailure = { onResult(false) },
            )
        }
    }

    fun deletePlaylist(playlist: UserPlaylist) {
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.deletePlaylist(playlist.playlistId).fold(
                onSuccess = {
                    _playlists.value = _playlists.value
                        .filterNot { it.playlistId == playlist.playlistId }
                    editPlaylistShelf { items ->
                        items.filterNot { it.browseId == playlist.browseId }
                    }
                    _detailStack.value = _detailStack.value
                        .filterNot { it.browseId == playlist.browseId }
                    navigator.onDetailStackShrunk(_detailStack.value.size)
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    fun editablePlaylist(browseId: String?): UserPlaylist? {
        if (browseId == null || _playlistOwned.value[browseId] != true) return null
        return _playlists.value.firstOrNull { it.browseId == browseId }
    }

    private val _playlistOwned = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val playlistOwned: StateFlow<Map<String, Boolean>> = _playlistOwned.asStateFlow()

    fun resolvePlaylistOwnership(browseId: String?) {
        if (!_signedIn.value || browseId == null) return
        if (browseId in _playlistOwned.value || browseId in ownershipInFlight) return
        if (_playlists.value.none { it.browseId == browseId }) return
        ownershipInFlight += browseId
        viewModelScope.launch {
            YtMusicRepository.playlistOwned(browseId).onSuccess { owned ->
                if (owned != null) setPlaylistOwned(browseId, owned)
            }
            ownershipInFlight -= browseId
        }
    }

    private val ownershipInFlight = mutableSetOf<String>()

    private fun setPlaylistOwned(browseId: String, owned: Boolean) {
        _playlistOwned.value = _playlistOwned.value + (browseId to owned)
    }


    private val gate = SignInGate(now = System::currentTimeMillis)
    private val _signInGate = MutableStateFlow<SignInGate.Action?>(null)
    val signInGate: StateFlow<SignInGate.Action?> = _signInGate.asStateFlow()

    fun cancelSignInGate() {
        gate.cancel()
        _signInGate.value = null
    }

    private fun requireSignIn(reason: String = "edit your library", retry: () -> Unit = {}): Boolean {
        if (_signedIn.value) return true
        gate.hold(reason, retry)
        _signInGate.value = gate.pending
        return false
    }

    private var libraryStale = false

    fun onLibraryShown() {
        loadPlaylists()
        if (!libraryStale) return
        libraryStale = false
        if (_library.value is UiState.Success) refresh(Feed.LIBRARY)
    }

    init {
        // A Spotify row takes on the song it turned out to be, so it shows as the one playing.
        viewModelScope.launch {
            SpotifyMatches.found.collect {
                _detailStack.value = _detailStack.value.map { page ->
                    val rows = (page.songs as? UiState.Success)?.data
                    if (rows == null || rows.none { it.isMatchPending }) {
                        page
                    } else {
                        page.copy(songs = UiState.Success(rows.map { SpotifyMatches.known(it) ?: it }))
                    }
                }
            }
        }
        viewModelScope.launch {
            AddonAuth.pairingChanges.drop(1).collect {
                launch { SourceFeeds.refresh(force = true) }
                if (_searchSource.value == SearchSource.ADDONS && _query.value.isNotBlank()) submitSearch()
            }
        }
        viewModelScope.launch {
            ContentCountries.selected.drop(1).collect {
                loadHome()
                _exploreReleases.value = emptyList()
                loadExplore()
            }
        }
        viewModelScope.launch {
            // Home loads behind onboarding; the artists picked there seed the personal shelves.
            TasteProfile.seedArtists.drop(1).collect { loadHome() }
        }
        viewModelScope.launch {
            // Rebuild the addon rows when the sources or the taste behind them change.
            combine(
                SourceRegistry.configs.map { configs -> configs.filter { it.enabled }.map { it.id } }.distinctUntilChanged(),
                TasteProfile.seedArtists,
                SourceFeeds.recommended,
            ) { ids, picked, recommended -> Triple(ids, picked, recommended) }
                .collectLatest { SourceFeeds.refresh() }
        }
        viewModelScope.launch {
            // Top Picks' artists steer the addon rows too.
            topPicks.map { picks -> picks.orEmpty().mapNotNull { it.artistName }.distinct() }
                .distinctUntilChanged()
                .collect { SourceFeeds.recommended.value = it }
        }
        startSearchPipeline()
        viewModelScope.launch {
            SourceRegistry.configs
                .map { configs -> configs.any { it.kind == SourceKind.YOUTUBE && it.enabled } }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    if (!it && _searchSource.value == SearchSource.YOUTUBE) _searchSource.value = SearchSource.ADDONS
                    loadHome()
                    loadExplore()
                    _mixes.value = UiState.Loading
                    refresh(Feed.MIXES)
                    _library.value = UiState.Loading
                    refresh(Feed.LIBRARY)
                }
        }
        viewModelScope.launch {
            _signedIn.collect { signedIn ->
                if (signedIn && gate.pending != null) {
                    _signInGate.value = null
                    gate.resume()
                }
            }
        }
        startSuggestPipeline()
        startTypeaheadMediaPipeline()
        loadHome()
        if (_signedIn.value) {
            loadLibrary()
            loadAccount()
            loadPlaylists()
        }
        recoverPendingAccountTransition()
        viewModelScope.launch {
            PlaybackTracker.registeredPlays.drop(1).collect { homeStale = true }
        }
        viewModelScope.launch {
            BoundedContextRequests.snapshot.collect { snapshot ->
                snapshot?.let(::applyBoundedContextSnapshot)
            }
        }
        viewModelScope.launch {
            AppSettings.filterNonMusicAudio.drop(1).collect {
                if (_detailStack.value.any { page -> page.browseId == "local:all" }) {
                    reloadLocalDetail("local:all")
                }
            }
        }
        viewModelScope.launch {
            AudioCache.contentsChanged.drop(1).collect {
                if (_detailStack.value.any { page -> page.browseId == CACHE_FOLDER_BROWSE_ID }) {
                    reloadLocalDetail(CACHE_FOLDER_BROWSE_ID)
                }
            }
        }
        viewModelScope.launch {
            AppSettings.webdavUrl.drop(1).collect {
                reloadRemoteDetail(WebDavConfig.BROWSE_ID)
            }
        }
        viewModelScope.launch {
            combine(
                AppSettings.smbHost,
                AppSettings.smbShare,
                AppSettings.smbBasePath,
                AppSettings.smbUsername,
                AppSettings.smbPassword,
            ) { fields -> fields.toList() }
                .drop(1)
                .debounce(300)
                .collect { reloadRemoteDetail(SmbConfig.BROWSE_ID) }
        }
        viewModelScope.launch {
            AppUpdateChecker.clearCache(getApplication())
            AppUpdateChecker.check()
        }
    }

    private var homeStale = false

    fun onHomeShown() {
        if (!homeStale) return
        homeStale = false
        if (_home.value is UiState.Success) refreshHomeRecents()
    }

    private fun refreshHomeRecents() {
        if (!_signedIn.value) return
        val identity = listenerKey()
        val generation = homeLoadGeneration.get()
        viewModelScope.launch {
            YtMusicRepository.homeRecentlyPlayed().onSuccess { shelf ->
                if (!isCurrentHomeLoad(identity, generation)) return@onSuccess
                shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
            }
        }
    }

    private fun loadAccount() {
        val identity = listenerKey()
        viewModelScope.launch {
            val account = YtMusicRepository.account().getOrNull()
            if (identity != listenerKey()) return@launch
            _account.value = account
            if (account != null && _selectedChannelKey.value != null) {
                _selectedChannelName.value = account.name
                val accountId = _activeAccountId.value
                val profileId = _activeProfileId.value
                val session = accountId?.let { id -> authStore.sessions.firstOrNull { it.accountId == id } }
                val updated = session?.let { saved -> saved.copy(
                    name = account.name, email = account.email,
                    profiles = saved.profiles.map { profile ->
                        if (profile.profileId == profileId) profile.copy(
                            name = account.name, handle = account.email, avatar = account.thumbnailUrl,
                        ) else profile
                    },
                ) }
                if (updated != null) {
                    authStore.upsertSession(updated, activate = false)
                    _googleAccounts.value = authStore.sessions
                }
            }
        }
    }

    enum class Feed { HOME, EXPLORE, LIBRARY, MIXES }

    private val _refreshing = MutableStateFlow(emptySet<Feed>())
    val refreshing: StateFlow<Set<Feed>> = _refreshing.asStateFlow()

    private fun <T> StateFlow<T>.withoutAi(filter: (T) -> T): StateFlow<T> =
        combine(this, AiMusicStore.revision) { value, _ -> filter(value) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, filter(value))

    private fun <T> UiState<T>.mapData(transform: (T) -> T): UiState<T> =
        if (this is UiState.Success) UiState.Success(transform(data)) else this

    fun refresh(feed: Feed) {
        if (feed in _refreshing.value) return
        if (feed == Feed.LIBRARY && !_signedIn.value) return
        val identity = listenerKey()
        _refreshing.value = _refreshing.value + feed
        viewModelScope.launch {
            when (feed) {
                Feed.HOME -> _selectedHomeChip.value?.let { fetchHomeChip(it, identity, keepShown = true) }
                    ?: refreshHome(identity)
                Feed.EXPLORE -> fetchExplore()
                Feed.LIBRARY -> fetchLibrary(identity)
                Feed.MIXES -> fetchMixes(identity)
            }
            _refreshing.value = _refreshing.value - feed
        }
    }

    fun loadExplore() {
        exploreRequested = true
        _explore.value = UiState.Loading
        viewModelScope.launch { fetchExplore() }
    }

    private var exploreRequested = false

    fun onExploreShown() {
        if (!exploreRequested) loadExplore()
    }

    private var mixesRequestedFor: String? = null
    private var mixesRequested = false

    fun loadMixes() {
        mixesRequested = true
        val identity = listenerKey()
        mixesRequestedFor = identity
        _mixes.value = UiState.Loading
        viewModelScope.launch { fetchMixes(identity) }
    }

    fun onMixesShown() {
        if (!mixesRequested || mixesRequestedFor != listenerKey()) loadMixes()
    }

    private suspend fun fetchMixes(identity: String?) {
        _recentStations.value = app.ciel.haze.data.stats.ListeningStats.summary(app.ciel.haze.data.stats.ReplayPeriod.THIS_MONTH).songs
            .map { it.song }
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.artist.lowercase() }
            .take(RECENT_STATIONS)
            .map { song -> ShelfItem(title = song.title, subtitle = song.artist, thumbnailUrl = song.thumbnailUrl, videoId = song.videoId, browseId = null) }
        val state: UiState<List<KeyedMix>> = if (!_signedIn.value) {
            val top = app.ciel.haze.data.stats.ListeningStats.summary(app.ciel.haze.data.stats.ReplayPeriod.ALL_TIME).songs
            UiState.Success(top.take(GUEST_STATIONS).map { ranked ->
                val song = ranked.song
                KeyedMix(
                    ShelfItem(title = song.title, subtitle = song.artist, thumbnailUrl = song.thumbnailUrl, videoId = song.videoId, browseId = null),
                    englishTitle = song.title,
                )
            })
        } else YtMusicRepository.mixedForYouKeyed().fold(
            onSuccess = { UiState.Success(it) },
            onFailure = { UiState.Error(it.friendly()) },
        )
        if (identity == listenerKey()) _mixes.value = state
    }

    private suspend fun fetchExplore() {
        val countries = ContentCountries.effective
        viewModelScope.launch {
            val topAlbums = async { YtMusicRepository.topAlbums(text(R.string.home_top_albums)).getOrNull().orEmpty() }
            YtMusicRepository.homeSupplement("FEmusic_new_releases").onSuccess {
                if (countries == ContentCountries.effective) _exploreReleases.value = topAlbums.await() + it
            }
        }
        val state = YtMusicRepository.moodAndGenres().fold(
            onSuccess = { sections ->
                if (sections.isEmpty()) {
                    UiState.Error(text(R.string.nothing_to_explore))
                } else {
                    UiState.Success(sections)
                }
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
        if (countries != ContentCountries.effective) return
        _explore.value = state
        (state as? UiState.Success)?.data?.let(::loadMoodGenreArtwork)
    }

    private fun loadMoodGenreArtwork(sections: List<MoodGenreSection>) {
        viewModelScope.launch {
            val limiter = Semaphore(4)
            coroutineScope {
                sections.flatMap(MoodGenreSection::items).forEach { item ->
                    launch {
                        val artwork = limiter.withPermit {
                            YtMusicRepository.moodGenreArtwork(item.browseId, item.params, item.region).getOrNull()
                        } ?: return@launch
                        val current = (_explore.value as? UiState.Success)?.data ?: return@launch
                        _explore.value = UiState.Success(current.map { section ->
                            section.copy(items = section.items.map { currentItem ->
                                if (currentItem.browseId == item.browseId && currentItem.params == item.params && currentItem.region == item.region) {
                                    currentItem.copy(thumbnailUrl = artwork)
                                } else {
                                    currentItem
                                }
                            })
                        })
                    }
                }
            }
        }
    }

    fun openMoodGenre(item: MoodGenre) {
        if (item.browseId.startsWith(app.ciel.haze.data.netease.NETEASE_CHART_PREFIX)) {
            openNeteaseChart(item)
            return
        }
        _selectedMoodGenre.value = item
        _moodGenreShelves.value = UiState.Loading
        viewModelScope.launch {
            _moodGenreShelves.value = YtMusicRepository.moodGenreShelves(item.browseId, item.params, item.region).fold(
                onSuccess = { shelves ->
                    if (shelves.isEmpty()) UiState.Error(text(R.string.nothing_to_explore))
                    else UiState.Success(shelves)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
        }
    }

    fun closeMoodGenre(): Boolean {
        if (_selectedMoodGenre.value == null) return false
        _selectedMoodGenre.value = null
        return true
    }

    fun clearDetail() {
        if (_detailStack.value.isNotEmpty()) _detailStack.value = emptyList()
        navigator.onDetailStackShrunk(0)
    }

    fun loadHome() {
        val identity = listenerKey()
        val generation = homeLoadGeneration.incrementAndGet()
        _home.value = UiState.Loading
        homeContinuation = null
        homeSeenTitles.clear()
        clearHomeChip()
        _homeLoadingMore.value = false
        _homeRecentlyPlayedLoading.value = _signedIn.value
        _homePendingShelves.value = 3 + YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.size
        loadTopPicks(identity, rebuild = false)
        viewModelScope.launch {
            launch {
                try {
                    YtMusicRepository.home()
                        .onSuccess { feed ->
                            if (!isCurrentHomeLoad(identity, generation)) return@onSuccess
                            homeContinuation = feed.continuation
                            if (feed.chips.isNotEmpty()) _homeChips.value = feed.chips
                            publishHomeShelves(feed.shelves)
                        }
                        .onFailure { failure ->
                            if (isCurrentHomeLoad(identity, generation) && _home.value !is UiState.Success) {
                                _home.value = UiState.Error(failure.friendly())
                            }
                        }
                } finally {
                    homeShelfRequestSettled(identity, generation)
                }
            }
            if (_signedIn.value) {
                launch {
                    YtMusicRepository.homeRecentlyPlayed()
                        .onSuccess { shelf ->
                            if (isCurrentHomeLoad(identity, generation)) {
                                _homeRecentlyPlayedLoading.value = false
                                shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
                            }
                        }
                        .onFailure {
                            if (isCurrentHomeLoad(identity, generation)) _homeRecentlyPlayedLoading.value = false
                        }
                }
            }
            launch {
                val personal = personalShelves()
                // After YouTube's first page: Top Picks reads that page and must not see only these.
                _home.first { it !is UiState.Loading }
                if (personal.isNotEmpty() && isCurrentHomeLoad(identity, generation)) {
                    publishHomeShelves(personal, prepend = true)
                }
            }
            launch {
                try {
                    YtMusicRepository.trendingWorldwide(text(R.string.home_trending_worldwide)).onSuccess { shelves ->
                        if (isCurrentHomeLoad(identity, generation)) publishHomeShelves(shelves)
                    }
                } finally {
                    homeShelfRequestSettled(identity, generation)
                }
            }
            launch {
                try {
                    YtMusicRepository.topAlbums(text(R.string.home_top_albums)).onSuccess { shelves ->
                        if (isCurrentHomeLoad(identity, generation)) publishHomeShelves(shelves)
                    }
                } finally {
                    homeShelfRequestSettled(identity, generation)
                }
            }
            YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.forEach { browseId ->
                launch {
                    try {
                        YtMusicRepository.homeSupplement(browseId).onSuccess { shelves ->
                            if (isCurrentHomeLoad(identity, generation)) publishHomeShelves(shelves)
                        }
                    } finally {
                        homeShelfRequestSettled(identity, generation)
                    }
                }
            }
        }
    }

    private fun loadTopPicks(identity: String?, rebuild: Boolean) {
        topPicksJob?.cancel()
        val file = File(getApplication<Application>().filesDir, TOP_PICKS_FILE)
        val slot = topPicksSlot()
        topPicksJob = viewModelScope.launch {
            val stored = withContext(Dispatchers.IO) {
                runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()?.let(TopPicks::decode)
            }?.takeIf { it.listener == identity && it.picks.isNotEmpty() &&
                it.day.substringAfterLast("|", "") == ContentCountries.effective.joinToString(",") }
            stored?.let { AppleArtistPhotos.seed(it.photos) }
            if (stored != null) {
                _topPicks.value = stored.picks
                topPicksSlotShown = stored.day
            } else if (!rebuild) {
                _topPicks.value = null
            }
            if (!rebuild && stored?.day == slot) {
                _topPicksLoading.value = false
                return@launch
            }
            _topPicksLoading.value = _topPicks.value == null
            val built = buildTopPicks(stored)
            if (identity != listenerKey()) return@launch
            _topPicksLoading.value = false
            if (built == null || built.picks.isEmpty()) {
                if (_topPicks.value == null) _topPicks.value = emptyList()
                return@launch
            }
            _topPicks.value = built.picks
            topPicksSlotShown = slot
            withContext(Dispatchers.IO) {
                runCatching {
                    file.writeText(
                        TopPicks.encode(
                            TopPicks.Stored(
                                listener = identity,
                                day = slot,
                                picks = built.picks,
                                photos = AppleArtistPhotos.snapshot(),
                                affinity = built.affinity,
                                recent = built.recent,
                            ),
                        ),
                    )
                }
            }
        }
    }

    private var topPicksSlotShown: String? = null

    fun refreshTopPicksIfStale() {
        if (topPicksJob?.isActive == true) return
        if (topPicksSlotShown == null || topPicksSlotShown == topPicksSlot()) return
        loadTopPicks(listenerKey(), rebuild = false)
    }

    private fun topPicksSlot(now: LocalDateTime = LocalDateTime.now()): String =
        "${now.toLocalDate()}T%02d".format(now.hour) + "|" + ContentCountries.effective.joinToString(",")

    private suspend fun buildTopPicks(stored: TopPicks.Stored?): TopPicks.Build? {
        val shelves = withTimeoutOrNull(8_000L) { _home.first { it !is UiState.Loading } }
            .let { (it as? UiState.Success)?.data.orEmpty() }
        return try {
            TopPicks.build(
                homeShelves = shelves,
                local = localTaste(),
                affinity = stored?.affinity.orEmpty(),
                recent = stored?.recent.orEmpty(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Ciel", "topPicks failed: ${e.message}")
            null
        }
    }

    private suspend fun localTaste(): TopPicks.LocalTaste {
        val month = runCatching { ListeningStats.summary(ReplayPeriod.THIS_MONTH) }.getOrNull()
        val picked = TasteProfile.seedArtists.value
        // No history yet: start from the artists picked in onboarding.
        if (month == null || month.artists.isEmpty()) return TopPicks.LocalTaste(artists = picked)
        val played = month.artists.take(10).map { ArtistRef(name = it.title, browseId = it.browseId) }
        return TopPicks.LocalTaste(
            // The onboarding picks keep counting: they take turns with the artists you play.
            artists = (0 until maxOf(played.size, picked.size))
                .flatMap { listOfNotNull(played.getOrNull(it), picked.getOrNull(it)) }
                .distinctBy { it.name.lowercase() },
            songs = month.songs.take(5).map { it.song },
            genres = month.genres.take(3).map { it.title },
            artistPlays = month.artists.mapNotNull { entry ->
                entry.browseId?.let { it to entry.plays }
            }.toMap(),
        )
    }

    private fun homeShelfRequestSettled(identity: String?, generation: Long) {
        if (!isCurrentHomeLoad(identity, generation)) return
        _homePendingShelves.value = (_homePendingShelves.value - 1).coerceAtLeast(0)
    }

    private fun isCurrentHomeLoad(identity: String?, generation: Long) =
        identity == listenerKey() && generation == homeLoadGeneration.get()

    private fun publishHomeShelves(shelves: List<HomeShelf>, prepend: Boolean = false) {
        val existing = (_home.value as? UiState.Success)?.data.orEmpty()
        if (prepend) {
            val replacing = shelves.map { it.title.lowercase(Locale.ROOT) }.toSet()
            homeSeenTitles.addAll(replacing)
            _home.value = UiState.Success(shelves + existing.filterNot {
                it.title.lowercase(Locale.ROOT) in replacing
            })
            return
        }
        val added = shelves.withoutRepeatsOf(existing)
            .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
        if (added.isNotEmpty()) _home.value = UiState.Success(existing + added)
    }

    private suspend fun personalShelves(): List<HomeShelf> {
        val res = getApplication<Application>().resources
        return try {
            PersonalFeed.build(
                PersonalFeed.Titles(
                    quickPicks = res.getString(R.string.shelf_quick_picks),
                    becauseYouPlayed = { res.getString(R.string.home_because_you_played, it) },
                    mix = res.getString(R.string.home_your_mix),
                    discover = res.getString(R.string.home_discover),
                    forgotten = res.getString(R.string.home_forgotten_favorites),
                    similarTo = { res.getString(R.string.home_similar_to, it) },
                    artistRadio = { res.getString(R.string.home_artist_radio, it) },
                    artistAndSimilar = { res.getString(R.string.home_artist_and_similar, it) },
                ),
            ).also { _explorePersonal.value = it.explore }.home
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Ciel", "personal shelves failed: ${e.message}")
            emptyList()
        }
    }

    private suspend fun refreshHome(identity: String?) = coroutineScope {
        val recent = if (_signedIn.value) async { YtMusicRepository.homeRecentlyPlayed() } else null
        val personal = async { personalShelves() }
        if (topPicksJob?.isActive != true) loadTopPicks(identity, rebuild = false)
        YtMusicRepository.home().onSuccess { feed ->
            if (identity != listenerKey()) return@onSuccess
            homeContinuation = feed.continuation
            if (feed.chips.isNotEmpty()) _homeChips.value = feed.chips
            homeSeenTitles.clear()
            val shelves = feed.shelves.withoutRepeatsOf(emptyList())
                .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
            if (shelves.isNotEmpty()) _home.value = UiState.Success(shelves)
        }
        personal.await().takeIf { it.isNotEmpty() && identity == listenerKey() }
            ?.let { publishHomeShelves(it, prepend = true) }
        recent?.await()?.onSuccess { shelf ->
            if (identity == listenerKey()) shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
        }
    }

    fun loadMoreHome() {
        val token = homeContinuation ?: return
        if (_homeLoadingMore.value) return
        val identity = listenerKey()
        _homeLoadingMore.value = true
        viewModelScope.launch {
            YtMusicRepository.moreHome(token).onSuccess { feed ->
                if (identity == listenerKey()) {
                    val existing = (_home.value as? UiState.Success)?.data ?: emptyList()
                    val added = feed.shelves.withoutRepeatsOf(existing)
                        .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                    homeContinuation = feed.continuation.takeIf { added.isNotEmpty() }
                    if (added.isNotEmpty()) _home.value = UiState.Success(existing + added)
                }
            }
            if (identity == listenerKey()) _homeLoadingMore.value = false
        }
    }

    fun selectHomeChip(chip: HomeChip?) {
        if (chip == null) {
            clearHomeChip()
            return
        }
        _selectedHomeChip.value = chip
        homeChipJob?.cancel()
        val identity = listenerKey()
        homeChipJob = viewModelScope.launch { fetchHomeChip(chip, identity, keepShown = false) }
    }

    private fun clearHomeChip() {
        homeChipJob?.cancel()
        homeChipJob = null
        _selectedHomeChip.value = null
        _homeChipFeed.value = UiState.Loading
        homeChipContinuation = null
        homeChipSeenTitles.clear()
        _homeChipLoadingMore.value = false
    }

    private suspend fun fetchHomeChip(chip: HomeChip, identity: String?, keepShown: Boolean) {
        if (!keepShown) {
            _homeChipFeed.value = UiState.Loading
            homeChipContinuation = null
            _homeChipLoadingMore.value = false
        }
        val result = YtMusicRepository.home(chip.params)
        if (identity != listenerKey() || _selectedHomeChip.value != chip) return
        result
            .onSuccess { feed ->
                homeChipSeenTitles.clear()
                val shelves = feed.shelves.withoutRepeatsOf(emptyList())
                    .filter { homeChipSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                homeChipContinuation = feed.continuation.takeIf { shelves.isNotEmpty() }
                _homeChipFeed.value = if (shelves.isNotEmpty() || !keepShown) {
                    UiState.Success(shelves)
                } else {
                    _homeChipFeed.value
                }
            }
            .onFailure { failure ->
                if (!keepShown || _homeChipFeed.value !is UiState.Success) {
                    _homeChipFeed.value = UiState.Error(failure.friendly())
                }
            }
    }

    fun loadMoreHomeChip() {
        val chip = _selectedHomeChip.value ?: return
        val token = homeChipContinuation ?: return
        if (_homeChipLoadingMore.value) return
        val identity = listenerKey()
        _homeChipLoadingMore.value = true
        homeChipJob = viewModelScope.launch {
            try {
                YtMusicRepository.moreHome(token, chip = true).onSuccess { feed ->
                    if (identity != listenerKey() || _selectedHomeChip.value != chip) return@onSuccess
                    val existing = (_homeChipFeed.value as? UiState.Success)?.data.orEmpty()
                    val added = feed.shelves.withoutRepeatsOf(existing)
                        .filter { homeChipSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                    homeChipContinuation = feed.continuation.takeIf { added.isNotEmpty() }
                    if (added.isNotEmpty()) _homeChipFeed.value = UiState.Success(existing + added)
                }
            } finally {
                if (_selectedHomeChip.value == chip) _homeChipLoadingMore.value = false
            }
        }
    }

    fun loadLibrary() {
        if (!_signedIn.value) return
        val identity = listenerKey()
        _library.value = UiState.Loading
        viewModelScope.launch { fetchLibrary(identity) }
    }

    private suspend fun fetchLibrary(identity: String?) {
        val next = YtMusicRepository.library().fold(
            onSuccess = { page ->
                page.likedContinuation?.let { token -> syncLikedMusic(identity, token) }
                if (page.isEmpty) UiState.Error(text(R.string.library_empty))
                else {
                    withContext(Dispatchers.IO) { app.ciel.haze.data.GuestLibrary.rememberShelves(identity, page.shelves) }
                    UiState.Success(page.copy(likedContinuation = null))
                }
            },
            // Offline: the last library that loaded, instead of an error.
            onFailure = { error ->
                withContext(Dispatchers.IO) { app.ciel.haze.data.GuestLibrary.shelvesFor(identity) }
                    ?.let { UiState.Success(LibraryPage(emptyList(), emptyList(), it)) }
                    ?: UiState.Error(error.friendly())
            },
        )
        if (identity == listenerKey()) _library.value = next
    }

    private fun syncLikedMusic(identity: String?, token: String) {
        likedSyncJob?.cancel()
        likedSyncJob = viewModelScope.launch {
            YtMusicRepository.syncLikedMusic(token) { next ->
                if (identity != listenerKey()) null else YtMusicRepository.moreSongs(next).getOrNull()
            }
        }
    }

    fun loadHistory() {
        if (!_signedIn.value) {
            _history.value = UiState.Error(text(R.string.history_sign_in_required))
            return
        }
        val identity = listenerKey()
        _history.value = UiState.Loading
        viewModelScope.launch {
            val next = YtMusicRepository.history().fold(
                onSuccess = { songs ->
                    if (songs.isEmpty()) UiState.Error(text(R.string.history_empty))
                    else UiState.Success(songs)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
            if (identity == listenerKey()) _history.value = next
        }
    }

    fun removeFromHistory(token: String, onSuccess: () -> Unit = {}, onFailure: (Throwable) -> Unit = {}) {
        viewModelScope.launch {
            YtMusicRepository.removeFromHistory(token).onSuccess {
                val current = _history.value
                if (current is UiState.Success) {
                    _history.value = current.copy(data = current.data.filterNot { it.feedbackToken == token })
                }
                YtMusicRepository.invalidateHistoryCache()
                onSuccess()
            }.onFailure {
                Log.w("Ciel", "removeFromHistory failed: ${it.message}")
                onFailure(it)
            }
        }
    }

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = SearchHistory.recent

    fun recordEntity(entity: SearchHistoryEntity) = SearchHistory.record(entity)

    fun recordSearch() {
        val q = _query.value.trim()
        if (q.isEmpty()) return
        val fromTypeahead = _typeaheadResults.value.firstOrNull {
            it is SearchResult.TopTrack || it is SearchResult.Track
        }
        if (fromTypeahead is SearchResult.Track) {
            recordEntity(SearchHistoryEntity(
                id = fromTypeahead.song.videoId,
                title = fromTypeahead.song.title,
                subtitle = listOfNotNull(fromTypeahead.song.artist).joinToString(" · "),
                artworkUrl = fromTypeahead.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
            return
        }
        if (fromTypeahead is SearchResult.TopTrack) {
            recordEntity(SearchHistoryEntity(
                id = fromTypeahead.song.videoId,
                title = fromTypeahead.song.title,
                subtitle = listOfNotNull(fromTypeahead.song.artist).joinToString(" · "),
                artworkUrl = fromTypeahead.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
            return
        }
        val topResult = (_results.value as? UiState.Success)?.data?.firstOrNull {
            it is SearchResult.TopTrack || it is SearchResult.Track
        }
        if (topResult is SearchResult.Track) {
            recordEntity(SearchHistoryEntity(
                id = topResult.song.videoId,
                title = topResult.song.title,
                subtitle = listOfNotNull(topResult.song.artist).joinToString(" · "),
                artworkUrl = topResult.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
        } else if (topResult is SearchResult.TopTrack) {
            recordEntity(SearchHistoryEntity(
                id = topResult.song.videoId,
                title = topResult.song.title,
                subtitle = listOfNotNull(topResult.song.artist).joinToString(" · "),
                artworkUrl = topResult.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
        } else {
            recordEntity(SearchHistoryEntity(
                id = "q:$q",
                title = q,
                subtitle = "",
                artworkUrl = null,
                entityType = EntityType.TRACK,
            ))
        }
    }

    fun searchFor(term: String) {
        _query.value = term
        searchSubmitted = true
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        runSearch()
    }

    fun removeSearch(id: String) = SearchHistory.remove(id)

    fun clearSearchHistory() = SearchHistory.clear()

    fun onQueryChange(newValue: String) {
        _query.value = newValue
        if (newValue.trim() != videoQuery) {
            videoSearchJob?.cancel()
            videoQuery = null
            _videoResults.value = null
        }
        if (newValue.isBlank()) {
            searchSubmitted = false
            _suggestions.value = emptyList()
            _typeaheadResults.value = emptyList()
            _results.value = null
            addonSearchJob?.cancel()
            _addonResults.value = null
            _searchScrollReset.value += 1
            return
        }
        searchSubmitted = false
        if (_searchSource.value != SearchSource.YOUTUBE) return
        suggestRequests.tryEmit(newValue)
    }

    fun submitSearch() {
        val q = _query.value.trim()
        if (q.isEmpty() || _searchSource.value == SearchSource.LIBRARY) return
        searchSubmitted = true
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        if (_searchSource.value == SearchSource.ADDONS || (_searchSource.value == SearchSource.YOUTUBE && !SourceResolver.youTubeOn())) {
            _searchSource.value = SearchSource.ADDONS
            runAddonSearch(q)
            return
        }
        runSearch(refresh = true)
    }

    private fun runAddonSearch(q: String) {
        SearchHistory.recordAddonQuery(q)
        addonSearchJob?.cancel()
        _searchScrollReset.value += 1
        _addonResults.value = UiState.Loading
        addonSearchJob = viewModelScope.launch {
            SourceFeeds.prepareAddons()
            val addons = SourceFeeds.sources()
            if (addons.isEmpty()) {
                _addonResults.value = UiState.Error(text(
                    if (AddonAuth.standingRefusal() != null) R.string.search_addons_verify else R.string.search_addons_none,
                ))
                return@launch
            }
            val merged = coroutineScope {
                val updates = Channel<Pair<Int, List<Song>>>(addons.size)
                val perAddon = MutableList(addons.size) { emptyList<Song>() }
                addons.forEachIndexed { index, addon ->
                    launch {
                        val rows = try {
                            withTimeoutOrNull(ADDON_SEARCH_TIMEOUT_MS) {
                                addon.search(q, limit = ADDON_SEARCH_LIMIT)
                            }.orEmpty()
                        } catch (e: CancellationException) {
                            if (!currentCoroutineContext().isActive) throw e
                            emptyList()
                        } catch (e: Exception) {
                            emptyList()
                        }
                        updates.send(index to rows)
                    }
                }
                repeat(addons.size) {
                    val (index, rows) = updates.receive()
                    perAddon[index] = rows
                    val available = interleaveAddonResults(perAddon)
                    if (available.isNotEmpty()) _addonResults.value = UiState.Success(available)
                }
                updates.close()
                interleaveAddonResults(perAddon)
            }
            _addonResults.value = if (merged.isEmpty() && AddonAuth.standingRefusal() != null) {
                UiState.Error(text(R.string.search_addons_verify))
            } else UiState.Success(merged)
        }
    }

    fun retryAddonSearch() {
        AddonAuth.retryVerification()
        submitSearch()
        viewModelScope.launch { SourceFeeds.refresh(force = true) }
    }

    fun setSearchSource(source: SearchSource) {
        if (_searchSource.value == source) return
        _searchSource.value = source
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        _searchScrollReset.value += 1
        when (source) {
            SearchSource.LIBRARY -> loadLibrarySongs()
            SearchSource.YOUTUBE, SearchSource.VIDEO -> if (_query.value.isNotBlank()) {
                searchSubmitted = true
                runSearch()
            }
            SearchSource.ADDONS -> if (_query.value.isNotBlank()) submitSearch()
        }
    }

    fun loadLibrarySongs() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            _librarySongs.value = if (!LocalMediaRepository.hasStoragePermission(context)) {
                UiState.Error(text(R.string.storage_required_read))
            } else {
                runCatching { LocalMediaRepository.getLocalMusic(context) }.fold(
                    onSuccess = { songs ->
                        if (songs.isEmpty()) UiState.Error(text(R.string.no_local_audio_found))
                        else UiState.Success(songs)
                    },
                    onFailure = { UiState.Error(text(R.string.no_local_audio_found)) },
                )
            }
        }
    }

    fun onFilterChange(value: SearchFilter) {
        if (_filter.value == value) return
        _filter.value = value
        searchSubmitted = true
        runSearch()
    }

    private data class SearchRequest(
        val query: String,
        val filter: SearchFilter,
        val requestId: Long,
        val refresh: Boolean = false,
    )

    private fun cacheKey(query: String, filter: SearchFilter) = "${filter.name}:$query"

    private fun prefixMatch(query: String, filter: SearchFilter): List<SearchResult>? {
        val prefix = "${filter.name}:"
        return searchCache.snapshot()
            .filterKeys { it.startsWith(prefix) && query.startsWith(it.removePrefix(prefix), true) }
            .maxByOrNull { it.key.length }
            ?.value
            ?.rows
    }

    private fun runSearch(refresh: Boolean = false) {
        val query = _query.value
        if (query.isBlank()) {
            newestRequestId.incrementAndGet()
            searchSession = null
            _searchLoadingMore.value = false
            _results.value = null
            return
        }
        val id = newestRequestId.incrementAndGet()
        if (videoQuery != query.trim() || refresh) {
            val term = query.trim()
            videoSearchJob?.cancel()
            videoQuery = term
            _videoResults.value = UiState.Loading
            _videoChannels.value = emptyList()
            videoSearchJob = viewModelScope.launch {
                val result = YouTubeSearch.searchAll(term)
                if (videoQuery == term) {
                    _videoChannels.value = result.getOrNull()?.channels.orEmpty()
                    _videoResults.value = result.map { it.videos }.fold(
                        onSuccess = { UiState.Success(it) },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
            }
        }
        _searchScrollReset.value += 1
        searchSession = null
        _searchLoadingMore.value = false
        searchRequests.tryEmit(SearchRequest(query, _filter.value, id, refresh))
    }

    private fun startSearchPipeline() = viewModelScope.launch {
        searchRequests
            .collectLatest { request ->
                val key = cacheKey(request.query, request.filter)
                val exact = searchCache.get(key)
                val cached = exact?.rows ?: prefixMatch(request.query, request.filter)
                _results.value = cached?.let { UiState.Success(it) } ?: UiState.Loading
                if (exact != null && !request.refresh) {
                    searchSession = SearchSession(key, request.requestId, request.filter, exact.continuation)
                    return@collectLatest
                }

                if (request.filter.requiresAuth && !_signedIn.value) {
                    _results.value = UiState.Error(text(R.string.library_sign_in_description))
                    return@collectLatest
                }

                val result = YtMusicRepository.searchPage(request.query, request.filter, anonymous = false)
                if (request.requestId != newestRequestId.get()) return@collectLatest
                _results.value = result.fold(
                    onSuccess = { page -> published(page, key, request.requestId) },
                    onFailure = { failure -> UiState.Error(failure.friendly()) },
                )
            }
    }

    fun loadMoreSearchResults() {
        val session = searchSession ?: return
        val token = session.continuation ?: return
        if (_searchLoadingMore.value) return
        _searchLoadingMore.value = true
        viewModelScope.launch {
            val next = YtMusicRepository.searchContinuation(token, session.filter)
            val stillCurrent = searchSession == session && session.requestId == newestRequestId.get()
            if (stillCurrent) {
                next.onSuccess { page ->
                    val current = (_results.value as? UiState.Success)?.data.orEmpty()
                    val merged = (current + page.rows).distinctBy(::searchResultKey)
                    searchCache.put(session.key, SearchCacheEntry(merged, page.continuation))
                    searchSession = session.copy(continuation = page.continuation)
                    _results.value = UiState.Success(merged)
                }
                _searchLoadingMore.value = false
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun startSuggestPipeline() = viewModelScope.launch {
        fun stillWanted(input: String) = _query.value == input && !searchSubmitted

        suggestRequests
            .debounce(SUGGEST_DEBOUNCE_MS)
            .collectLatest { input ->
                if (!stillWanted(input)) return@collectLatest
                val fetched = YtMusicRepository.searchSuggestions(input).getOrNull()
                    ?: return@collectLatest
                if (!stillWanted(input)) return@collectLatest
                _suggestions.value = listOf(input) +
                    fetched.filterNot { it.equals(input, ignoreCase = true) }
            }
    }

    @OptIn(FlowPreview::class)
    private fun startTypeaheadMediaPipeline() = viewModelScope.launch {
        suggestRequests
            .debounce(TYPEAHEAD_MEDIA_DEBOUNCE_MS)
            .collectLatest { input ->
                if (input.isBlank()) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                if (searchSubmitted) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                val result = YtMusicRepository.searchTypeahead(input).getOrNull()
                if (_query.value != input) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                _typeaheadResults.value = result?.rows.orEmpty().take(TYPEAHEAD_MAX_RESULTS)
            }
    }

    private fun published(
        page: YtMusicRepository.SearchPage,
        key: String,
        requestId: Long,
    ): UiState<List<SearchResult>> {
        val rows = page.rows
        if (rows.isEmpty()) return UiState.Error(text(R.string.no_results))
        searchCache.put(key, SearchCacheEntry(rows, page.continuation))
        searchSession = SearchSession(key, requestId, _filter.value, page.continuation)
        prefetchTopResult(rows)
        return UiState.Success(rows)
    }

    private fun searchResultKey(row: SearchResult): String = when (row) {
        is SearchResult.TopTrack -> "v:${row.song.videoId}"
        is SearchResult.Track -> "v:${row.song.videoId}"
        is SearchResult.Browse -> "b:${row.item.browseId}"
    }

    private fun prefetchTopResult(rows: List<SearchResult>) {
        val song = rows.firstNotNullOfOrNull {
            when (it) {
                is SearchResult.TopTrack -> it.song
                is SearchResult.Track -> it.song
                is SearchResult.Browse -> null
            }
        } ?: return
        if (DirectSourceGate.isActive()) return
        viewModelScope.launch {
            runCatching {
                val audio = song
                if (SourceRegistry.parseTrackKey(audio.videoId) != null) return@runCatching
                val warmed = SourceResolver.prefetchSubstitute(
                    TrackMatcher.Target(
                        title = audio.title,
                        artist = audio.artist,
                        durationSec = TrackMatcher.secondsOf(audio.durationText),
                        album = audio.albumName,
                        isExplicit = audio.isExplicit,
                        isVideo = audio.isVideo,
                    ),
                )
                if (warmed != null) {
                    StreamChoice.remember(audio.videoId, warmed, substituted = true)
                    return@runCatching
                }
                StreamResolver.resolve(audio.videoId)
            }
        }
    }

    companion object {
        private const val GUEST_STATIONS = 12
        private const val RECENT_STATIONS = 8
        private const val TOP_PICKS_FILE = "top_picks_v4.json"

        private const val ADDON_SEARCH_TIMEOUT_MS = 30_000L
        private const val ADDON_SEARCH_LIMIT = 20

        const val SUGGEST_DEBOUNCE_MS = 180L

        const val TYPEAHEAD_MEDIA_DEBOUNCE_MS = 350L

        const val TYPEAHEAD_MAX_RESULTS = 15

        const val SEARCH_CACHE_ENTRIES = 100

        const val SOURCE_SEARCH_TIMEOUT_MS = 4000L

        const val SOURCE_SEARCH_LIMIT = 12

        fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType = when {
            browseId.startsWith(Downloads.PLAYLIST_PREFIX) ->
                Downloads.recordIdOf(browseId)
                    ?.let { Downloads.collections.value[it] }
                    ?.takeIf { !it.playlist }
                    ?.let { BrowseType.ALBUM }
                    ?: BrowseType.PLAYLIST
            browseId.startsWith(LocalGroups.PREFIX) -> LocalGroups.typeOf(browseId) ?: fallback
            browseId.startsWith(OfflinePlaylists.PREFIX) -> BrowseType.PLAYLIST
            browseId.startsWith("UC") -> BrowseType.ARTIST
            browseId.startsWith("MPREb") || browseId.startsWith("VLOLAK") || browseId.startsWith("OLAK") -> BrowseType.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") -> BrowseType.PLAYLIST
            else -> fallback
        }
    }

    private data class RemoteLibrary(
        val emptyRes: Int,
        val songs: suspend () -> List<Song>,
    )

    private fun remoteLibrary(browseId: String): RemoteLibrary? = when (browseId) {
        WebDavConfig.BROWSE_ID ->
            RemoteLibrary(
                R.string.webdav_empty,
                WebDavRepository::getSongs,
            )
        app.ciel.haze.data.smb.SmbConfig.BROWSE_ID ->
            RemoteLibrary(
                R.string.smb_empty,
                app.ciel.haze.data.smb.SmbRepository::getSongs,
            )
        else -> null
    }

    private suspend fun remoteSongsState(remote: RemoteLibrary): UiState<List<Song>> =
        app.ciel.haze.data.remote.RemoteListing.state(runCatching { remote.songs() }, text(remote.emptyRes))

    private fun reloadRemoteDetail(browseId: String) {
        if (_detailStack.value.any { page -> page.browseId == browseId }) {
            reloadLocalDetail(browseId)
        }
    }

    fun openDetail(
        browseId: String,
        title: String,
        subtitle: String = "",
        thumbnailUrl: String? = null,
        type: BrowseType = BrowseType.OTHER,
    ) {
        if (_detailStack.value.lastOrNull()?.let {
                it.browseId == browseId && it.songs is UiState.Loading
            } == true
        ) return
        if (browseId.startsWith(SPOTIFY_PAGE_PREFIX)) {
            openSpotifyPage(browseId, title, subtitle, thumbnailUrl)
            return
        }
        val resolved = browseTypeOf(browseId, type)
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            songs = UiState.Loading,
            type = resolved,
        )
        viewModelScope.launch {
            var sections = emptyList<HomeShelf>()
            var artwork: String? = null
            var name: String? = null
            var credit: String? = null
            var more: String? = null
            var suggested: List<Song> = emptyList()
            var owned: Boolean? = null
            var library: LibraryState? = null
            var description: String? = null
            var subscriberCountText: String? = null
            var monthlyListenerCount: String? = null
            var subscription: SubscriptionState? = null
            val localPlaylist = app.ciel.haze.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
            val remote = remoteLibrary(browseId)
            val onDevice = if (localPlaylist == null && remote == null && !browseId.startsWith("local:")) {
                downloadedCopyOf(browseId)
            } else {
                emptyList()
            }
            if (onDevice.isNotEmpty()) {
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId && it.songs is UiState.Loading) it.copy(songs = UiState.Success(onDevice)) else it
                }
            }
            if (localPlaylist != null) {
                name = localPlaylist.title
                credit = getApplication<Application>().getString(R.string.local_playlist_subtitle, localPlaylist.songs.size)
                artwork = localPlaylist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
            }
            OfflinePlaylists.get(browseId)?.let { name = it.title }
            val local = localPageState(browseId)
            if (local is UiState.Success) {
                val record = Downloads.recordIdOf(browseId)?.let { Downloads.collections.value[it] }
                val group = LocalGroups.groupOf(browseId, local.data)
                if (thumbnailUrl == null) artwork = record?.thumbnailUrl ?: group?.thumbnailUrl
                if (subtitle.isBlank()) credit = (record?.subtitle ?: group?.subtitle)?.ifBlank { null }
            }
            val state = when {
                local != null -> local
                resolved == BrowseType.ARTIST -> {
                    YtMusicRepository.artistPage(browseId).fold(
                        onSuccess = { page ->
                            sections = page.sections
                            artwork = page.thumbnailUrl
                            name = page.name
                            description = page.description
                            subscriberCountText = page.subscriberCountText
                            monthlyListenerCount = page.monthlyListenerCount
                            subscription = page.subscription
                            if (page.songs.isEmpty()) {
                                UiState.Error(text(R.string.no_tracks_here))
                            } else {
                                UiState.Success(page.songs.withArtwork(thumbnailUrl ?: artwork))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
                else -> {
                    YtMusicRepository.browseSongs(browseId).fold(
                        onSuccess = { page ->
                            page.owned?.let { setPlaylistOwned(browseId, it) }
                            owned = page.owned
                            page.header?.let { header ->
                                if (title.isBlank()) name = header.title
                                if (resolved == BrowseType.ALBUM && header.subtitle.isNotBlank()) {
                                    credit = header.subtitle
                                } else if (subtitle.isBlank()) {
                                    credit = header.subtitle
                                }
                                if (thumbnailUrl == null) artwork = header.thumbnailUrl
                            }
                            description = page.description
                            if (page.songs.isEmpty()) {
                                UiState.Error(text(R.string.no_tracks_here))
                            } else {
                                more = page.continuation
                                suggested = page.suggested.withArtwork(thumbnailUrl ?: artwork)
                                library = page.library
                                UiState.Success(page.songs.withArtwork(thumbnailUrl ?: artwork))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
            }
            if (!_signedIn.value && local == null && state is UiState.Success) {
                if (resolved == BrowseType.ARTIST) {
                    subscription = SubscriptionState(browseId, GuestLibrary.isFollowed(browseId))
                } else {
                    library = LibraryState(browseId, GuestLibrary.isSaved(browseId))
                }
            }
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId &&
                    (it.songs is UiState.Loading || (onDevice.isNotEmpty() && state is UiState.Success))
                ) {
                    it.copy(
                        songs = state,
                        sections = sections,
                        thumbnailUrl = artwork ?: it.thumbnailUrl,
                        title = name ?: it.title,
                        subtitle = credit ?: it.subtitle,
                        suggestedSongs = suggested,
                        continuation = more,
                        library = library,
                        description = description,
                        subscriberCountText = subscriberCountText,
                        monthlyListenerCount = monthlyListenerCount,
                        subscription = subscription,
                    )
                } else {
                    it
                }
            }
            more?.let { fillIn(browseId, it, thumbnailUrl ?: artwork) }

            val editable = state is UiState.Success && suggested.isEmpty() && (
                localPlaylist != null ||
                    (resolved == BrowseType.PLAYLIST && (owned ?: _playlistOwned.value[browseId]) == true)
                )
            if (editable) {
                fillInJobs[browseId]?.join()
                suggestFor(browseId)
            }
        }
    }

    private fun suggestFor(browseId: String) {
        val page = _detailStack.value.lastOrNull { it.browseId == browseId } ?: return
        if (page.suggestedSongs.isNotEmpty()) return
        val songs = (page.songs as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val picks = app.ciel.haze.data.PlaylistSuggestions.pick(songs) { videoId ->
                YtMusicRepository.radio(videoId).getOrNull()
            }
            if (picks.isEmpty()) return@launch
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId && it.suggestedSongs.isEmpty()) it.copy(suggestedSongs = picks) else it
            }
        }
    }

    private fun openNeteaseChart(item: MoodGenre) {
        val browseId = item.browseId
        if (_detailStack.value.lastOrNull()?.browseId == browseId) return
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = item.title,
            subtitle = "NetEase",
            thumbnailUrl = item.thumbnailUrl,
            songs = UiState.Loading,
            type = BrowseType.PLAYLIST,
        )
        viewModelScope.launch {
            val configId = SourceRegistry.configs.value.firstOrNull { it.kind == SourceKind.NETEASE && it.enabled }?.id
            val chartId = browseId.removePrefix(app.ciel.haze.data.netease.NETEASE_CHART_PREFIX).toLongOrNull()
            val daily = browseId == app.ciel.haze.data.netease.NETEASE_DAILY
            val songs = if (configId == null || (chartId == null && !daily)) Result.success(emptyList()) else withContext(Dispatchers.IO) {
                runCatching {
                    val client = app.ciel.haze.auth.NeteaseAccount.client()
                    (if (daily) client.dailySongs() else client.playlistTracks(chartId!!))
                        .map { app.ciel.haze.data.sources.NeteaseSource.song(configId, it) }
                }
            }
            val state: UiState<List<Song>> = songs.fold(
                onSuccess = { if (it.isEmpty()) UiState.Error(text(R.string.nothing_to_explore)) else UiState.Success(it) },
                onFailure = { UiState.Error(it.friendly()) },
            )
            _detailStack.value = _detailStack.value.map { if (it.browseId == browseId) it.copy(songs = state) else it }
        }
    }

    private fun openSpotifyPage(browseId: String, title: String, subtitle: String, thumbnailUrl: String?) {
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            songs = UiState.Loading,
            type = BrowseType.PLAYLIST,
        )
        viewModelScope.launch {
            val playlistId = browseId.removePrefix(SPOTIFY_PAGE_PREFIX)
            fun setSongs(songs: UiState<List<Song>>) {
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId) it.copy(songs = songs) else it
                }
            }
            launch {
                val cover = runCatching { SpotifyLibrary.cover(playlistId) }.getOrNull() ?: return@launch
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId) it.copy(thumbnailUrl = cover) else it
                }
            }
            val tracks = runCatching {
                SpotifyLibrary.tracks(playlistId) { soFar ->
                    setSongs(UiState.Success(soFar.map { track -> track.asPendingSong().let { SpotifyMatches.known(it) ?: it } }))
                }
            }.getOrElse {
                setSongs(UiState.Error(it.message ?: text(R.string.failed)))
                return@launch
            }
            if (tracks.isEmpty()) {
                setSongs(UiState.Error(text(R.string.spotify_empty_tracks)))
                return@launch
            }
            // Only now, so + takes the whole playlist and never just the part loaded so far.
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId) it.copy(library = LibraryState(browseId, saved = false)) else it
            }
        }
    }

    private val spotifyAdding = HashSet<String>()

    /** The + on a Spotify playlist: finds its songs on YouTube Music and saves them as a playlist of your own. */
    // shortcut: a reopened page offers + again and makes a second copy; remember what was added if that bites.
    fun addSpotifyPlaylist(browseId: String, notice: (String) -> Unit) {
        val page = _detailStack.value.lastOrNull { it.browseId == browseId } ?: return
        if (page.library?.saved == true) return notice(text(R.string.spotify_import_done, page.title))
        val songs = (page.songs as? UiState.Success)?.data.orEmpty()
        // Two playlists may be adding at once: their searches still go one at a time.
        if (songs.isEmpty() || !spotifyAdding.add(browseId)) return
        fun update(change: (DetailPage) -> DetailPage) {
            _detailStack.value = _detailStack.value.map { if (it.browseId == browseId) change(it) else it }
        }
        viewModelScope.launch {
            val found = try {
                SpotifyMatches.findAll(songs) { done ->
                    update { it.copy(subtitle = text(R.string.spotify_import_matching, done, songs.size)) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@launch notice(text(R.string.spotify_search_refused))
            } finally {
                update { it.copy(subtitle = page.subtitle) }
            }
            if (found.isEmpty()) return@launch notice(text(R.string.spotify_import_none))
            val saved = savePlaylist(page.title, PlaylistPrivacy.PRIVATE, found.map { it.videoId }, found)
            update { it.copy(library = it.library?.copy(saved = true)) }
            val missed = songs.size - found.size
            notice(
                listOfNotNull(
                    text(if (saved.refused) R.string.spotify_import_local_fallback else R.string.spotify_import_done, saved.title),
                    text(R.string.spotify_import_unmatched, missed).takeIf { missed > 0 },
                    text(R.string.import_unsaved, saved.unsaved).takeIf { saved.unsaved > 0 },
                ).joinToString(" — "),
            )
        }.invokeOnCompletion { spotifyAdding.remove(browseId) }
    }

    private fun SpotifyTrack.asPendingSong() = Song(
        videoId = SPOTIFY_PENDING_PREFIX + id,
        title = title,
        artist = artist,
        thumbnailUrl = imageUrl,
        durationText = durationMs.takeIf { it > 0 }?.let { ms ->
            "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        },
        albumName = album,
    )

    fun openLocalGroup(group: LocalGroup) {
        if (_detailStack.value.lastOrNull()?.browseId == group.browseId) return
        _detailStack.value += DetailPage(
            browseId = group.browseId,
            title = group.title,
            subtitle = group.subtitle,
            thumbnailUrl = group.thumbnailUrl,
            songs = if (group.songs.isEmpty()) UiState.Error(text(R.string.no_tracks_here)) else UiState.Success(group.songs),
            type = group.type,
        )
    }

    fun retitleDetail(browseId: String, title: String) {
        if (title.isBlank()) return
        _detailStack.value = _detailStack.value.map { if (it.browseId == browseId) it.copy(title = title) else it }
    }

    fun reloadLocalDetail(browseId: String) {
        viewModelScope.launch {
            val state = localPageState(browseId) ?: return@launch
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId) {
                    it.copy(songs = state)
                } else it
            }
        }
    }

    private suspend fun localPageState(browseId: String): UiState<List<Song>>? {
        val context = getApplication<Application>()
        fun nonEmpty(songs: List<Song>, empty: () -> String): UiState<List<Song>> =
            if (songs.isEmpty()) UiState.Error(empty()) else UiState.Success(songs)

        if (OfflinePlaylists.isOfflinePlaylist(browseId)) {
            val playlist = OfflinePlaylists.get(browseId) ?: return UiState.Error(text(R.string.no_tracks_here))
            return nonEmpty(LocalMediaRepository.present(context, playlist.songs)) {
                text(if (playlist.isLiked) R.string.offline_liked_empty else R.string.offline_playlist_empty)
            }
        }
        app.ciel.haze.data.spotify.LocalPlaylistStore.getPlaylist(browseId)?.let { playlist ->
            return nonEmpty(playlist.songs) { text(R.string.spotify_import_empty_playlist) }
        }
        remoteLibrary(browseId)?.let { return remoteSongsState(it) }
        LocalGroups.folderOf(browseId)?.let { folderId ->
            return when (val folder = localPageState(folderId)) {
                is UiState.Success -> nonEmpty(LocalGroups.songsOf(browseId, folder.data)) { text(R.string.no_tracks_here) }
                null -> UiState.Error(text(R.string.no_tracks_here))
                else -> folder
            }
        }
        return when {
            Downloads.recordIdOf(browseId) != null ->
                nonEmpty(downloadedPlaylist(browseId)) { text(R.string.downloaded_playlist_empty) }
            browseId == "local:downloads" ->
                nonEmpty(Downloads.getDownloadedSongs(context)) { "No downloaded tracks" }
            browseId == CACHE_FOLDER_BROWSE_ID -> cachedSongsState()
            browseId == "local:all" -> if (!LocalMediaRepository.hasStoragePermission(context)) {
                UiState.Error(text(R.string.storage_required_read))
            } else {
                nonEmpty(LocalMediaRepository.getLocalMusic(context)) { text(R.string.no_local_audio_found) }
            }
            else -> null
        }
    }

    private suspend fun downloadedPlaylist(browseId: String): List<Song> {
        val id = Downloads.recordIdOf(browseId) ?: return emptyList()
        return Downloads.getCollectionSongs(getApplication(), id)
    }

    private suspend fun downloadedCopyOf(browseId: String): List<Song> {
        val bare = browseId.removePrefix("VL")
        val id = Downloads.collections.value.keys.firstOrNull { it.removePrefix("VL") == bare } ?: return emptyList()
        return Downloads.getCollectionSongs(getApplication(), id)
    }

    private suspend fun cachedSongsState(): UiState<List<Song>> {
        val songs = AudioCache.cachedSongs().map { it.song }
        return if (songs.isEmpty()) UiState.Error(text(R.string.cached_songs_empty)) else UiState.Success(songs)
    }

    private fun fillIn(browseId: String, token: String, artworkFallback: String?) {
        fillInJobs[browseId]?.cancel()
        fillInJobs[browseId] = viewModelScope.launch {
            delay(150)
            var next: String? = token
            while (next != null) {
                val token = next
                val fetched = retryingOrNull(FILL_IN_RETRIES_MS) {
                    YtMusicRepository.moreSongs(token).getOrNull()
                } ?: return@launch
                currentCoroutineContext().ensureActive()
                val stack = _detailStack.value
                if (stack.none { it.browseId == browseId }) return@launch
                var progressed = false
                val updated = stack.map { current ->
                    if (current.browseId != browseId) return@map current
                    val existing = (current.songs as? UiState.Success)?.data ?: return@map current
                    val known = existing.mapTo(HashSet()) { it.contextEntryKey() }
                    val added = fetched.songs
                        .filter { known.add(it.contextEntryKey()) }
                        .withArtwork(artworkFallback)
                    val knownVideoIds = (existing + added).mapTo(HashSet()) { it.videoId }
                    val knownSuggested = current.suggestedSongs.mapTo(HashSet()) { it.videoId }
                    val addedSuggested = fetched.suggested
                        .filter { it.videoId !in knownVideoIds && knownSuggested.add(it.videoId) }
                        .withArtwork(artworkFallback)
                    if (added.isEmpty() && addedSuggested.isEmpty()) return@map current
                    progressed = true
                    current.copy(
                        songs = UiState.Success(existing + added),
                        suggestedSongs = current.suggestedSongs + addedSuggested,
                        continuation = fetched.continuation,
                    )
                }
                if (!progressed) return@launch
                _detailStack.value = updated
                next = fetched.continuation
            }
        }.also { job ->
            job.invokeOnCompletion {
                if (fillInJobs[browseId] === job) fillInJobs.remove(browseId)
            }
        }
    }

    private fun applyBoundedContextSnapshot(snapshot: BoundedContextRequests.Snapshot) {
        val browseId = snapshot.request.source.id ?: return
        val stack = _detailStack.value
        val index = stack.indexOfLast { it.browseId == browseId }
        if (index < 0) return
        val page = stack[index]
        if (page.type != BrowseType.ALBUM && page.type != BrowseType.PLAYLIST) return
        if (snapshot.serviceOwned) {
            if (snapshot.continuationToken != null) fillInJobs.remove(browseId)?.cancel()
        } else if (snapshot.released && snapshot.continuationToken != null &&
            fillInJobs[browseId]?.isActive != true
        ) {
            fillIn(browseId, snapshot.continuationToken, page.thumbnailUrl)
        }
        val existing = (page.songs as? UiState.Success)?.data ?: return
        val known = existing.mapTo(HashSet()) { it.contextEntryKey() }
        val added = snapshot.songs
            .filter { known.add(it.contextEntryKey()) }
            .withArtwork(page.thumbnailUrl)
        val continuation = if (snapshot.songs.size >= existing.size) snapshot.continuationToken else page.continuation
        if (added.isEmpty() && page.continuation == continuation) return
        _detailStack.value = stack.toMutableList().also {
            it[index] = page.copy(
                songs = UiState.Success(existing + added),
                continuation = continuation,
            )
        }
    }

    fun takePlaybackContext(browseId: String): DetailPage? {
        val stack = _detailStack.value
        val index = stack.indexOfLast { it.browseId == browseId }
        if (index < 0) return null
        val mirrored = BoundedContextRequests.snapshot.value
            ?.takeIf { it.request.source.id == browseId }
        if (mirrored != null) {
            applyBoundedContextSnapshot(mirrored)
            return _detailStack.value.getOrNull(index)
        }
        return stack[index]
    }

    private fun List<Song>.withArtwork(fallback: String?): List<Song> {
        if (fallback == null) return this
        return map { if (it.thumbnailUrl == null) it.copy(thumbnailUrl = fallback) else it }
    }

    fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType =
        Companion.browseTypeOf(browseId, fallback)

    fun collectSongs(
        browseId: String,
        artworkFallback: String? = null,
        onResult: (Result<List<Song>>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = when (val local = localPageState(browseId)) {
                is UiState.Success -> Result.success(local.data)
                is UiState.Error -> Result.failure(IllegalStateException(local.message))
                UiState.Loading -> Result.failure(IllegalStateException(text(R.string.no_tracks_here)))
                null -> YtMusicRepository.allSongs(browseId)
            }
            onResult(result.map { it.withArtwork(artworkFallback) })
        }
    }

    fun closeDetail(): Boolean {
        val stack = _detailStack.value
        if (stack.isEmpty()) return false
        _detailStack.value = stack.dropLast(1)
        navigator.onDetailStackShrunk(_detailStack.value.size)
        return true
    }

    fun loadChannels(force: Boolean = false) {
        if (!_signedIn.value) return
        if (_channelsLoading.value) return
        if (!force && _channels.value.isNotEmpty()) return
        viewModelScope.launch {
            _channelsLoading.value = true
            YtMusicRepository.accountChannels()
                .onSuccess {
                    _channels.value = it
                    persistDetectedProfiles(it)
                }
            _channelsLoading.value = false
        }
    }

    fun selectChannel(channel: AccountChannel) {
        val accountId = _activeAccountId.value ?: return
        val profile = YouTubeProfile(
            profileId = profileId(channel.pageId, channel.dataSyncId, channel.name),
            name = channel.name, handle = channel.subtitle, avatar = channel.thumbnailUrl,
            pageId = channel.pageId, dataSyncId = channel.dataSyncId,
            isBrandAccount = channel.pageId != null,
        )
        selectProfile(accountId, profile.profileId, profile)
    }

    fun onWebSession(
        session: CapturedSession,
        mode: WebSessionMode,
        onComplete: (Boolean) -> Unit = {},
    ) {
        if (!session.loggedIn) {
            onComplete(false)
            return
        }
        val oldAccountId = _activeAccountId.value
        val oldProfileId = _activeProfileId.value
        viewModelScope.launch {
            Innertube.cookie = session.cookie
            Innertube.adoptSessionScope(
                pageId = session.pageId,
                dataSyncId = session.dataSyncId,
                authUser = session.authUser,
                visitorData = session.visitorData,
                clientVersion = session.clientVersion,
                loggedIn = true,
            )
            Innertube.selectChannel(session.pageId, session.dataSyncId, session.authUser)

            val account = withTimeoutOrNull(20_000L) {
                var result = YtMusicRepository.account()
                if (result.isFailure) {
                    delay(750L)
                    result = YtMusicRepository.account()
                }
                result.getOrNull()
            }
            if (account == null) {
                restoreActiveSession(oldAccountId, oldProfileId)
                onComplete(false)
                return@launch
            }

            val accountId = when (mode) {
                WebSessionMode.SWITCH_CHANNEL -> oldAccountId
                WebSessionMode.SIGN_IN -> authStore.sessions.firstOrNull {
                    account.email.isNotBlank() && it.email.equals(account.email, ignoreCase = true)
                }?.accountId ?: sessionId(session.cookie, null)
            }
            if (accountId == null) {
                restoreActiveSession(oldAccountId, oldProfileId)
                onComplete(false)
                return@launch
            }
            val previous = authStore.sessions.firstOrNull { it.accountId == accountId }
            val selectedProfileId = profileId(session.pageId, session.dataSyncId, account.name)
            val profile = YouTubeProfile(
                profileId = selectedProfileId,
                name = account.name,
                handle = account.email,
                avatar = account.thumbnailUrl,
                pageId = session.pageId,
                dataSyncId = session.dataSyncId,
                authUser = session.authUser,
                isBrandAccount = session.pageId != null,
            )
            val hasRealIdentity = profile.pageId != null || profile.dataSyncId != null
            val profiles = previous?.profiles.orEmpty().filterNot { known ->
                known.profileId == profile.profileId ||
                    (hasRealIdentity && known.profileId.startsWith("profile:"))
            } + profile
            val stored = GoogleAccountSession(
                accountId = accountId,
                cookie = session.cookie,
                name = account.name,
                email = account.email,
                profiles = profiles,
                activeProfileId = profile.profileId,
            )

            val wasSignedIn = _signedIn.value
            if (wasSignedIn) cacheCurrentListener()
            authStore.upsertSession(stored)
            authStore.cookie = session.cookie
            _googleAccounts.value = authStore.sessions
            _activeAccountId.value = accountId
            _activeProfileId.value = profile.profileId
            _selectedChannelKey.value = profile.profileId
            _selectedChannelName.value = account.name
            _account.value = account
            _channels.value = emptyList()
            _signedIn.value = true

            StreamResolver.onSessionChanged()
            if (wasSignedIn) clearListenerState()
            reloadForAccount()
            loadChannels(force = true)
            onComplete(true)
        }
    }

    private fun restoreActiveSession(accountId: String?, selectedProfileId: String?) {
        val account = authStore.sessions.firstOrNull { it.accountId == accountId }
        val profile = account?.profiles?.firstOrNull { it.profileId == selectedProfileId }
        Innertube.cookie = account?.cookie
        Innertube.selectChannel(profile?.pageId, profile?.dataSyncId, profile?.authUser)
    }

    fun selectProfile(accountId: String, selectedProfileId: String, supplied: YouTubeProfile? = null) {
        val source = _googleAccounts.value.firstOrNull { it.accountId == accountId } ?: return
        val profile = supplied ?: source.profiles.firstOrNull { it.profileId == selectedProfileId } ?: return
        if (accountId == _activeAccountId.value && profile.profileId == _activeProfileId.value) return
        cacheCurrentListener()
        val index = source.profiles.indexOfFirst { it.profileId == profile.profileId }
        val updatedProfiles = if (index >= 0) {
            source.profiles.toMutableList().apply { set(index, profile) }
        } else {
            source.profiles + profile
        }
        val updated = source.copy(
            profiles = updatedProfiles,
            activeProfileId = profile.profileId,
        )
        authStore.upsertSession(updated)
        authStore.select(accountId, profile.profileId)
        _googleAccounts.value = authStore.sessions
        _activeAccountId.value = accountId
        _activeProfileId.value = profile.profileId
        authStore.cookie = updated.cookie
        Innertube.cookie = updated.cookie
        Innertube.selectChannel(profile.pageId, profile.dataSyncId, profile.authUser)
        _selectedChannelKey.value = profile.profileId
        _selectedChannelName.value = profile.name
        StreamResolver.onSessionChanged()
        clearListenerState(restoreCached = true)
        reloadForAccount()
    }

    fun stepProfile(forward: Boolean): Boolean {
        val target = adjacentProfile(_googleAccounts.value, _activeAccountId.value, _activeProfileId.value, forward)
            ?: return false
        selectProfile(target.first, target.second)
        return true
    }

    fun removeAccount(accountId: String) {
        val fallback = authStore.removeAccount(accountId)
        forgetListenerCache(accountId)
        _googleAccounts.value = authStore.sessions
        if (fallback == null) { signOut(); return }
        selectProfile(fallback.accountId, fallback.activeProfileId ?: fallback.profiles.firstOrNull()?.profileId ?: return)
    }

    fun switchAccount(targetAccountId: String) {
        if (targetAccountId.isBlank() || targetAccountId == _activeAccountId.value) return
        val target = authStore.sessions.firstOrNull { it.accountId == targetAccountId } ?: return
        if (target.profiles.isEmpty()) return
        viewModelScope.launch {
            _accountSwitching.value = true
            val from = _activeAccountId.value
            authStore.beginTransition(from, targetAccountId)
            try {
                if (from != null) {
                    runCatching { app.ciel.haze.data.listentogether.ListenTogether.leaveParty() }
                    cacheCurrentListener()
                    clearListenerState()
                    BrowserSession.clearGoogleCookies()
                }
                val session = authStore.sessions.first { it.accountId == targetAccountId }
                val profile = session.profiles.firstOrNull { it.profileId == session.activeProfileId }
                    ?: session.profiles.firstOrNull()
                if (profile == null) {
                    return@launch
                }
                authStore.upsertSession(session.copy(activeProfileId = profile.profileId), activate = false)
                authStore.select(targetAccountId, profile.profileId)
                _googleAccounts.value = authStore.sessions
                _activeAccountId.value = targetAccountId
                _activeProfileId.value = profile.profileId
                authStore.cookie = session.cookie
                Innertube.cookie = session.cookie
                Innertube.selectChannel(profile.pageId, profile.dataSyncId, profile.authUser)
                _selectedChannelKey.value = profile.profileId
                _selectedChannelName.value = profile.name
                _signedIn.value = AuthStore.hasApiSid(session.cookie)
                StreamResolver.onSessionChanged()
                clearListenerState(restoreCached = true)
                reloadForAccount()
                authStore.clearTransition()
            } catch (e: Throwable) {
                android.util.Log.e("Ciel", "account switch to $targetAccountId failed: ${e.message}")
            } finally {
                _accountSwitching.value = false
            }
        }
    }

    private fun recoverPendingAccountTransition() {
        val transition = authStore.pendingTransition() ?: return
        if (app.ciel.haze.auth.AccountTransitionRules.shouldClear(transition, _activeAccountId.value)) {
            authStore.clearTransition()
            return
        }
        val available = authStore.sessions.map { it.accountId }.toSet()
        viewModelScope.launch {
            when {
                app.ciel.haze.auth.AccountTransitionRules.isRecoverable(transition, available) -> {
                    switchAccount(transition.to)
                }
                app.ciel.haze.auth.AccountTransitionRules.rollbackTarget(transition, available) != null -> {
                    val source = transition.from
                    authStore.clearTransition()
                    if (source != null && source in available) switchAccount(source)
                }
                else -> authStore.clearTransition()
            }
        }
    }

    private fun persistDetectedProfiles(channels: List<AccountChannel>) {
        val accountId = _activeAccountId.value ?: return
        val current = authStore.sessions.firstOrNull { it.accountId == accountId } ?: return
        val detected = channels.map { channel -> YouTubeProfile(
            profileId(channel.pageId, channel.dataSyncId, channel.name), channel.name, channel.subtitle,
            channel.thumbnailUrl, channel.pageId, channel.dataSyncId,
            isBrandAccount = channel.pageId != null,
        ) }
        val stalePlaceholder = if (detected.isEmpty()) emptySet() else current.profiles
            .filter { it.profileId.startsWith("profile:") }
            .map { it.profileId }
            .toSet()
        val profiles = (current.profiles.filter { known ->
            known.profileId !in stalePlaceholder && detected.none { it.profileId == known.profileId }
        } + detected)
        val selected = when {
            current.activeProfileId != null && current.activeProfileId !in stalePlaceholder -> current.activeProfileId
            current.activeProfileId in stalePlaceholder -> detected.singleOrNull()?.profileId
            else -> null
        } ?: profiles.firstOrNull()?.profileId
        authStore.upsertSession(current.copy(profiles = profiles, activeProfileId = selected), activate = false)
        _googleAccounts.value = authStore.sessions
    }

    private fun cacheCurrentListener() {
        val key = listenerKey() ?: return
        listenerCache[key] = ListenerSnapshot(
            _account.value, _library.value, _history.value, _playlists.value, _playlistOwned.value,
        )
    }

    private fun listenerKey(): String? = _activeAccountId.value?.let { accountId ->
        _activeProfileId.value?.let { profileId -> listenerCacheKey(accountId, profileId) }
    }

    private fun forgetListenerCache(accountId: String) {
        listenerCache.keys -= listenerCacheKeysOf(listenerCache.keys, accountId)
    }

    private fun clearListenerState(restoreCached: Boolean = false) {
        _account.value = null
        likedSyncJob?.cancel()
        LikeState.clear()
        _playlistsLoading.value = false
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        _library.value = UiState.Loading
        _history.value = UiState.Loading
        if (restoreCached) listenerCache[listenerKey()]?.let { cached ->
            _account.value = cached.account
            _library.value = cached.library
            _history.value = cached.history
            _playlists.value = cached.playlists
            _playlistOwned.value = cached.owned
        }
    }

    private fun reloadForAccount() {
        viewModelScope.launch {
            Innertube.ensureSessionScope()
            loadHome()
            loadLibrary()
            loadAccount()
            loadPlaylists()
        }
    }

    fun signOut() {
        val current = _activeAccountId.value
        if (current != null && authStore.sessions.size > 1) {
            removeAccount(current)
            return
        }
        viewModelScope.launch { runCatching { app.ciel.haze.data.listentogether.ListenTogether.leaveParty() } }
        authStore.signOut()
        listenerCache.clear()
        app.ciel.haze.data.GuestLibrary.forgetShelves()
        Innertube.cookie = null
        StreamResolver.onSessionChanged()
        _signedIn.value = false
        _account.value = null
        Innertube.selectChannel(null, null)
        _channels.value = emptyList()
        _selectedChannelKey.value = null
        _selectedChannelName.value = null
        _googleAccounts.value = emptyList()
        _activeAccountId.value = null
        _activeProfileId.value = null
        _library.value = UiState.Loading
        likedSyncJob?.cancel()
        LikeState.clear()
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        loadHome()
    }

    private fun Throwable.friendly(): String = when {
        this is YtMusicRepository.YouTubeOffException -> text(R.string.youtube_off_feed)
        message?.contains("resolve host", true) == true ||
            message?.contains("Unable to resolve", true) == true -> text(R.string.no_internet_connection)
        message?.contains("401") == true || message?.contains("403") == true ->
            text(R.string.youtube_request_rejected)
        else -> message ?: text(R.string.something_went_wrong)
    }

    private fun text(id: Int): String = getApplication<Application>().getString(id)

    private fun text(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)
}

private val FILL_IN_RETRIES_MS = longArrayOf(2_000L, 5_000L, 15_000L)

internal suspend fun <T : Any> retryingOrNull(waitsMs: LongArray, attempt: suspend () -> T?): T? {
    attempt()?.let { return it }
    for (wait in waitsMs) {
        delay(wait)
        attempt()?.let { return it }
    }
    return null
}

internal fun listenerCacheKey(accountId: String, profileId: String): String = "$accountId:$profileId"

internal fun listenerCacheKeysOf(keys: Collection<String>, accountId: String): List<String> =
    keys.filter { key -> key.startsWith("$accountId:") }

internal fun lyricsLookupKey(
    videoId: String,
    sources: Set<LyricsSource>,
    order: List<LyricsSource>,
    prioritizeSyllableSync: Boolean,
): List<Any> = listOf(videoId, sources, order, prioritizeSyllableSync)

internal fun playlistImportBatches(videoIds: List<String>): List<List<String>> =
    videoIds.distinct().chunked(50)

/** How saving a playlist went. [refused]: signed in, and YouTube Music wouldn't make it. */
data class PlaylistSave(
    val browseId: String?,
    val title: String,
    val savedLocally: Boolean,
    val refused: Boolean = false,
    val unsaved: Int = 0,
)

/** Adds each batch in turn and returns how many songs weren't taken. */
internal suspend fun addBatches(batches: List<List<String>>, add: suspend (List<String>) -> Boolean): Int =
    batches.sumOf { if (add(it)) 0 else it.size }
