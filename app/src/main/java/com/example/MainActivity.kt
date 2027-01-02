package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppThemeMode
import com.example.model.Playlist
import com.example.ui.MainViewModel
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.AddToPlaylistSheet
import com.example.ui.screens.ArtistScreen
import com.example.ui.screens.AudioStudioDialog
import com.example.ui.screens.AutoPlaylistBuilderDialog
import com.example.ui.screens.CreatePlaylistDialog
import com.example.ui.screens.ExploreSpotifyScreen
import com.example.ui.screens.FullScreenPlayerDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportSpotifyDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.IsaiStreamTheme
import com.example.ui.theme.IsaiTheme
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object SearchRoute
@Serializable object LibraryRoute
@Serializable object ProfileRoute
@Serializable object ExploreRoute
@Serializable object PlaylistDetailRoute
@Serializable object ArtistDetailRoute

private data class TopTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val routeObj: Any,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as IsaiStreamApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }
            IsaiStreamTheme(darkTheme = useDarkTheme) {
                IsaiStreamRoot(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        volumeControlStream = AudioManager.STREAM_MUSIC
        viewModel.refreshDeviceVolume()
    }
}

@Composable
private fun IsaiStreamRoot(viewModel: MainViewModel) {
    val colors = IsaiTheme.colors
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val dspState by viewModel.dspState.collectAsStateWithLifecycle()
    val selectedPlaylist by viewModel.selectedPlaylist.collectAsStateWithLifecycle()
    val isLoadingPlaylist by viewModel.isLoadingPlaylist.collectAsStateWithLifecycle()
    val artistProfile by viewModel.artistProfile.collectAsStateWithLifecycle()
    val isLoadingArtist by viewModel.isLoadingArtist.collectAsStateWithLifecycle()

    val showFullPlayer by viewModel.showFullPlayer.collectAsStateWithLifecycle()
    val showDspStudio by viewModel.showDspStudio.collectAsStateWithLifecycle()
    val songForPlaylist by viewModel.songForPlaylistModal.collectAsStateWithLifecycle()
    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val showAutoMixModal by viewModel.showAutoMixModal.collectAsStateWithLifecycle()
    val showCreatePlaylistModal by viewModel.showCreatePlaylistModal.collectAsStateWithLifecycle()
    val showImportSpotifyModal by viewModel.showImportSpotifyModal.collectAsStateWithLifecycle()
    val isImportingSpotify by viewModel.isImportingSpotify.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.playback.setUiForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.playback.setUiForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.playback.setUiForeground(false)
        }
    }

    var pendingExportPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var askedNotifOnce by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* graceful whether granted or denied */ }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importLocalAudioFiles(uris)
    }

    val m3uExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val pl = pendingExportPlaylist
        if (uri != null && pl != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildM3UExportContent(pl).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.notify("Exported ${pl.name}.m3u")
            }
        }
        pendingExportPlaylist = null
    }

    val folderExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.exportAllOfflinePlaylistsToFolder(uri)
        }
    }

    LaunchedEffect(playback.isPlaying) {
        if (playback.isPlaying && !askedNotifOnce && Build.VERSION.SDK_INT >= 33) {
            askedNotifOnce = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val topTabs = remember {
        listOf(
            TopTabItem("Home", Icons.Rounded.Home, Icons.Outlined.Home, HomeRoute, "nav_home"),
            TopTabItem("Search", Icons.Rounded.Search, Icons.Outlined.Search, SearchRoute, "nav_search"),
            TopTabItem("Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, LibraryRoute, "nav_library"),
            TopTabItem("Profile", Icons.Rounded.Person, Icons.Outlined.Person, ProfileRoute, "nav_profile")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val hasMiniPlayer = playback.currentSong != null
    val bottomListPadding = if (hasMiniPlayer) 96.dp else 20.dp

    fun navigateTopTab(routeObj: Any) {
        navController.navigate(routeObj) {
            popUpTo<HomeRoute> { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openPlaylistScreen(playlist: Playlist) {
        viewModel.openLocalPlaylist(playlist)
        navController.navigate(PlaylistDetailRoute) { launchSingleTop = true }
    }

    fun openDirectoryPlaylistScreen(dirId: String) {
        viewModel.openDirectoryPlaylist(dirId)
        navController.navigate(PlaylistDetailRoute) { launchSingleTop = true }
    }

    fun openGlobalChartPlaylistScreen(dirId: String) {
        viewModel.openYouTubeDirectoryPlaylist(dirId)
        navController.navigate(PlaylistDetailRoute) { launchSingleTop = true }
    }

    fun openArtistScreen(artistName: String) {
        viewModel.openArtist(artistName)
        navController.navigate(ArtistDetailRoute) { launchSingleTop = true }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.navBarBg)
                            .navigationBarsPadding()
                    ) {
                        if (hasMiniPlayer) {
                            MiniPlayerBar(
                                playback = playback,
                                positionFlow = viewModel.playbackPositionMs,
                                dspActive = !dspState.masterBypass,
                                onExpand = { viewModel.setShowFullPlayer(true) },
                                onPrevious = { viewModel.playback.skipPrevious() },
                                onTogglePlay = { viewModel.playback.togglePlayPause() },
                                onNext = { viewModel.playback.skipNext() },
                                onOpenDsp = { viewModel.setShowDspStudio(true) },
                                modifier = Modifier
                                    .background(Color.Transparent)
                                    .padding(top = 4.dp, bottom = 6.dp)
                            )
                        }
                        HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                        NavigationBar(
                            containerColor = colors.navBarBg,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0)
                        ) {
                            topTabs.forEach { tab ->
                                val selected = when (tab.routeObj) {
                                    is HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                    is SearchRoute -> currentDest?.hasRoute<SearchRoute>() == true
                                    is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                    is ProfileRoute -> currentDest?.hasRoute<ProfileRoute>() == true
                                    else -> false
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab.routeObj) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            maxLines = 1,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.navSelected,
                                        selectedTextColor = colors.navSelected,
                                        unselectedIconColor = colors.navUnselected,
                                        unselectedTextColor = colors.navUnselected,
                                        indicatorColor = Color.Transparent
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = colors.navBarBg,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        topTabs.forEach { tab ->
                            val selected = when (tab.routeObj) {
                                is HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                is SearchRoute -> currentDest?.hasRoute<SearchRoute>() == true
                                is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                is ProfileRoute -> currentDest?.hasRoute<ProfileRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.routeObj) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.navSelected,
                                    selectedTextColor = colors.navSelected,
                                    unselectedIconColor = colors.navUnselected,
                                    unselectedTextColor = colors.navUnselected,
                                    indicatorColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                viewModel = viewModel,
                                bottomContentPadding = bottomListPadding,
                                onOpenPlaylist = ::openPlaylistScreen,
                                onOpenDirectoryPlaylist = ::openDirectoryPlaylistScreen,
                                onOpenGlobalChartPlaylist = ::openGlobalChartPlaylistScreen,
                                onOpenArtist = ::openArtistScreen,
                                onNavigateSearch = { navigateTopTab(SearchRoute) },
                                onNavigateExplore = {
                                    navController.navigate(ExploreRoute) { launchSingleTop = true }
                                },
                                onNavigateLibrary = { navigateTopTab(LibraryRoute) }
                            )
                        }

                        composable<SearchRoute> {
                            SearchScreen(
                                viewModel = viewModel,
                                bottomContentPadding = bottomListPadding,
                                onOpenArtist = ::openArtistScreen,
                                onOpenSpotifyDirectory = {
                                    navController.navigate(ExploreRoute) { launchSingleTop = true }
                                },
                                onOpenGlobalChart = ::openGlobalChartPlaylistScreen,
                                onOpenSearchPlaylist = { pl ->
                                    viewModel.openPlaylistFromSearch(pl)
                                    navController.navigate(PlaylistDetailRoute) { launchSingleTop = true }
                                }
                            )
                        }

                        composable<LibraryRoute> {
                            LibraryScreen(
                                viewModel = viewModel,
                                bottomContentPadding = bottomListPadding,
                                onOpenPlaylist = ::openPlaylistScreen,
                                onOpenLikedPlaylist = {
                                    viewModel.openLikedPlaylist()
                                    navController.navigate(PlaylistDetailRoute) { launchSingleTop = true }
                                },
                                onPickLocalAudioFiles = {
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onOpenArtist = ::openArtistScreen,
                                onExportM3U = { exportTarget ->
                                    pendingExportPlaylist = exportTarget
                                    val safeName = exportTarget.name.replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                                    m3uExportLauncher.launch("$safeName.m3u")
                                },
                                onSaveAllOfflineLocal = {
                                    folderExportLauncher.launch(null)
                                }
                            )
                        }

                        composable<ProfileRoute> {
                            ProfileScreen(
                                viewModel = viewModel,
                                bottomContentPadding = bottomListPadding,
                                onOpenExploreDirectory = {
                                    navController.navigate(ExploreRoute) { launchSingleTop = true }
                                },
                                onPickLocalAudioFiles = {
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                }
                            )
                        }

                        composable<ExploreRoute> {
                            ExploreSpotifyScreen(
                                viewModel = viewModel,
                                bottomContentPadding = bottomListPadding,
                                onBack = { navController.popBackStack() },
                                onOpenDirectoryPlaylist = ::openDirectoryPlaylistScreen,
                                onOpenPlaylist = ::openPlaylistScreen
                            )
                        }

                        composable<PlaylistDetailRoute> {
                            val pl = selectedPlaylist
                            if (pl != null) {
                                PlaylistDetailScreen(
                                    playlist = pl,
                                    isLoading = isLoadingPlaylist,
                                    viewModel = viewModel,
                                    bottomContentPadding = bottomListPadding,
                                    onBack = { navController.popBackStack() },
                                    onOpenArtist = ::openArtistScreen,
                                    onExportM3U = { exportTarget ->
                                        pendingExportPlaylist = exportTarget
                                        val safeName = exportTarget.name.replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                                        m3uExportLauncher.launch("$safeName.m3u")
                                    }
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }

                        composable<ArtistDetailRoute> {
                            ArtistScreen(
                                profile = artistProfile,
                                isLoading = isLoadingArtist,
                                viewModel = viewModel,
                                bottomContentPadding = bottomListPadding,
                                onBack = { navController.popBackStack() },
                                onOpenArtist = ::openArtistScreen
                            )
                        }
                    }

                    if (useRail && hasMiniPlayer) {
                        MiniPlayerBar(
                            playback = playback,
                            positionFlow = viewModel.playbackPositionMs,
                            dspActive = !dspState.masterBypass,
                            onExpand = { viewModel.setShowFullPlayer(true) },
                            onPrevious = { viewModel.playback.skipPrevious() },
                            onTogglePlay = { viewModel.playback.togglePlayPause() },
                            onNext = { viewModel.playback.skipNext() },
                            onOpenDsp = { viewModel.setShowDspStudio(true) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(12.dp)
                        )
                    }
                }
            }
        }
    }

    if (showFullPlayer) {
        FullScreenPlayerDialog(
            viewModel = viewModel,
            onDismiss = { viewModel.setShowFullPlayer(false) },
            onOpenDspStudio = { viewModel.setShowDspStudio(true) },
            onOpenArtist = { artistName -> openArtistScreen(artistName) }
        )
    }

    if (showDspStudio) {
        AudioStudioDialog(
            viewModel = viewModel,
            onDismiss = { viewModel.setShowDspStudio(false) }
        )
    }

    songForPlaylist?.let { targetSong ->
        AddToPlaylistSheet(
            song = targetSong,
            customPlaylists = customPlaylists,
            onSelectPlaylist = { pl -> viewModel.addSongToPlaylist(pl, targetSong) },
            onCreateNewWithSong = { name -> viewModel.createCustomPlaylist(name, targetSong) },
            onDismiss = { viewModel.setSongForPlaylistModal(null) }
        )
    }

    if (showCreatePlaylistModal) {
        CreatePlaylistDialog(
            onConfirm = { name -> viewModel.createCustomPlaylist(name) },
            onDismiss = { viewModel.setShowCreatePlaylistModal(false) }
        )
    }

    if (showAutoMixModal) {
        AutoPlaylistBuilderDialog(
            onGenerate = { name, mood, composer, era, query ->
                viewModel.generateAutoMix(name, mood, composer, era, query) { created ->
                    openPlaylistScreen(created)
                }
            },
            onDismiss = { viewModel.setShowAutoMixModal(false) }
        )
    }

    if (showImportSpotifyModal) {
        ImportSpotifyDialog(
            isLoading = isImportingSpotify,
            onImport = { link ->
                viewModel.importSpotifyPlaylist(link) { imported ->
                    openPlaylistScreen(imported)
                }
            },
            onDismiss = { viewModel.setShowImportSpotifyModal(false) }
        )
    }
}
