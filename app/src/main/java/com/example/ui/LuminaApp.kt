package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.PhotoLibrary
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.ai.FaceRecognitionEngine
import com.example.data.LuminaRepository
import com.example.model.UiState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EventDetailScreen
import com.example.ui.screens.FaceScanScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyPhotosScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.LuminaTheme
import com.example.util.QrCodeUtils
import com.example.viewmodel.LuminaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class EventDetailRoute(val eventId: String)
@Serializable data class FaceScanRoute(val eventId: String? = null)
@Serializable data object MyPhotosRoute
@Serializable data object StudioRoute
@Serializable data object QrScannerRoute
@Serializable data object PrivacySettingsRoute

private data class TopDestination(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_DESTINATIONS = listOf(
    TopDestination(HomeRoute, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_discover"),
    TopDestination(FaceScanRoute(), "Scan", Icons.Filled.FaceRetouchingNatural, Icons.Outlined.FaceRetouchingNatural, "nav_scan"),
    TopDestination(MyPhotosRoute, "My Photos", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_my_photos"),
    TopDestination(StudioRoute, "Studio", Icons.Filled.Collections, Icons.Outlined.Collections, "nav_studio")
)

@Composable
fun LuminaAppRoot(launchIntent: Intent?) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val initialDeepLinkCode = remember(launchIntent) {
        launchIntent?.data?.toString()?.let { dataStr ->
            if (dataStr.contains("lumina://event/", ignoreCase = true)) {
                QrCodeUtils.extractEventCode(dataStr)
            } else null
        }
    }

    val systemDark = isSystemInDarkTheme()

    if (showSplash) {
        LuminaTheme(darkTheme = systemDark) {
            SplashScreen(onFinished = { showSplash = false })
        }
        return
    }

    val user = currentUser
    if (user == null) {
        LuminaTheme(darkTheme = systemDark) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: LuminaViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) as Application
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        LuminaViewModel(
                            repository = LuminaRepository(db),
                            faceEngine = FaceRecognitionEngine(),
                            currentUserId = uid,
                            currentUserName = user.displayName ?: "Lumina User",
                            currentUserEmail = user.email ?: ""
                        )
                    }
                }
            )

            val darkOverride by viewModel.darkThemeOverride.collectAsStateWithLifecycle()
            val useDarkTheme = darkOverride ?: systemDark

            LuminaTheme(darkTheme = useDarkTheme) {
                LuminaAuthenticatedShell(
                    viewModel = viewModel,
                    isDarkTheme = useDarkTheme,
                    initialDeepLinkCode = initialDeepLinkCode
                )
            }
        }
    }
}

@Composable
private fun LuminaAuthenticatedShell(
    viewModel: LuminaViewModel,
    isDarkTheme: Boolean,
    initialDeepLinkCode: String?
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val publicEventsState by viewModel.publicEventsState.collectAsStateWithLifecycle()
    val organizerEventsState by viewModel.organizerEventsState.collectAsStateWithLifecycle()
    val unlockedEventsState by viewModel.unlockedEventsState.collectAsStateWithLifecycle()
    val recentEventsState by viewModel.recentEventsState.collectAsStateWithLifecycle()
    val myMatchesState by viewModel.myMatchesState.collectAsStateWithLifecycle()
    val selectedEventState by viewModel.selectedEventState.collectAsStateWithLifecycle()
    val selectedEventPhotosState by viewModel.selectedEventPhotosState.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val faceScanState by viewModel.faceScanState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val userProfile = (userProfileState as? UiState.Success)?.data
    val allAccessibleEvents = remember(publicEventsState, unlockedEventsState, organizerEventsState) {
        val pub = (publicEventsState as? UiState.Success)?.data.orEmpty()
        val unl = (unlockedEventsState as? UiState.Success)?.data.orEmpty()
        val org = (organizerEventsState as? UiState.Success)?.data.orEmpty()
        (org + unl + pub).distinctBy { it.id }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    var consumedDeepLink by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialDeepLinkCode) {
        if (!consumedDeepLink && !initialDeepLinkCode.isNullOrBlank()) {
            consumedDeepLink = true
            viewModel.joinEventByCode(initialDeepLinkCode) { eventId ->
                navController.navigate(EventDetailRoute(eventId))
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showTopLevelNav = currentDestination?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<FaceScanRoute>() ||
            dest.hasRoute<MyPhotosRoute>() ||
            dest.hasRoute<StudioRoute>()
    } ?: true

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        TOP_DESTINATIONS.forEach { item ->
                            val selected = when (item.route) {
                                is HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                                is FaceScanRoute -> currentDestination?.hasRoute<FaceScanRoute>() == true
                                is MyPhotosRoute -> currentDestination?.hasRoute<MyPhotosRoute>() == true
                                is StudioRoute -> currentDestination?.hasRoute<StudioRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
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
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail {
                        TOP_DESTINATIONS.forEach { item ->
                            val selected = when (item.route) {
                                is HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                                is FaceScanRoute -> currentDestination?.hasRoute<FaceScanRoute>() == true
                                is MyPhotosRoute -> currentDestination?.hasRoute<MyPhotosRoute>() == true
                                is StudioRoute -> currentDestination?.hasRoute<StudioRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                userName = viewModel.currentUserName,
                                isDarkTheme = isDarkTheme,
                                publicEventsState = publicEventsState,
                                unlockedEventsState = unlockedEventsState,
                                recentEventsState = recentEventsState,
                                onToggleTheme = { viewModel.toggleTheme(isDarkTheme) },
                                onOpenPrivacySettings = { navController.navigate(PrivacySettingsRoute) },
                                onOpenQrScanner = { navController.navigate(QrScannerRoute) },
                                onOpenFaceScan = { eventId ->
                                    viewModel.resetFaceScanState()
                                    navController.navigate(FaceScanRoute(eventId))
                                },
                                onOpenEventDetail = { eventId ->
                                    viewModel.selectEvent(eventId)
                                    navController.navigate(EventDetailRoute(eventId))
                                },
                                onJoinByCode = { code ->
                                    viewModel.joinEventByCode(code) { eventId ->
                                        navController.navigate(EventDetailRoute(eventId))
                                    }
                                }
                            )
                        }

                        composable<EventDetailRoute> { entry ->
                            val route = entry.toRoute<EventDetailRoute>()
                            LaunchedEffect(route.eventId) {
                                viewModel.selectEvent(route.eventId)
                            }
                            EventDetailScreen(
                                currentUserId = viewModel.currentUserId,
                                eventState = selectedEventState,
                                photosState = selectedEventPhotosState,
                                onScanMyFace = { eventId ->
                                    viewModel.resetFaceScanState()
                                    navController.navigate(FaceScanRoute(eventId))
                                },
                                onOpenStudioManage = { navController.navigate(StudioRoute) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<FaceScanRoute> { entry ->
                            val route = entry.toRoute<FaceScanRoute>()
                            FaceScanScreen(
                                events = allAccessibleEvents,
                                initialEventId = route.eventId,
                                userProfile = userProfile,
                                scanState = faceScanState,
                                onGrantConsent = { autoDelete ->
                                    viewModel.grantBiometricConsent(autoDelete)
                                },
                                onStartMatch = { event, selfie, threshold, autoDelete ->
                                    viewModel.runFaceMatchScan(
                                        context = context,
                                        event = event,
                                        selfieBitmap = selfie,
                                        thresholdPercent = threshold,
                                        autoDeleteSelfie = autoDelete
                                    )
                                },
                                onResetScan = { viewModel.resetFaceScanState() },
                                onViewMyPhotos = {
                                    navController.navigate(MyPhotosRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable<MyPhotosRoute> {
                            MyPhotosScreen(
                                matchesState = myMatchesState,
                                onToggleFavorite = { viewModel.toggleFavoriteMatch(it) },
                                onOpenFaceScan = {
                                    viewModel.resetFaceScanState()
                                    navController.navigate(FaceScanRoute(allAccessibleEvents.firstOrNull()?.id))
                                }
                            )
                        }

                        composable<StudioRoute> {
                            StudioScreen(
                                organizerEventsState = organizerEventsState,
                                selectedEventPhotosState = selectedEventPhotosState,
                                uploadProgress = uploadProgress,
                                onSelectEventForInspect = { viewModel.selectEvent(it) },
                                onCreateEvent = { title, desc, date, loc, code, vis, albums, dl, cover ->
                                    viewModel.createEvent(
                                        title, desc, date, loc, code, vis, albums, dl, cover
                                    ) {}
                                },
                                onUploadPhotos = { event, album, uris ->
                                    viewModel.uploadAndIndexPhotos(context, event, album, uris)
                                },
                                onUpdateEventSettings = { event, vis, dl, newAlbum ->
                                    viewModel.updateEventSettings(event, vis, dl, newAlbum)
                                },
                                onDeletePhoto = { event, photo ->
                                    viewModel.deletePhoto(event, photo)
                                },
                                onDeleteEvent = { event ->
                                    viewModel.deleteEvent(event) {}
                                }
                            )
                        }

                        composable<QrScannerRoute> {
                            QrScannerScreen(
                                onCodeDetected = { code ->
                                    viewModel.joinEventByCode(code) { eventId ->
                                        navController.navigate(EventDetailRoute(eventId)) {
                                            popUpTo<QrScannerRoute> { inclusive = true }
                                        }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<PrivacySettingsRoute> {
                            PrivacySettingsScreen(
                                userProfile = userProfile,
                                userEmail = viewModel.currentUserEmail,
                                userName = viewModel.currentUserName,
                                onSavePreferences = { autoDelete, threshold ->
                                    viewModel.updatePrivacySettings(autoDelete, threshold)
                                },
                                onDeleteAllFaceData = {
                                    viewModel.deleteAllMyFaceData(context)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
