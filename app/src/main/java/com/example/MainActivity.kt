package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.expense.ExpenseCatalog
import com.example.data.model.AppThemeMode
import com.example.ui.MainViewModel
import com.example.ui.components.ActiveLiveMapHost
import com.example.ui.components.AreaPickerBottomSheet
import com.example.ui.components.MenuPreferencesSheet
import com.example.ui.components.NetworkConnectivityBanner
import com.example.ui.components.ObscuraPersistentProgressBar
import com.example.ui.components.OfflineCacheDetailSheet
import com.example.ui.components.QuickToolsSheet
import com.example.ui.components.WelcomeOnboardingDialog
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.ItineraryScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.PackingListScreen
import com.example.ui.screens.PlaceDetailScreen
import com.example.ui.screens.ScoutLabScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TourModeScreen
import com.example.ui.screens.TravelNotesScreen
import com.example.ui.screens.TripStoryStudioScreen
import com.example.ui.theme.RoamScoutTheme

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private const val ROUTE_EXPLORE = "explore"
private const val ROUTE_MAP = "map"
private const val ROUTE_PLAN = "plan"
private const val ROUTE_PACKING = "packing"
private const val ROUTE_EXPENSES = "expenses"
private const val ROUTE_NOTES = "notes"
private const val ROUTE_SCOUT = "scout"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_TOUR = "tour"
private const val ROUTE_STORY = "story/{sessionId}"
private const val ROUTE_PLACE_DETAIL = "place/{placeId}"

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            viewModel.handleIncomingMapsIntent(intent)
            viewModel.consumeDeepLink(intent)
        }
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val darkTheme = when (prefs.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            androidx.compose.runtime.DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { darkTheme }
                )
                onDispose {}
            }
            RoamScoutTheme(darkTheme = darkTheme) {
                RoamScoutRoot(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.enterForegroundLiveMap()
    }

    override fun onStop() {
        viewModel.exitForegroundLiveMap()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshConnectivity()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingMapsIntent(intent)
        viewModel.consumeDeepLink(intent)
    }
}

@Composable
fun RoamScoutRoot(
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val scoutProgress by viewModel.scoutProgress.collectAsStateWithLifecycle()
    val tileCacheProgress by viewModel.tileCacheProgress.collectAsStateWithLifecycle()
    val filteredPlaces by viewModel.filteredPlaces.collectAsStateWithLifecycle()
    val activeAreaPlaces by viewModel.activeAreaPlaces.collectAsStateWithLifecycle()
    val allPlaces by viewModel.allPlaces.collectAsStateWithLifecycle()
    val areaSummary by viewModel.areaSummary.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedSort by viewModel.selectedSort.collectAsStateWithLifecycle()
    val pendingDeepLink by viewModel.pendingDeepLink.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val areaSuggestions by viewModel.areaSuggestions.collectAsStateWithLifecycle()
    val isSearchingArea by viewModel.isSearchingArea.collectAsStateWithLifecycle()
    val cachedAreas by viewModel.cachedAreas.collectAsStateWithLifecycle()
    val allSummaries by viewModel.allSummaries.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val totalPlaces by viewModel.totalPlacesCount.collectAsStateWithLifecycle()
    val totalMenus by viewModel.totalMenusCount.collectAsStateWithLifecycle()
    val totalReviews by viewModel.totalReviewsCount.collectAsStateWithLifecycle()
    val tileCacheBytes by viewModel.tileCacheBytes.collectAsStateWithLifecycle()
    val remoteProbeStatus by viewModel.remoteProbeStatus.collectAsStateWithLifecycle()
    val allTrips by viewModel.allTrips.collectAsStateWithLifecycle()
    val activeTrip by viewModel.activeTrip.collectAsStateWithLifecycle()
    val selectedDayIndex by viewModel.selectedDayIndex.collectAsStateWithLifecycle()
    val activeTripItems by viewModel.activeTripItems.collectAsStateWithLifecycle()
    val scheduledPlaceIds by viewModel.scheduledPlaceIds.collectAsStateWithLifecycle()
    val activePackingItems by viewModel.activePackingItems.collectAsStateWithLifecycle()
    val packingSuggestions by viewModel.packingSuggestions.collectAsStateWithLifecycle()
    val activeExpenses by viewModel.activeExpenses.collectAsStateWithLifecycle()
    val activeTripMembers by viewModel.activeTripMembers.collectAsStateWithLifecycle()
    val activeTollCheckpoints by viewModel.activeTollCheckpoints.collectAsStateWithLifecycle()
    val activeTollCrossings by viewModel.activeTollCrossings.collectAsStateWithLifecycle()
    val isScanningTolls by viewModel.isScanningTolls.collectAsStateWithLifecycle()
    val lastAutoTollCrossing by viewModel.lastAutoTollCrossing.collectAsStateWithLifecycle()
    val currencyRates by viewModel.currencyRates.collectAsStateWithLifecycle()
    val activeTravelNotes by viewModel.activeTravelNotes.collectAsStateWithLifecycle()
    val weatherForecast by viewModel.weatherForecast.collectAsStateWithLifecycle()
    val isRefreshingWeather by viewModel.isRefreshingWeather.collectAsStateWithLifecycle()
    val tourUiState by viewModel.tourUiState.collectAsStateWithLifecycle()
    val tourSessions by viewModel.tourSessions.collectAsStateWithLifecycle()
    val upcomingPitStops by viewModel.upcomingPitStops.collectAsStateWithLifecycle()
    val liveNearbyItems by viewModel.liveNearbyItems.collectAsStateWithLifecycle()
    val masterSuggestions by viewModel.masterSuggestions.collectAsStateWithLifecycle()
    val storyRenderProgress by viewModel.storyRenderProgress.collectAsStateWithLifecycle()
    val storyRenderStatus by viewModel.storyRenderStatus.collectAsStateWithLifecycle()
    val isRenderingStoryMedia by viewModel.isRenderingStoryMedia.collectAsStateWithLifecycle()

    var showAreaPicker by rememberSaveable { mutableStateOf(false) }
    var showOfflineCacheSheet by rememberSaveable { mutableStateOf(false) }
    var showMenuPrefsSheet by rememberSaveable { mutableStateOf(false) }
    var showToolsSheet by rememberSaveable { mutableStateOf(false) }
    var pendingOnboardDiet by remember { mutableStateOf(emptySet<String>()) }
    var pendingOnboardAvoid by remember { mutableStateOf(emptySet<String>()) }
    var pendingOnboardSpice by rememberSaveable { mutableStateOf("Any") }
    var hasLocPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val grantedNow = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (grantedNow && !hasLocPerm) {
                    hasLocPerm = true
                    viewModel.restartForegroundLivePreview()
                } else {
                    hasLocPerm = grantedNow
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingDeepLink?.nonce) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        if (!link.placeId.isNullOrBlank()) {
            val encoded = Uri.encode(link.placeId)
            navController.navigate("place/$encoded")
        } else if (link.tab == ROUTE_PLAN) {
            navController.navigate(ROUTE_PLAN) { launchSingleTop = true }
        }
        viewModel.clearPendingDeepLink()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        hasLocPerm = granted
        if (!prefs.onboardingDone) {
            viewModel.completeOnboardingAndDiscover(
                useLocation = granted,
                foodSpecs = pendingOnboardDiet,
                avoidTags = pendingOnboardAvoid,
                spicePreference = pendingOnboardSpice
            )
        } else if (granted) {
            viewModel.restartForegroundLivePreview()
            viewModel.useRecentLocationAndScan()
        }
    }

    fun requestLocationOrRun(onAlreadyGranted: () -> Unit) {
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (coarse == PackageManager.PERMISSION_GRANTED || fine == PackageManager.PERMISSION_GRANTED) {
            hasLocPerm = true
            onAlreadyGranted()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            if (msg.contains("Location (GPS) is turned off", ignoreCase = true)) {
                val res = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = "Turn On"
                )
                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    com.example.data.remote.GoogleMapsIntentHelper.openDeviceLocationSettings(context)
                }
            } else {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // Simplified 3-tab primary navigation ("one window, one page, one clear option");
    // Scout Lab is 1-tap from the persistent Obscura bar, and Settings + Cache + Tools live in QuickToolsSheet.
    val navTabs = remember {
        listOf(
            NavTab(ROUTE_EXPLORE, "Explore", Icons.Rounded.Explore, Icons.Outlined.Explore),
            NavTab(ROUTE_MAP, "Live Map", Icons.Rounded.Map, Icons.Outlined.Map),
            NavTab(ROUTE_PLAN, "Trip", Icons.AutoMirrored.Rounded.EventNote, Icons.AutoMirrored.Outlined.EventNote)
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_EXPLORE
    val showChrome = currentRoute in navTabs.map { it.route }

    if (showToolsSheet) {
        val activePrefCount = prefs.activeFoodSpecs.size + prefs.avoidTags.size + prefs.preferredCuisines.size +
            (if (prefs.spicePreference != "Any") 1 else 0) +
            (if (prefs.pricePreference != "Any") 1 else 0) +
            (if (prefs.customFoodKeyword.isNotBlank()) 1 else 0)
        QuickToolsSheet(
            cachedAreasCount = cachedAreas.size,
            storedSummariesCount = allSummaries.size,
            totalPlaces = totalPlaces,
            activePrefCount = activePrefCount,
            expensesCount = activeExpenses.size,
            packingLabel = if (activePackingItems.isNotEmpty()) "${activePackingItems.count { it.isPacked }}/${activePackingItems.size} packed" else "",
            notesCount = activeTravelNotes.size,
            tourActive = tourUiState.isRecording,
            tourStoriesCount = tourSessions.size,
            isOfflineMode = prefs.offlineMode,
            onDismiss = { showToolsSheet = false },
            onOpenTourMode = { navController.navigate(ROUTE_TOUR) },
            onOpenStories = {
                val latest = tourSessions.firstOrNull()
                if (latest != null) navController.navigate("story/${latest.id}")
                else navController.navigate(ROUTE_TOUR)
            },
            onOpenCacheDetails = { showOfflineCacheSheet = true },
            onOpenMenuPrefs = { showMenuPrefsSheet = true },
            onOpenExpenses = { navController.navigate(ROUTE_EXPENSES) },
            onOpenPacking = { navController.navigate(ROUTE_PACKING) },
            onOpenNotes = { navController.navigate(ROUTE_NOTES) },
            onOpenScoutLab = { navController.navigate(ROUTE_SCOUT) },
            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
            onToggleOfflineMode = { viewModel.setOfflineMode(!prefs.offlineMode) }
        )
    }

    if (!prefs.onboardingDone) {
        WelcomeOnboardingDialog(
            onUseLocation = { diet, avoid, spice ->
                pendingOnboardDiet = diet
                pendingOnboardAvoid = avoid
                pendingOnboardSpice = spice
                requestLocationOrRun {
                    viewModel.completeOnboardingAndDiscover(
                        useLocation = true,
                        foodSpecs = diet,
                        avoidTags = avoid,
                        spicePreference = spice
                    )
                }
            },
            onPickAreaManually = { diet, avoid, spice ->
                viewModel.completeOnboardingAndDiscover(
                    useLocation = false,
                    foodSpecs = diet,
                    avoidTags = avoid,
                    spicePreference = spice
                )
                showAreaPicker = true
            }
        )
    }

    if (showMenuPrefsSheet) {
        MenuPreferencesSheet(
            prefs = prefs,
            onToggleFoodSpec = viewModel::toggleFoodSpec,
            onToggleAvoidTag = viewModel::toggleAvoidTag,
            onSetSpicePreference = viewModel::setSpicePreference,
            onSetPricePreference = viewModel::setPricePreference,
            onTogglePreferredCuisine = viewModel::togglePreferredCuisine,
            onSetCustomKeyword = viewModel::setCustomFoodKeyword,
            onReset = viewModel::resetMenuPreferences,
            onDismiss = {
                viewModel.setMenuPrefsPrompted(true)
                showMenuPrefsSheet = false
            }
        )
    }

    if (showAreaPicker) {
        AreaPickerBottomSheet(
            prefs = prefs,
            suggestions = areaSuggestions,
            isSearching = isSearchingArea,
            onSearch = viewModel::searchAreaSuggestions,
            onSelectArea = { lat, lon, label -> viewModel.applyAreaCenter(lat, lon, label, autoScan = true) },
            onUseRecentLocation = { requestLocationOrRun { viewModel.useRecentLocationAndScan() } },
            onRadiusChange = viewModel::setRadiusKm,
            onDismiss = {
                viewModel.clearAreaSuggestions()
                showAreaPicker = false
            }
        )
    }

    if (showOfflineCacheSheet) {
        OfflineCacheDetailSheet(
            cachedAreas = cachedAreas,
            summaries = allSummaries,
            totalPlaces = totalPlaces,
            totalMenus = totalMenus,
            totalReviews = totalReviews,
            distanceUnit = prefs.distanceUnit,
            networkStatus = networkStatus,
            onSelectArea = { area ->
                viewModel.applyAreaCenter(area.centerLat, area.centerLon, area.label, autoScan = false)
                navController.navigate(ROUTE_MAP) {
                    launchSingleTop = true
                }
            },
            onOpenPlaceSummary = { placeId ->
                val encoded = Uri.encode(placeId)
                navController.navigate("place/$encoded")
            },
            onDismiss = { showOfflineCacheSheet = false }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp || maxHeight < 500.dp
        val isCompactLandscape = maxHeight < 480.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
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
                if (showChrome && useRail) {
                    NavigationRail(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    NetworkConnectivityBanner(
                        networkStatus = networkStatus,
                        cachedAreasCount = cachedAreas.size,
                        storedSummariesCount = allSummaries.size,
                        onToggleOfflineMode = { viewModel.setOfflineMode(!prefs.offlineMode) },
                        onOpenCacheDetails = { showOfflineCacheSheet = true },
                        onRetryConnectivity = viewModel::refreshConnectivity
                    )
                    if (!(currentRoute == ROUTE_TOUR && isCompactLandscape)) {
                        ObscuraPersistentProgressBar(
                            progress = scoutProgress,
                            networkStatus = networkStatus,
                            remoteObscuraEnabled = prefs.remoteObscuraEnabled,
                            totalPlaces = totalPlaces,
                            totalMenus = totalMenus,
                            totalReviews = totalReviews,
                            onOpenScoutLab = {
                                viewModel.refreshConnectivity()
                                if (currentRoute != ROUTE_SCOUT) {
                                    navController.navigate(ROUTE_SCOUT) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }
                    val dockRateMap = remember(currencyRates) { ExpenseCatalog.rateMap(currencyRates) }
                    val showPersistentLiveMap = currentRoute != ROUTE_MAP && currentRoute != ROUTE_TOUR
                    ActiveLiveMapHost(
                        showMapDock = showPersistentLiveMap,
                        prefs = prefs,
                        networkStatus = networkStatus,
                        tourState = tourUiState,
                        places = activeAreaPlaces,
                        tolls = activeTollCheckpoints,
                        masterSuggestions = masterSuggestions,
                        rateMap = dockRateMap,
                        hasLocationPermission = hasLocPerm,
                        onRequestLocation = {
                            requestLocationOrRun {
                                viewModel.restartForegroundLivePreview()
                                viewModel.useRecentLocationAndScan()
                            }
                        },
                        onOpenPlace = { id ->
                            val encoded = Uri.encode(id)
                            navController.navigate("place/$encoded")
                        },
                        onToggleSave = viewModel::toggleSaved,
                        onOpenFullTourMap = { navController.navigate(ROUTE_TOUR) },
                        onOpenTolls = { navController.navigate(ROUTE_TOUR) },
                        modifier = Modifier.weight(1f)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_EXPLORE,
                            enterTransition = {
                                androidx.compose.animation.fadeIn(
                                    androidx.compose.animation.core.tween(200)
                                )
                            },
                            exitTransition = {
                                androidx.compose.animation.fadeOut(
                                    androidx.compose.animation.core.tween(160)
                                )
                            }
                        ) {
                        composable(ROUTE_EXPLORE) {
                            ExploreScreen(
                                prefs = prefs,
                                networkStatus = networkStatus,
                                places = filteredPlaces,
                                activeAreaPlaces = activeAreaPlaces,
                                totalPlaces = activeAreaPlaces.size,
                                summary = areaSummary,
                                selectedFilter = selectedFilter,
                                selectedSort = selectedSort,
                                searchQuery = searchQuery,
                                scoutProgress = scoutProgress,
                                onSelectFilter = viewModel::setFilter,
                                onSelectSort = viewModel::setSortOrder,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onOpenAreaPicker = { showAreaPicker = true },
                                onToggleOffline = { viewModel.setOfflineMode(!prefs.offlineMode) },
                                onScanArea = { viewModel.scanArea(deepScout = false) },
                                onDeepScout = { viewModel.scanArea(deepScout = true) },
                                onToggleFoodSpec = viewModel::toggleFoodSpec,
                                onSaveCustomFoodKeyword = viewModel::setCustomFoodKeyword,
                                onPlaceClick = { id ->
                                    val encoded = Uri.encode(id)
                                    navController.navigate("place/$encoded")
                                },
                                onToggleSave = viewModel::toggleSaved,
                                tourModeActive = tourUiState.isRecording,
                                onOpenTourMode = { navController.navigate(ROUTE_TOUR) },
                                cachedAreas = cachedAreas,
                                storedSummaries = allSummaries,
                                totalStoredPlaces = totalPlaces,
                                onOpenCacheDetails = { showOfflineCacheSheet = true },
                                onOpenMenuPrefs = { showMenuPrefsSheet = true },
                                onOpenTools = { showToolsSheet = true },
                                globalSavedCount = remember(allPlaces) { allPlaces.count { it.isSaved } }
                            )
                        }

                        composable(ROUTE_MAP) {
                            MapScreen(
                                prefs = prefs,
                                networkStatus = networkStatus,
                                places = activeAreaPlaces,
                                scheduledPlaceIds = scheduledPlaceIds,
                                tileCacheProgress = tileCacheProgress,
                                cachedAreasCount = cachedAreas.size,
                                storedSummariesCount = allSummaries.size,
                                onOpenCacheDetails = { showOfflineCacheSheet = true },
                                onMoveCenter = { lat, lon, label ->
                                    viewModel.applyAreaCenter(lat, lon, label, autoScan = true)
                                },
                                onRadiusChange = viewModel::setRadiusKm,
                                onOpenAreaPicker = { showAreaPicker = true },
                                onUseRecentLocation = { requestLocationOrRun { viewModel.useRecentLocationAndScan() } },
                                onCacheAreaOffline = viewModel::cacheCurrentAreaOffline,
                                onOpenPlace = { id ->
                                    val encoded = Uri.encode(id)
                                    navController.navigate("place/$encoded")
                                },
                                onOpenTourMode = { navController.navigate(ROUTE_TOUR) },
                                onOpenTools = { showToolsSheet = true },
                                tourModeActive = tourUiState.isRecording,
                                tolls = activeTollCheckpoints,
                                masterSuggestions = masterSuggestions,
                                liveLat = tourUiState.currentLat,
                                liveLon = tourUiState.currentLon,
                                headingDeg = tourUiState.liveHeadingDeg,
                                breadcrumbs = tourUiState.recentBreadcrumbs,
                                rateMap = dockRateMap,
                                onToggleSave = viewModel::toggleSaved
                            )
                        }

                        composable(ROUTE_PLAN) {
                            val expenseRateMap = remember(currencyRates) { ExpenseCatalog.rateMap(currencyRates) }
                            val expenseTotalHome = remember(activeExpenses, prefs.homeCurrencyCode, expenseRateMap) {
                                activeExpenses.sumOf {
                                    ExpenseCatalog.convert(it.amount, it.currencyCode, prefs.homeCurrencyCode, expenseRateMap)
                                }
                            }
                            val expenseTotalLabel = remember(expenseTotalHome, prefs.homeCurrencyCode, expenseRateMap) {
                                ExpenseCatalog.formatMoney(expenseTotalHome, prefs.homeCurrencyCode, expenseRateMap)
                            }
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                ItineraryScreen(
                                    prefs = prefs,
                                    trips = allTrips,
                                    activeTrip = activeTrip,
                                    selectedDayIndex = selectedDayIndex,
                                    tripItems = activeTripItems,
                                    allPlaces = allPlaces,
                                    onSelectTrip = viewModel::selectTrip,
                                    onSelectDay = viewModel::selectDayIndex,
                                    onCreateTrip = viewModel::createTrip,
                                    onUpdateTrip = viewModel::updateTrip,
                                    onAddDay = viewModel::addDayToActiveTrip,
                                    onDeleteTrip = viewModel::deleteTrip,
                                    onScheduleStop = viewModel::scheduleStop,
                                    onToggleCompleted = viewModel::toggleItineraryCompleted,
                                    onMoveToDay = viewModel::moveItineraryItemToDay,
                                    onShiftTime = viewModel::shiftItineraryTime,
                                    onDeleteItem = viewModel::deleteItineraryItem,
                                    onOpenPlace = { id ->
                                        val encoded = Uri.encode(id)
                                        navController.navigate("place/$encoded")
                                    },
                                    onExportJson = viewModel::exportItineraryJson,
                                    packingPackedCount = activePackingItems.count { it.isPacked },
                                    packingTotalCount = activePackingItems.size,
                                    onOpenPackingList = { navController.navigate(ROUTE_PACKING) },
                                    expenseTotalLabel = expenseTotalLabel,
                                    expenseCount = activeExpenses.size,
                                    tripExpenses = activeExpenses,
                                    currencyRates = currencyRates,
                                    tripMembers = activeTripMembers,
                                    onSaveExpense = viewModel::addOrUpdateExpense,
                                    onDeleteExpense = viewModel::deleteExpense,
                                    onSetDailyLimit = viewModel::setDailySpendingLimit,
                                    onOpenExpenses = { navController.navigate(ROUTE_EXPENSES) },
                                    notesCount = activeTravelNotes.size,
                                    pinnedNotesCount = activeTravelNotes.count { it.isPinned },
                                    onOpenNotes = { navController.navigate(ROUTE_NOTES) },
                                    weatherDays = weatherForecast,
                                    isRefreshingWeather = isRefreshingWeather,
                                    isOffline = networkStatus.effectiveOffline,
                                    onRefreshWeather = { viewModel.refreshWeather(force = true) },
                                    tourStoriesCount = tourSessions.size,
                                    onOpenStories = {
                                        val latest = tourSessions.firstOrNull()
                                        if (latest != null) navController.navigate("story/${latest.id}")
                                        else navController.navigate(ROUTE_TOUR)
                                    },
                                    onOpenTools = { showToolsSheet = true },
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_NOTES) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                TravelNotesScreen(
                                    activeTrip = activeTrip,
                                    notes = activeTravelNotes,
                                    onBack = { navController.popBackStack() },
                                    onSaveNote = viewModel::saveTravelNote,
                                    onTogglePinned = viewModel::toggleTravelNotePinned,
                                    onDeleteNote = viewModel::deleteTravelNote,
                                    onExportText = viewModel::exportTravelNotesText,
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_EXPENSES) {
                            val placeById = remember(allPlaces) { allPlaces.associateBy { it.id } }
                            val tripWaypoints = remember(activeTripItems, placeById, tourUiState.currentLat, tourUiState.currentLon) {
                                val scheduledCoords = activeTripItems.mapNotNull { item ->
                                    item.placeId?.let { placeById[it] }?.let { it.lat to it.lon }
                                }
                                val curLat = tourUiState.currentLat
                                val curLon = tourUiState.currentLon
                                when {
                                    scheduledCoords.isNotEmpty() -> scheduledCoords
                                    curLat != null && curLon != null -> listOf(curLat to curLon)
                                    else -> emptyList()
                                }
                            }
                            val tripRouteLabel = remember(activeTripItems, activeTrip) {
                                val stopCount = activeTripItems.count { it.placeId != null }
                                if (stopCount > 0) "$stopCount planned stop${if (stopCount == 1) "" else "s"}"
                                else activeTrip?.areaLabel.orEmpty()
                            }
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                ExpensesScreen(
                                    prefs = prefs,
                                    activeTrip = activeTrip,
                                    selectedDayIndex = selectedDayIndex,
                                    homeCurrencyCode = prefs.homeCurrencyCode,
                                    expenses = activeExpenses,
                                    currencies = currencyRates,
                                    members = activeTripMembers,
                                    tollCheckpoints = activeTollCheckpoints,
                                    tollCrossings = activeTollCrossings,
                                    isScanningTolls = isScanningTolls,
                                    onBack = { navController.popBackStack() },
                                    onAddOrUpdateExpense = viewModel::addOrUpdateExpense,
                                    onDeleteExpense = viewModel::deleteExpense,
                                    onBulkUpdateExpenses = viewModel::bulkUpdateExpenses,
                                    onBulkDeleteExpenses = viewModel::bulkDeleteExpenses,
                                    onSaveMember = viewModel::saveTripMember,
                                    onDeleteMember = viewModel::deleteTripMember,
                                    onBuildEmailDraft = viewModel::buildExpenseEmailDraft,
                                    onScanTolls = viewModel::scanTollsNow,
                                    onSaveTollCheckpoint = viewModel::saveTollCheckpoint,
                                    onToggleTollAutoTrack = viewModel::toggleTollAutoTrack,
                                    onDeleteTollCheckpoint = viewModel::deleteTollCheckpoint,
                                    onLogTollCrossing = { cp -> viewModel.logOrSimulateTollCrossing(cp, wasAutoDetected = false) },
                                    onUndoTollCrossing = viewModel::undoTollCrossing,
                                    onSetTollAutoAddEnabled = viewModel::setTollAutoAddEnabled,
                                    onSetTollVehicleClass = viewModel::setTollVehicleClass,
                                    onSetHomeCurrency = viewModel::setHomeCurrency,
                                    onSaveCurrencyRate = viewModel::saveCurrencyRate,
                                    onDeleteCurrencyRate = viewModel::deleteCurrencyRate,
                                    onResetDefaultRates = viewModel::resetDefaultCurrencyRates,
                                    onExportText = viewModel::exportExpensesText,
                                    modifier = Modifier.widthIn(max = 960.dp),
                                    routeWaypoints = tripWaypoints,
                                    routeLabel = tripRouteLabel
                                )
                            }
                        }

                        composable(ROUTE_PACKING) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                PackingListScreen(
                                    activeTrip = activeTrip,
                                    items = activePackingItems,
                                    suggestions = packingSuggestions,
                                    onBack = { navController.popBackStack() },
                                    onAddOrUpdateItem = viewModel::addPackingItem,
                                    onTogglePacked = viewModel::togglePackingItem,
                                    onUpdateQuantity = viewModel::updatePackingQuantity,
                                    onToggleEssential = viewModel::togglePackingEssential,
                                    onDeleteItem = viewModel::deletePackingItem,
                                    onResetPacked = viewModel::resetPackingList,
                                    onClearCategory = viewModel::clearPackingCategory,
                                    onApplyTemplate = viewModel::applyPackingTemplate,
                                    onAddSuggestion = viewModel::addSmartSuggestion,
                                    onExportText = viewModel::exportPackingText,
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_SCOUT) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                ScoutLabScreen(
                                    prefs = prefs,
                                    networkStatus = networkStatus,
                                    progress = scoutProgress,
                                    logs = recentLogs,
                                    totalPlaces = totalPlaces,
                                    totalMenus = totalMenus,
                                    totalReviews = totalReviews,
                                    onRunDeepScout = viewModel::runDeepScoutOnly,
                                    onResetCircuitBreakers = viewModel::resetCircuitBreakers,
                                    onClearLogs = viewModel::clearLogs,
                                    onBack = { navController.popBackStack() },
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_SETTINGS) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                SettingsScreen(
                                    prefs = prefs,
                                    modelStatus = modelStatus,
                                    cachedAreas = cachedAreas,
                                    tileCacheBytes = tileCacheBytes,
                                    remoteProbeStatus = remoteProbeStatus,
                                    onSetOfflineMode = viewModel::setOfflineMode,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetDistanceUnit = viewModel::setDistanceUnit,
                                    onSetApproximateOnly = viewModel::setApproximateOnly,
                                    onSetAutoDiscover = viewModel::setAutoDiscover,
                                    onSetAutoSummarize = viewModel::setAutoSummarize,
                                    onSetStealthProfile = viewModel::setStealthProfile,
                                    onSetBlockImagesTrackers = viewModel::setBlockImagesTrackers,
                                    onSetIsolateCookies = viewModel::setIsolateCookies,
                                    onSetPerSiteTimeout = viewModel::setPerSiteTimeout,
                                    onSetMaxRetries = viewModel::setMaxRetries,
                                    onSetMaxConcurrent = viewModel::setMaxConcurrentJobs,
                                    onSetRemoteObscuraEnabled = viewModel::setRemoteObscuraEnabled,
                                    onSetRemoteObscuraEndpoint = viewModel::setRemoteObscuraEndpoint,
                                    onProbeRemoteObscura = viewModel::probeRemoteObscura,
                                    onSetLlmBackend = viewModel::setLlmBackend,
                                    onSetLlmMaxTokens = viewModel::setLlmMaxTokens,
                                    onSetLlmTemperature = viewModel::setLlmTemperature,
                                    onImportModel = viewModel::importLlmModel,
                                    onDownloadModel = viewModel::downloadLlmModel,
                                    onReloadModel = viewModel::reloadLlmModel,
                                    onCancelModelDownload = viewModel::cancelLlmDownload,
                                    onRemoveModel = viewModel::removeLlmModel,
                                    onSetTileCacheQuotaMb = viewModel::setTileCacheQuotaMb,
                                    onDeleteCachedArea = viewModel::deleteCachedArea,
                                    onClearAllCache = viewModel::clearAllCache,
                                    onExportJson = viewModel::exportItineraryJson,
                                    onSetBaseLanguageCode = viewModel::setBaseLanguageCode,
                                    onSetAutoTranslateObscura = viewModel::setAutoTranslateObscura,
                                    onSetTourAutoScanKm = viewModel::setTourAutoScanKm,
                                    onSetTourBreakIntervalMin = viewModel::setTourBreakIntervalMin,
                                    onSetTourKeepLiveOnly = viewModel::setTourKeepLiveOnly,
                                    onSetTourAutoClearOnStop = viewModel::setTourAutoClearOnStop,
                                    onSetTourShowWashrooms = viewModel::setTourShowWashrooms,
                                    onSetTourShowFuelEv = viewModel::setTourShowFuelEv,
                                    onSetTourShowRestAreas = viewModel::setTourShowRestAreas,
                                    onSetTourShowShops = viewModel::setTourShowShops,
                                    onSetTourShowMedical = viewModel::setTourShowMedical,
                                    onSetTourShowParking = viewModel::setTourShowParking,
                                    onClearLiveDiscoveryOnly = viewModel::clearLiveDiscoveryData,
                                    onSetOllamaConfig = viewModel::setOllamaConfig,
                                    onSetTollAutoAddEnabled = viewModel::setTollAutoAddEnabled,
                                    onSetTollVehicleClass = viewModel::setTollVehicleClass,
                                    onSetTollTriggerRadiusMeters = viewModel::setTollTriggerRadiusMeters,
                                    onSetTollCooldownMinutes = viewModel::setTollCooldownMinutes,
                                    onSetTollFallbackFeeUsd = viewModel::setTollFallbackFeeUsd,
                                    onSetTollNotifyOnApproach = viewModel::setTollNotifyOnApproach,
                                    onBack = { navController.popBackStack() },
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_TOUR) {
                            val highlights = remember(activeAreaPlaces) {
                                activeAreaPlaces.filter { it.category == "TOURIST" || it.category == "FOOD" }
                            }
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                TourModeScreen(
                                    prefs = prefs,
                                    tourState = tourUiState,
                                    upcomingPitStops = upcomingPitStops,
                                    nearbyHighlights = highlights,
                                    pastSessions = tourSessions,
                                    onBack = { navController.popBackStack() },
                                    onStartTour = viewModel::startTourMode,
                                    onStopTourAndOpenStory = {
                                        viewModel.stopTourModeAndOpenStory { sid ->
                                            navController.navigate("story/$sid")
                                        }
                                    },
                                    onAcknowledgeBreak = viewModel::acknowledgeTourBreak,
                                    onScanPitStops = viewModel::scanPitStopsNow,
                                    onLogMoment = viewModel::logTourMoment,
                                    onOpenPlace = { id ->
                                        val encoded = Uri.encode(id)
                                        navController.navigate("place/$encoded")
                                    },
                                    onOpenStory = { sid ->
                                        navController.navigate("story/$sid")
                                    },
                                    onDeleteSession = viewModel::deleteTourSession,
                                    tollCheckpoints = activeTollCheckpoints,
                                    tollCrossings = activeTollCrossings,
                                    currencies = currencyRates,
                                    isScanningTolls = isScanningTolls,
                                    lastAutoTollCrossing = lastAutoTollCrossing,
                                    onScanTolls = viewModel::scanTollsNow,
                                    onSaveTollCheckpoint = viewModel::saveTollCheckpoint,
                                    onToggleTollAutoTrack = viewModel::toggleTollAutoTrack,
                                    onDeleteTollCheckpoint = viewModel::deleteTollCheckpoint,
                                    onLogTollCrossing = { cp -> viewModel.logOrSimulateTollCrossing(cp, wasAutoDetected = false) },
                                    onUndoTollCrossing = viewModel::undoTollCrossing,
                                    onDismissAutoTollBanner = viewModel::dismissAutoTollBanner,
                                    onSetTollAutoAddEnabled = viewModel::setTollAutoAddEnabled,
                                    onSetTollVehicleClass = viewModel::setTollVehicleClass,
                                    liveNearbyItems = liveNearbyItems,
                                    masterSuggestions = masterSuggestions,
                                    isOffline = networkStatus.effectiveOffline,
                                    onEnterTourScreen = viewModel::enterTourModeScreen,
                                    onExitTourScreen = viewModel::exitTourModeScreen,
                                    onToggleSavePlace = viewModel::toggleSaved,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        composable(
                            route = ROUTE_STORY,
                            arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                        ) { entry ->
                            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
                            val session by viewModel.observeTourSession(sessionId).collectAsStateWithLifecycle(initialValue = null)
                            val points by viewModel.observeTourPoints(sessionId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val moments by viewModel.observeTourMoments(sessionId).collectAsStateWithLifecycle(initialValue = emptyList())

                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                TripStoryStudioScreen(
                                    session = session,
                                    points = points,
                                    moments = moments,
                                    isRenderingMedia = isRenderingStoryMedia,
                                    renderProgress = storyRenderProgress,
                                    renderStatus = storyRenderStatus,
                                    onBack = { navController.popBackStack() },
                                    onGenerateScript = { viewModel.generateTourStoryScript(sessionId) },
                                    onSaveScript = { text -> viewModel.saveCustomTourStoryScript(sessionId, text) },
                                    onExportCollage = { viewModel.generateTourCollage(sessionId) },
                                    onExportVideo = { viewModel.generateTourVideo(sessionId) },
                                    onDeleteMoment = viewModel::deleteTourMoment,
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(
                            route = ROUTE_PLACE_DETAIL,
                            arguments = listOf(navArgument("placeId") { type = NavType.StringType })
                        ) { entry ->
                            // Navigation Compose decodes route arguments once automatically
                            val placeId = entry.arguments?.getString("placeId").orEmpty()
                            val place by viewModel.observePlace(placeId).collectAsStateWithLifecycle(initialValue = null)
                            val menus by viewModel.observeMenus(placeId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val reviews by viewModel.observeReviews(placeId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val summary by viewModel.observePlaceSummary(placeId).collectAsStateWithLifecycle(initialValue = null)
                            val scheduledSlots by viewModel.observeItineraryForPlace(placeId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val placeNameKey = place?.name.orEmpty()
                            val placeLogs by remember(placeNameKey) {
                                viewModel.observeLogsForPlace(placeNameKey)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())

                            PlaceDetailScreen(
                                place = place,
                                menus = menus,
                                reviews = reviews,
                                summary = summary,
                                prefs = prefs,
                                networkStatus = networkStatus,
                                trips = allTrips,
                                activeTrip = activeTrip,
                                selectedDayIndex = selectedDayIndex,
                                scheduledSlots = scheduledSlots,
                                placeLogs = placeLogs,
                                onBack = { navController.popBackStack() },
                                onToggleSave = viewModel::toggleSaved,
                                onRunObscuraCheck = viewModel::scoutSinglePlace,
                                onSetWebsiteAndScout = viewModel::setPlaceWebsiteAndScout,
                                onRegenerateSummary = viewModel::regeneratePlaceSummary,
                                onOpenMenuPrefs = { showMenuPrefsSheet = true },
                                extractionJs = remember { viewModel.obscuraExtractionJs() },
                                onExtractSandboxPage = viewModel::ingestSandboxCapturedPage,
                                onScheduleStop = viewModel::scheduleStop
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}
