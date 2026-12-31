package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.EventNote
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
import com.example.ui.components.AreaPickerBottomSheet
import com.example.ui.components.MenuPreferencesSheet
import com.example.ui.components.NetworkConnectivityBanner
import com.example.ui.components.OfflineCacheDetailSheet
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
import java.net.URLDecoder
import java.net.URLEncoder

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
        viewModel.handleIncomingMapsIntent(intent)
        viewModel.consumeDeepLink(intent)
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val darkTheme = when (prefs.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            RoamScoutTheme(darkTheme = darkTheme) {
                RoamScoutRoot(viewModel = viewModel)
            }
        }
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
    val currencyRates by viewModel.currencyRates.collectAsStateWithLifecycle()
    val activeTravelNotes by viewModel.activeTravelNotes.collectAsStateWithLifecycle()
    val weatherForecast by viewModel.weatherForecast.collectAsStateWithLifecycle()
    val isRefreshingWeather by viewModel.isRefreshingWeather.collectAsStateWithLifecycle()
    val tourUiState by viewModel.tourUiState.collectAsStateWithLifecycle()
    val tourSessions by viewModel.tourSessions.collectAsStateWithLifecycle()
    val upcomingPitStops by viewModel.upcomingPitStops.collectAsStateWithLifecycle()
    val storyRenderProgress by viewModel.storyRenderProgress.collectAsStateWithLifecycle()
    val storyRenderStatus by viewModel.storyRenderStatus.collectAsStateWithLifecycle()
    val isRenderingStoryMedia by viewModel.isRenderingStoryMedia.collectAsStateWithLifecycle()

    var showAreaPicker by remember { mutableStateOf(false) }
    var showOfflineCacheSheet by remember { mutableStateOf(false) }
    var showMenuPrefsSheet by remember { mutableStateOf(false) }
    var pendingOnboardDiet by remember { mutableStateOf(emptySet<String>()) }
    var pendingOnboardAvoid by remember { mutableStateOf(emptySet<String>()) }
    var pendingOnboardSpice by remember { mutableStateOf("Any") }

    LaunchedEffect(pendingDeepLink?.nonce) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        if (!link.placeId.isNullOrBlank()) {
            val encoded = URLEncoder.encode(link.placeId, "UTF-8")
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
        if (!prefs.onboardingDone) {
            viewModel.completeOnboardingAndDiscover(
                useLocation = granted,
                foodSpecs = pendingOnboardDiet,
                avoidTags = pendingOnboardAvoid,
                spicePreference = pendingOnboardSpice
            )
        } else if (granted) {
            viewModel.useRecentLocationAndScan()
        }
    }

    fun requestLocationOrRun(onAlreadyGranted: () -> Unit) {
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (coarse == PackageManager.PERMISSION_GRANTED || fine == PackageManager.PERMISSION_GRANTED) {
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

    val navTabs = remember {
        listOf(
            NavTab(ROUTE_EXPLORE, "Explore", Icons.Rounded.Explore, Icons.Outlined.Explore),
            NavTab(ROUTE_MAP, "Map", Icons.Rounded.Map, Icons.Outlined.Map),
            NavTab(ROUTE_PLAN, "Plan", Icons.Rounded.EventNote, Icons.Outlined.EventNote),
            NavTab(ROUTE_SCOUT, "Scout", Icons.Rounded.Radar, Icons.Outlined.Radar),
            NavTab(ROUTE_SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_EXPLORE
    val showChrome = currentRoute in navTabs.map { it.route }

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
                val encoded = URLEncoder.encode(placeId, "UTF-8")
                navController.navigate("place/$encoded")
            },
            onDismiss = { showOfflineCacheSheet = false }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp || maxHeight < 500.dp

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
                    NavigationRail {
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
                                label = { Text(tab.label) }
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
                        onOpenCacheDetails = { showOfflineCacheSheet = true }
                    )
                    Box(modifier = Modifier.weight(1f)) {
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
                                    val encoded = URLEncoder.encode(id, "UTF-8")
                                    navController.navigate("place/$encoded")
                                },
                                onToggleSave = viewModel::toggleSaved,
                                tourModeActive = tourUiState.isRecording,
                                onOpenTourMode = { navController.navigate(ROUTE_TOUR) },
                                cachedAreas = cachedAreas,
                                storedSummaries = allSummaries,
                                totalStoredPlaces = totalPlaces,
                                onOpenCacheDetails = { showOfflineCacheSheet = true },
                                onOpenMenuPrefs = { showMenuPrefsSheet = true }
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
                                    val encoded = URLEncoder.encode(id, "UTF-8")
                                    navController.navigate("place/$encoded")
                                }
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
                                        val encoded = URLEncoder.encode(id, "UTF-8")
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
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_NOTES) {
                            TravelNotesScreen(
                                activeTrip = activeTrip,
                                notes = activeTravelNotes,
                                onBack = { navController.popBackStack() },
                                onSaveNote = viewModel::saveTravelNote,
                                onTogglePinned = viewModel::toggleTravelNotePinned,
                                onDeleteNote = viewModel::deleteTravelNote,
                                onExportText = viewModel::exportTravelNotesText
                            )
                        }

                        composable(ROUTE_EXPENSES) {
                            ExpensesScreen(
                                activeTrip = activeTrip,
                                selectedDayIndex = selectedDayIndex,
                                homeCurrencyCode = prefs.homeCurrencyCode,
                                expenses = activeExpenses,
                                currencies = currencyRates,
                                onBack = { navController.popBackStack() },
                                onAddOrUpdateExpense = viewModel::addOrUpdateExpense,
                                onDeleteExpense = viewModel::deleteExpense,
                                onSetHomeCurrency = viewModel::setHomeCurrency,
                                onSaveCurrencyRate = viewModel::saveCurrencyRate,
                                onDeleteCurrencyRate = viewModel::deleteCurrencyRate,
                                onResetDefaultRates = viewModel::resetDefaultCurrencyRates,
                                onExportText = viewModel::exportExpensesText
                            )
                        }

                        composable(ROUTE_PACKING) {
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
                                onExportText = viewModel::exportPackingText
                            )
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
                                    modifier = Modifier.widthIn(max = 960.dp)
                                )
                            }
                        }

                        composable(ROUTE_TOUR) {
                            val highlights = remember(activeAreaPlaces) {
                                activeAreaPlaces.filter { it.category == "TOURIST" || it.category == "FOOD" }
                            }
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
                                    val encoded = URLEncoder.encode(id, "UTF-8")
                                    navController.navigate("place/$encoded")
                                },
                                onOpenStory = { sid ->
                                    navController.navigate("story/$sid")
                                },
                                onDeleteSession = viewModel::deleteTourSession
                            )
                        }

                        composable(
                            route = ROUTE_STORY,
                            arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                        ) { entry ->
                            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
                            val session by viewModel.observeTourSession(sessionId).collectAsStateWithLifecycle(initialValue = null)
                            val points by viewModel.observeTourPoints(sessionId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val moments by viewModel.observeTourMoments(sessionId).collectAsStateWithLifecycle(initialValue = emptyList())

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
                                onDeleteMoment = viewModel::deleteTourMoment
                            )
                        }

                        composable(
                            route = ROUTE_PLACE_DETAIL,
                            arguments = listOf(navArgument("placeId") { type = NavType.StringType })
                        ) { entry ->
                            val rawId = entry.arguments?.getString("placeId").orEmpty()
                            val placeId = remember(rawId) { URLDecoder.decode(rawId, "UTF-8") }
                            val place by viewModel.observePlace(placeId).collectAsStateWithLifecycle(initialValue = null)
                            val menus by viewModel.observeMenus(placeId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val reviews by viewModel.observeReviews(placeId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val summary by viewModel.observePlaceSummary(placeId).collectAsStateWithLifecycle(initialValue = null)
                            val scheduledSlots by viewModel.observeItineraryForPlace(placeId).collectAsStateWithLifecycle(initialValue = emptyList())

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
                                onBack = { navController.popBackStack() },
                                onToggleSave = viewModel::toggleSaved,
                                onRunObscuraCheck = viewModel::scoutSinglePlace,
                                onRegenerateSummary = viewModel::regeneratePlaceSummary,
                                onOpenMenuPrefs = { showMenuPrefsSheet = true },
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
