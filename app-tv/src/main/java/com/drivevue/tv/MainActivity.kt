package com.drivevue.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueTheme
import com.drivevue.feature.authentication.ui.TvAuthState
import com.drivevue.feature.authentication.ui.TvAuthViewModel
import com.drivevue.feature.details.MovieDetailsScreen
import com.drivevue.feature.details.MovieDetailsViewModel
import com.drivevue.feature.home.HomeScreen
import com.drivevue.feature.home.HomeViewModel
import com.drivevue.feature.playback.data.DriveMediaDataSourceFactory
import com.drivevue.feature.playback.data.WatchProgressTracker
import com.drivevue.feature.playback.player.ExoPlayerPlaybackEngine
import com.drivevue.feature.playback.presentation.PlaybackScreen
import com.drivevue.feature.playback.presentation.PlaybackViewModel
import com.drivevue.feature.search.SearchScreen
import com.drivevue.feature.search.SearchViewModel
import com.drivevue.tv.navigation.TvDestination
import com.drivevue.tv.sync.DriveSyncScheduler
import com.drivevue.tv.ui.login.TvLoginScreen
import com.drivevue.tv.ui.settings.TvSettingsScreen
import com.drivevue.tv.ui.splash.TvSplashScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var authViewModel: TvAuthViewModel
    private lateinit var homeViewModel: HomeViewModel
    private lateinit var searchViewModel: SearchViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as DriveVueTvApp
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(TvAuthViewModel::class.java) -> TvAuthViewModel(
                        secureTokenStorage = app.secureTokenStorage,
                        tokenBrokerServer = app.tokenBrokerServer,
                        tokenRevocationManager = app.tokenRevocationManager
                    ) as T

                    modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                        driveRepository = app.driveRepository,
                        driveFileDao = app.database.driveFileDao(),
                        metadataRepository = app.metadataRepository,
                        watchProgressDao = app.database.watchProgressDao(),
                        networkMonitor = app.networkMonitor
                    ) as T

                    modelClass.isAssignableFrom(SearchViewModel::class.java) -> SearchViewModel(
                        driveFileDao = app.database.driveFileDao(),
                        metadataRepository = app.metadataRepository,
                        watchProgressDao = app.database.watchProgressDao()
                    ) as T

                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }

        val provider = ViewModelProvider(this, factory)
        authViewModel = provider[TvAuthViewModel::class.java]
        homeViewModel = provider[HomeViewModel::class.java]
        searchViewModel = provider[SearchViewModel::class.java]

        setContent {
            DriveVueTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DriveVueDarkBg
                ) {
                    val backStack = remember { mutableStateListOf<TvDestination>(TvDestination.Splash) }
                    val current = backStack.lastOrNull() ?: TvDestination.Splash
                    val authState by authViewModel.uiState.collectAsState()
                    val homeState by homeViewModel.uiState.collectAsState()
                    val searchState by searchViewModel.uiState.collectAsState()
                    val scope = rememberCoroutineScope()

                    fun replaceRoot(destination: TvDestination) {
                        backStack.clear()
                        backStack.add(destination)
                    }

                    fun navigate(destination: TvDestination) {
                        if (backStack.lastOrNull() != destination) {
                            backStack.add(destination)
                        }
                    }

                    fun popBack() {
                        if (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        } else {
                            finish()
                        }
                    }

                    BackHandler(enabled = current != TvDestination.Home && current != TvDestination.Pairing && current != TvDestination.Splash) {
                        popBack()
                    }

                    AnimatedContent(
                        targetState = current,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "drivevue_tv_navigation"
                    ) { destination ->
                        when (destination) {
                            is TvDestination.Splash -> {
                                TvSplashScreen(
                                    authState = authState,
                                    onAuthenticated = {
                                        DriveSyncScheduler.schedulePeriodicSync(app)
                                        homeViewModel.syncIfNeeded()
                                        replaceRoot(TvDestination.Home)
                                    },
                                    onUnpaired = {
                                        replaceRoot(TvDestination.Pairing)
                                    }
                                )
                            }

                            is TvDestination.Pairing -> {
                                TvLoginScreen(
                                    state = authState,
                                    onRefreshCode = { authViewModel.refreshCode() },
                                    onDisconnect = {
                                        scope.launch {
                                            DriveSyncScheduler.cancelScheduledSync(app)
                                            authViewModel.disconnect()
                                            app.driveRepository.clearLibrary()
                                            app.metadataRepository.clearMetadata()
                                            app.database.watchProgressDao().clearAll()
                                        }
                                    },
                                    onEnterLibrary = {
                                        DriveSyncScheduler.schedulePeriodicSync(app)
                                        homeViewModel.refreshLibrary()
                                        replaceRoot(TvDestination.Home)
                                    }
                                )
                            }

                            is TvDestination.Home -> {
                                LaunchedEffect(Unit) {
                                    homeViewModel.syncIfNeeded()
                                }
                                HomeScreen(
                                    state = homeState,
                                    onMovieClick = { item ->
                                        navigate(TvDestination.Details(item.driveFileId))
                                    },
                                    onPlayMovie = { item ->
                                        navigate(TvDestination.Playback(item.driveFileId))
                                    },
                                    onSearchClick = {
                                        navigate(TvDestination.Search)
                                    },
                                    onSettingsClick = {
                                        navigate(TvDestination.Settings)
                                    },
                                    onRescanClick = { discoverShared ->
                                        homeViewModel.refreshLibrary(discoverSharedDrivesExplicitly = discoverShared)
                                    },
                                    onRetryMetadataClick = {
                                        homeViewModel.retryMetadataSync(forceRefresh = false)
                                    },
                                    onReconnectAccountClick = {
                                        authViewModel.startPairingSession()
                                        replaceRoot(TvDestination.Pairing)
                                    }
                                )
                            }

                            is TvDestination.Details -> {
                                val detailsViewModel: MovieDetailsViewModel = viewModel(
                                    key = "details_${destination.driveFileId}",
                                    factory = object : ViewModelProvider.Factory {
                                        @Suppress("UNCHECKED_CAST")
                                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                            return MovieDetailsViewModel(
                                                driveFileId = destination.driveFileId,
                                                driveFileDao = app.database.driveFileDao(),
                                                metadataRepository = app.metadataRepository,
                                                watchProgressDao = app.database.watchProgressDao(),
                                                networkMonitor = app.networkMonitor
                                            ) as T
                                        }
                                    }
                                )
                                val detailsState by detailsViewModel.uiState.collectAsState()
                                MovieDetailsScreen(
                                    state = detailsState,
                                    onPlayClick = { item, startFromBeginning ->
                                        navigate(
                                            TvDestination.Playback(
                                                driveFileId = item.driveFileId,
                                                startFromBeginning = startFromBeginning
                                            )
                                        )
                                    },
                                    onBackClick = { popBack() },
                                    onOpenFixMatch = { detailsViewModel.openFixMatch() },
                                    onCloseFixMatch = { detailsViewModel.closeFixMatch() },
                                    onFixMatchQueryChange = { detailsViewModel.updateFixMatchQuery(it) },
                                    onSearchCandidates = { detailsViewModel.searchCandidates() },
                                    onSelectCandidate = { detailsViewModel.selectCandidate(it) },
                                    onResetManualMatch = { detailsViewModel.resetManualMatch() },
                                    onClearProgress = { detailsViewModel.clearWatchProgress() }
                                )
                            }

                            is TvDestination.Search -> {
                                SearchScreen(
                                    state = searchState,
                                    onQueryChange = { searchViewModel.updateQuery(it) },
                                    onGenreSelect = { searchViewModel.selectGenre(it) },
                                    onClearFilters = { searchViewModel.clearFilters() },
                                    onMovieClick = { item ->
                                        navigate(TvDestination.Details(item.driveFileId))
                                    },
                                    onBackClick = { popBack() }
                                )
                            }

                            is TvDestination.Settings -> {
                                val currentUser = when (val auth = authState) {
                                    is TvAuthState.Authenticated -> auth.user
                                    is TvAuthState.PairingSuccess -> auth.user
                                    else -> null
                                }
                                TvSettingsScreen(
                                    user = currentUser,
                                    homeState = homeState,
                                    isTmdbConfigured = app.isTmdbConfigured,
                                    onRescanMyDrive = {
                                        homeViewModel.refreshLibrary(discoverSharedDrivesExplicitly = false)
                                    },
                                    onScanSharedDrives = {
                                        homeViewModel.refreshLibrary(discoverSharedDrivesExplicitly = true)
                                    },
                                    onRefreshAllMetadata = {
                                        homeViewModel.retryMetadataSync(forceRefresh = true)
                                    },
                                    onDisconnectConfirmed = {
                                        scope.launch {
                                            DriveSyncScheduler.cancelScheduledSync(app)
                                            authViewModel.disconnect()
                                            app.driveRepository.clearLibrary()
                                            app.metadataRepository.clearMetadata()
                                            app.database.watchProgressDao().clearAll()
                                            replaceRoot(TvDestination.Pairing)
                                        }
                                    },
                                    onBackClick = { popBack() }
                                )
                            }

                            is TvDestination.Playback -> {
                                val playbackKey = "${destination.driveFileId}_${destination.startFromBeginning}"
                                val engine = remember(playbackKey) {
                                    val client = DriveMediaDataSourceFactory.createMediaOkHttpClient(app.driveTokenProvider)
                                    val dsFactory = DriveMediaDataSourceFactory.createDataSourceFactory(client)
                                    ExoPlayerPlaybackEngine(
                                        context = app,
                                        dataSourceFactory = dsFactory
                                    )
                                }
                                val playbackViewModel: PlaybackViewModel = viewModel(
                                    key = "playback_$playbackKey",
                                    factory = object : ViewModelProvider.Factory {
                                        @Suppress("UNCHECKED_CAST")
                                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                            return PlaybackViewModel(
                                                driveFileId = destination.driveFileId,
                                                startFromBeginning = destination.startFromBeginning,
                                                driveFileDao = app.database.driveFileDao(),
                                                metadataRepository = app.metadataRepository,
                                                watchProgressTracker = WatchProgressTracker(app.database.watchProgressDao()),
                                                tokenProvider = app.driveTokenProvider,
                                                playbackEngine = engine,
                                                networkMonitor = app.networkMonitor
                                            ) as T
                                        }
                                    }
                                )
                                val playbackState by playbackViewModel.uiState.collectAsState()
                                val lifecycleOwner = LocalLifecycleOwner.current

                                DisposableEffect(lifecycleOwner, playbackViewModel, engine) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                                            engine.pause()
                                            playbackViewModel.persistProgressBeforeExit()
                                        }
                                    }
                                    lifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose {
                                        lifecycleOwner.lifecycle.removeObserver(observer)
                                        playbackViewModel.persistProgressBeforeExit()
                                        engine.release()
                                    }
                                }

                                PlaybackScreen(
                                    state = playbackState,
                                    player = engine.exoPlayer,
                                    onTogglePlayPause = { playbackViewModel.togglePlayPause() },
                                    onSeekBackward = { playbackViewModel.seekBackward() },
                                    onSeekForward = { playbackViewModel.seekForward() },
                                    onSetSpeed = { playbackViewModel.setPlaybackSpeed(it) },
                                    onSelectAudioTrack = { g, t -> playbackViewModel.selectAudioTrack(g, t) },
                                    onSelectSubtitleTrack = { g, t -> playbackViewModel.selectSubtitleTrack(g, t) },
                                    onDisableSubtitles = { playbackViewModel.disableSubtitles() },
                                    onTogglePanel = { playbackViewModel.togglePanel(it) },
                                    onClosePanel = { playbackViewModel.closePanel() },
                                    onShowHud = { playbackViewModel.showHud() },
                                    onHideHud = { playbackViewModel.hideHud() },
                                    onRetry = { playbackViewModel.retryPlayback() },
                                    onReplay = { playbackViewModel.replayFromBeginning() },
                                    onReconnectAccount = {
                                        authViewModel.startPairingSession()
                                        replaceRoot(TvDestination.Pairing)
                                    },
                                    onBackClick = {
                                        playbackViewModel.persistProgressBeforeExit()
                                        popBack()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
