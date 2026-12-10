package com.example

import android.content.Intent
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.game.model.GameCatalog
import com.example.game.model.ScreenMode
import com.example.game.multiplayer.GoogleAuthHelper
import com.example.game.multiplayer.MultiplayerCrypto
import com.example.game.multiplayer.MultiplayerRepository
import com.example.game.multiplayer.MultiplayerRoute
import com.example.game.multiplayer.MultiplayerViewModel
import com.example.game.multiplayer.ProjectedPlayerTag
import com.example.game.multiplayer.RoomStatus
import com.example.game.state.GameViewModel
import com.example.game.state.NetworkMonitor
import com.example.game.state.WorldSession
import com.example.game.ui.AboutScreen
import com.example.game.ui.ControlCustomizerOverlay
import com.example.game.ui.CreateRoomScreen
import com.example.game.ui.ExpandedTacticalMapOverlay
import com.example.game.ui.FriendsScreen
import com.example.game.ui.GameHud
import com.example.game.ui.GarageScreen
import com.example.game.ui.JoinRoomScreen
import com.example.game.ui.MainMenuScreen
import com.example.game.ui.MapsScreen
import com.example.game.ui.MobileControlsOverlay
import com.example.game.ui.MultiplayerAuthScreen
import com.example.game.ui.MultiplayerHubScreen
import com.example.game.ui.MultiplayerInGameOverlay
import com.example.game.ui.MultiplayerLobbyScreen
import com.example.game.ui.PauseMenuOverlay
import com.example.game.ui.SettingsScreen
import com.example.game.ui.SettingsTab
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.ForestSlate
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.OffroadOdysseyTheme
import com.example.ui.theme.PineObsidian
import com.example.ui.theme.SageLeaf
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()
    private var glSurfaceView: GLSurfaceView? = null

    private val _pendingInviteCode = MutableStateFlow<String?>(null)
    val pendingInviteCode: StateFlow<String?> = _pendingInviteCode.asStateFlow()

    private val _isFullscreen = MutableStateFlow(true)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        applyImmersiveFullscreen(_isFullscreen.value)
        handleDeepLinkIntent(intent)

        setContent {
            OffroadOdysseyTheme {
                OffroadOdysseyApp(
                    activity = this,
                    viewModel = viewModel,
                    pendingInviteCode = pendingInviteCode,
                    isFullscreenFlow = isFullscreen,
                    onToggleFullscreen = {
                        val next = !_isFullscreen.value
                        _isFullscreen.value = next
                        applyImmersiveFullscreen(next)
                    },
                    onKeepScreenOnChange = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    },
                    onConsumeInviteCode = { _pendingInviteCode.value = null },
                    onGlSurfaceReady = { glView -> glSurfaceView = glView },
                    glSurfaceViewProvider = { glSurfaceView }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveFullscreen(_isFullscreen.value)
        }
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val code = MultiplayerCrypto.parseRoomCodeFromUri(intent?.dataString)
        if (!code.isNullOrBlank()) {
            _pendingInviteCode.value = code
            viewModel.navigateTo(ScreenMode.MULTIPLAYER)
        }
    }

    private fun applyImmersiveFullscreen(fullscreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView?.onResume()
        viewModel.onResumeAudio()
    }

    override fun onPause() {
        viewModel.clearControls()
        viewModel.onPauseAudio()
        glSurfaceView?.onPause()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.onKeyDown(keyCode)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.onKeyUp(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }
}

private enum class PlayingOverlay {
    NONE,
    PAUSE,
    SETTINGS,
    CUSTOMIZE_LAYOUT,
    EXPANDED_MAP
}

private fun firebaseAuthStateFlow(auth: FirebaseAuth) = callbackFlow<FirebaseUser?> {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    awaitClose { auth.removeAuthStateListener(listener) }
}

@Composable
private fun OffroadOdysseyApp(
    activity: ComponentActivity,
    viewModel: GameViewModel,
    pendingInviteCode: StateFlow<String?>,
    isFullscreenFlow: StateFlow<Boolean>,
    onToggleFullscreen: () -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onConsumeInviteCode: () -> Unit,
    onGlSurfaceReady: (GLSurfaceView) -> Unit,
    glSurfaceViewProvider: () -> GLSurfaceView?
) {
    val worldSession by viewModel.worldSession.collectAsStateWithLifecycle()
    val screenMode by viewModel.screenMode.collectAsStateWithLifecycle()
    val cameraMode by viewModel.cameraMode.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedVehicle by viewModel.selectedVehicle.collectAsStateWithLifecycle()
    val selectedPaint by viewModel.selectedPaint.collectAsStateWithLifecycle()
    val selectedWheelStyle by viewModel.selectedWheelStyle.collectAsStateWithLifecycle()
    val discoveredIds by viewModel.discoveredViewpoints.collectAsStateWithLifecycle()
    val discoveryToast by viewModel.discoveryToast.collectAsStateWithLifecycle()
    val inviteCode by pendingInviteCode.collectAsStateWithLifecycle()
    val isFullscreen by isFullscreenFlow.collectAsStateWithLifecycle()

    // Live device connectivity for offline-ready single-player & guarded multiplayer
    val onlineFlow = remember(activity) { NetworkMonitor.observeOnline(activity) }
    val isOnline by onlineFlow.collectAsStateWithLifecycle(initialValue = NetworkMonitor.isCurrentlyOnline(activity))

    // Keep screen awake during active driving sessions
    LaunchedEffect(screenMode) {
        onKeepScreenOnChange(screenMode == ScreenMode.PLAYING)
    }

    // Reactive Firebase Auth state (only gates Online Multiplayer; Single-Player works immediately)
    val authFlow = remember { firebaseAuthStateFlow(Firebase.auth) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    val credentialManager = remember(activity) { CredentialManager.create(activity) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var isPhotoMode by remember { mutableStateOf(false) }
    var playingOverlay by remember { mutableStateOf(PlayingOverlay.NONE) }
    var settingsTab by remember { mutableStateOf(SettingsTab.CONTROLS) }
    var showMenuCustomizer by remember { mutableStateOf(false) }
    var projectedTags by remember { mutableStateOf<List<ProjectedPlayerTag>>(emptyList()) }
    var multiplayerSessionRequested by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Reset transient overlays when switching top-level screens & sync local pause to renderer
    LaunchedEffect(screenMode, playingOverlay) {
        if (screenMode != ScreenMode.PLAYING && playingOverlay != PlayingOverlay.NONE) {
            playingOverlay = PlayingOverlay.NONE
        }
        viewModel.setLocallyPaused(screenMode == ScreenMode.PLAYING && playingOverlay != PlayingOverlay.NONE)
    }

    // Silent Credential Manager auto-sign-in attempt for returning users when online
    LaunchedEffect(isOnline) {
        if (isOnline && Firebase.auth.currentUser == null) {
            GoogleAuthHelper.attemptAutoSignIn(
                context = activity,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { },
                onUnauthenticated = { }
            )
        }
    }

    // Track once the user enters multiplayer so MultiplayerViewModel stays alive while driving
    LaunchedEffect(screenMode, inviteCode) {
        if (screenMode == ScreenMode.MULTIPLAYER || !inviteCode.isNullOrBlank()) {
            multiplayerSessionRequested = true
        }
    }

    val session = worldSession
    if (session == null) {
        BrandedSplashScreen(isOnline = isOnline)
        return
    }

    // Auth-gated MultiplayerViewModel scoped strictly to signed-in user UID.
    // Explicitly disables disk persistence cache so multiplayer API responses, auth info,
    // and live game sessions are NEVER cached on disk.
    val activeMpViewModel: MultiplayerViewModel? = if (currentUser != null && multiplayerSessionRequested) {
        val user = currentUser!!
        val appContext = LocalContext.current.applicationContext
        key(user.uid) {
            viewModel<MultiplayerViewModel>(
                key = "mp_${user.uid}",
                factory = viewModelFactory {
                    initializer {
                        val db = FirebaseFirestore.getInstance(
                            appContext.getString(R.string.firestore_database_id)
                        )
                        runCatching {
                            db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                                .build()
                        }
                        MultiplayerViewModel(
                            repository = MultiplayerRepository(db, Firebase.auth),
                            currentUserId = user.uid,
                            initialDisplayName = user.displayName.orEmpty()
                                .ifBlank { "Driver ${user.uid.take(4).uppercase()}" }
                        )
                    }
                }
            )
        }
    } else {
        null
    }

    // Bridge active multiplayer session into GameRenderer & GameViewModel
    if (activeMpViewModel != null) {
        MultiplayerRendererBridge(
            mpVm = activeMpViewModel,
            gameVm = viewModel,
            session = session,
            inviteCode = inviteCode,
            onConsumeInviteCode = onConsumeInviteCode,
            onProjectedTags = { tags -> projectedTags = tags },
            onExitPhotoMode = { isPhotoMode = false }
        )
    } else {
        // Ensure zero multiplayer overhead in single-player or after sign-out
        LaunchedEffect(session) {
            session.renderer.multiplayerInterpolator = null
            session.renderer.multiplayerLocalUid = ""
            session.renderer.onMultiplayerPhysicsTick = null
            session.renderer.onRemoteTagsProjected = null
            projectedTags = emptyList()
            isPhotoMode = false
        }
    }

    val activeRoom = activeMpViewModel?.activeRoom?.collectAsStateWithLifecycle()?.value
    val isDrivingMultiplayer = activeMpViewModel != null && activeRoom?.resolvedStatus() == RoomStatus.PLAYING

    // Track physical GLSurfaceView layout bounds for hardware resolution scaling without feedback loops
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var baseSurfaceW by remember { mutableIntStateOf(0) }
    var baseSurfaceH by remember { mutableIntStateOf(0) }

    HardwareResolutionScaler(
        glView = glViewRef,
        baseWidth = baseSurfaceW,
        baseHeight = baseSurfaceH,
        scaleFlow = viewModel.targetResolutionScale
    )

    DisposableEffect(session) {
        onDispose {
            glViewRef?.queueEvent { session.renderer.releaseGpuResources() }
        }
    }

    // Live full-bleed OpenGL ES 3.0 3D World runs continuously behind Menu, Garage, Multiplayer, and Gameplay
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                    setRenderer(session.renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    preserveEGLContextOnPause = true
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        if (v.width > 0 && v.height > 0 && (v.width != baseSurfaceW || v.height != baseSurfaceH)) {
                            baseSurfaceW = v.width
                            baseSurfaceH = v.height
                        }
                    }
                    glViewRef = this
                    onGlSurfaceReady(this)
                }
            }
        )

        // Smooth UI overlay transitions (isolated from telemetry ticks so root never recomposes at 15-60Hz)
        AnimatedContent(
            targetState = screenMode,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "screen_transition"
        ) { mode ->
            when (mode) {
                ScreenMode.MAIN_MENU -> {
                    val distanceFlow = remember(viewModel) {
                        viewModel.telemetry.map { it.totalDistanceKm }.distinctUntilChanged()
                    }
                    val distanceKm by distanceFlow.collectAsStateWithLifecycle(
                        initialValue = viewModel.telemetry.value.totalDistanceKm
                    )
                    MainMenuScreen(
                        selectedVehicle = selectedVehicle,
                        settings = settings,
                        discoveredCount = discoveredIds.size,
                        totalViewpoints = session.terrain.viewpoints.size,
                        distanceKm = distanceKm,
                        onNavigate = viewModel::navigateTo,
                        onCycleWeather = viewModel::cycleWeather,
                        onCycleTime = viewModel::cycleTimeOfDay
                    )
                }

                ScreenMode.MULTIPLAYER -> {
                    if (currentUser == null || activeMpViewModel == null) {
                        MultiplayerAuthScreen(
                            isSigningIn = isSigningIn,
                            authError = authError,
                            isOnline = isOnline,
                            onGoogleSignIn = {
                                isSigningIn = true
                                authError = null
                                GoogleAuthHelper.onGoogleSignInClicked(
                                    context = activity,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAuthSuccess = { isSigningIn = false },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authError = msg
                                    },
                                    onAuthCancelled = { isSigningIn = false }
                                )
                            },
                            onBack = { viewModel.navigateTo(ScreenMode.MAIN_MENU) }
                        )
                    } else {
                        MultiplayerFlowRouter(
                            mpVm = activeMpViewModel,
                            gameVm = viewModel,
                            isOnline = isOnline,
                            onSignOut = {
                                GoogleAuthHelper.signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    beforeSignOut = { activeMpViewModel.teardownBeforeSignOut() },
                                    onSignOutComplete = {
                                        multiplayerSessionRequested = false
                                        viewModel.navigateTo(ScreenMode.MAIN_MENU)
                                    }
                                )
                            },
                            onBackToMainMenu = { viewModel.navigateTo(ScreenMode.MAIN_MENU) }
                        )
                    }
                }

                ScreenMode.PLAYING -> {
                    BackHandler {
                        when {
                            playingOverlay == PlayingOverlay.CUSTOMIZE_LAYOUT -> playingOverlay = PlayingOverlay.PAUSE
                            playingOverlay == PlayingOverlay.SETTINGS -> playingOverlay = PlayingOverlay.PAUSE
                            playingOverlay == PlayingOverlay.EXPANDED_MAP -> playingOverlay = PlayingOverlay.NONE
                            playingOverlay == PlayingOverlay.PAUSE -> playingOverlay = PlayingOverlay.NONE
                            isPhotoMode -> isPhotoMode = false
                            else -> playingOverlay = PlayingOverlay.PAUSE
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!isPhotoMode && playingOverlay == PlayingOverlay.NONE) {
                            PlayingControlsHost(
                                viewModel = viewModel,
                                settings = settings,
                                cameraMode = cameraMode
                            )
                            GameHud(
                                telemetryFlow = viewModel.telemetry,
                                perfMetricsFlow = viewModel.performanceMetrics,
                                cameraMode = cameraMode,
                                settings = settings,
                                terrain = session.terrain,
                                discoveredIds = discoveredIds,
                                discoveryToast = discoveryToast,
                                remoteVehiclesProvider = { session.renderer.activeRemoteVehicles },
                                onOpenPause = { playingOverlay = PlayingOverlay.PAUSE },
                                onOpenExpandedMap = { playingOverlay = PlayingOverlay.EXPANDED_MAP },
                                onCycleWeather = {
                                    viewModel.cycleWeather()
                                    if (isDrivingMultiplayer && activeRoom?.hostUid == activeMpViewModel?.currentUserId) {
                                        activeMpViewModel?.updateHostSettings(weather = viewModel.settings.value.weather)
                                    }
                                },
                                onCycleTime = {
                                    viewModel.cycleTimeOfDay()
                                    if (isDrivingMultiplayer && activeRoom?.hostUid == activeMpViewModel?.currentUserId) {
                                        activeMpViewModel?.updateHostSettings(timeOfDay = viewModel.settings.value.timeOfDay)
                                    }
                                },
                                onResetVehicle = viewModel::resetVehicle,
                                onCycleCamera = viewModel::cycleCameraMode,
                                isFullscreen = isFullscreen,
                                onToggleFullscreen = onToggleFullscreen,
                                onToggleDevPanel = viewModel::toggleDevPanel
                            )
                        }

                        if (isDrivingMultiplayer && activeMpViewModel != null && activeRoom != null && playingOverlay == PlayingOverlay.NONE) {
                            val mpTelemetry by viewModel.telemetry.collectAsStateWithLifecycle()
                            val mpMembers by activeMpViewModel.members.collectAsStateWithLifecycle()
                            val mpConnStatus by activeMpViewModel.connectionStatus.collectAsStateWithLifecycle()
                            val mpTransport by activeMpViewModel.transportLabel.collectAsStateWithLifecycle()
                            val mpChat by activeMpViewModel.chatMessages.collectAsStateWithLifecycle()
                            val mpChatOpen by activeMpViewModel.isChatOpen.collectAsStateWithLifecycle()
                            val mpUnread by activeMpViewModel.unreadChatCount.collectAsStateWithLifecycle()
                            val mpMuted by activeMpViewModel.mutedUids.collectAsStateWithLifecycle()
                            val mpNotice by activeMpViewModel.noticeBanner.collectAsStateWithLifecycle()

                            MultiplayerInGameOverlay(
                                room = activeRoom,
                                members = mpMembers,
                                currentUserId = activeMpViewModel.currentUserId,
                                connectionStatus = mpConnStatus,
                                transportLabel = mpTransport,
                                projectedTags = projectedTags,
                                telemetry = mpTelemetry,
                                viewpoints = session.terrain.viewpoints,
                                chatMessages = mpChat,
                                isChatOpen = mpChatOpen,
                                unreadChatCount = mpUnread,
                                mutedUids = mpMuted,
                                noticeBanner = mpNotice,
                                isPhotoMode = isPhotoMode,
                                glSurfaceViewProvider = glSurfaceViewProvider,
                                onSetChatOpen = { activeMpViewModel.setChatOpen(it) },
                                onSendChat = { txt, quick -> activeMpViewModel.sendChat(txt, quick) },
                                onToggleMute = { activeMpViewModel.toggleMutePlayer(it) },
                                onReportPlayer = { uid, name, reason -> activeMpViewModel.reportPlayer(uid, name, reason) },
                                onToggleHelpRequest = { activeMpViewModel.toggleHelpRequest() },
                                onAssistFriend = { name -> activeMpViewModel.assistStuckFriend(name) },
                                onStartCheckpointChallenge = { vp -> activeMpViewModel.startCheckpointChallenge(vp) },
                                onSetPhotoMode = { isPhotoMode = it },
                                onPostNotice = { msg -> activeMpViewModel.postNotice(msg) },
                                onLeaveSession = {
                                    isPhotoMode = false
                                    playingOverlay = PlayingOverlay.NONE
                                    activeMpViewModel.leaveActiveRoom()
                                    viewModel.navigateTo(ScreenMode.MULTIPLAYER)
                                }
                            )
                        }

                        // In-Game Pause Menu / Settings / Control Customizer / Expanded Tactical Map Overlays
                        when (playingOverlay) {
                            PlayingOverlay.NONE -> Unit
                            PlayingOverlay.PAUSE -> {
                                PauseMenuOverlay(
                                    isMultiplayer = isDrivingMultiplayer,
                                    roomCode = activeRoom?.roomCode,
                                    onResume = { playingOverlay = PlayingOverlay.NONE },
                                    onRestartPosition = { viewModel.resetVehicle() },
                                    onOpenMap = { playingOverlay = PlayingOverlay.EXPANDED_MAP },
                                    onOpenCustomizeLayout = { playingOverlay = PlayingOverlay.CUSTOMIZE_LAYOUT },
                                    onOpenSettings = { tab ->
                                        settingsTab = tab
                                        playingOverlay = PlayingOverlay.SETTINGS
                                    },
                                    onLeaveSession = {
                                        playingOverlay = PlayingOverlay.NONE
                                        isPhotoMode = false
                                        if (isDrivingMultiplayer && activeMpViewModel != null) {
                                            activeMpViewModel.leaveActiveRoom()
                                            viewModel.navigateTo(ScreenMode.MULTIPLAYER)
                                        } else {
                                            viewModel.navigateTo(ScreenMode.MAIN_MENU)
                                        }
                                    }
                                )
                            }
                            PlayingOverlay.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    perfMetricsFlow = viewModel.performanceMetrics,
                                    initialTab = settingsTab,
                                    onOpenControlCustomizer = { playingOverlay = PlayingOverlay.CUSTOMIZE_LAYOUT },
                                    onUpdateSettings = { viewModel.updateSettings(it) },
                                    onBack = { playingOverlay = PlayingOverlay.PAUSE }
                                )
                            }
                            PlayingOverlay.CUSTOMIZE_LAYOUT -> {
                                ControlCustomizerOverlay(
                                    initialLayout = settings.controlLayout,
                                    steeringMode = settings.steeringMode,
                                    customSlots = settings.customLayoutSlots,
                                    activeSlotIndex = settings.activeCustomSlotIndex,
                                    onSaveSlot = { slotIdx, layout ->
                                        viewModel.saveCustomLayoutSlot(slotIdx, layout)
                                    },
                                    onClearSlot = { slotIdx ->
                                        viewModel.clearCustomLayoutSlot(slotIdx)
                                    },
                                    onSave = { updated, slotIdx ->
                                        viewModel.setControlLayout(updated, slotIdx)
                                        playingOverlay = PlayingOverlay.NONE
                                    },
                                    onCancel = { playingOverlay = PlayingOverlay.PAUSE }
                                )
                            }
                            PlayingOverlay.EXPANDED_MAP -> {
                                ExpandedTacticalMapOverlay(
                                    terrain = session.terrain,
                                    telemetryFlow = viewModel.telemetry,
                                    discoveredIds = discoveredIds,
                                    remoteVehicles = session.renderer.activeRemoteVehicles,
                                    isMultiplayer = isDrivingMultiplayer,
                                    onDeployAt = { vp -> session.renderer.queueSpawnAt(vp) },
                                    onClose = { playingOverlay = PlayingOverlay.NONE }
                                )
                            }
                        }
                    }
                }

                ScreenMode.GARAGE -> {
                    GarageScreen(
                        selectedVehicle = selectedVehicle,
                        selectedPaint = selectedPaint,
                        selectedWheelStyle = selectedWheelStyle,
                        onSelectVehicle = { viewModel.selectVehicle(it) },
                        onSelectPaint = { viewModel.selectPaint(it) },
                        onSelectWheelStyle = { viewModel.selectWheelStyle(it) },
                        onOrbitDrag = { dx, dy -> viewModel.camera.addGarageOrbitDelta(dx, dy) },
                        onDriveNow = { viewModel.navigateTo(ScreenMode.PLAYING) },
                        onBack = { viewModel.navigateTo(ScreenMode.MAIN_MENU) }
                    )
                }

                ScreenMode.MAPS -> {
                    MapsScreen(
                        terrain = session.terrain,
                        discoveredIds = discoveredIds,
                        onDeployAt = { vp -> viewModel.deployAtViewpoint(vp) },
                        onBack = { viewModel.navigateTo(ScreenMode.MAIN_MENU) }
                    )
                }

                ScreenMode.SETTINGS -> {
                    if (showMenuCustomizer) {
                        ControlCustomizerOverlay(
                            initialLayout = settings.controlLayout,
                            steeringMode = settings.steeringMode,
                            customSlots = settings.customLayoutSlots,
                            activeSlotIndex = settings.activeCustomSlotIndex,
                            onSaveSlot = { slotIdx, layout ->
                                viewModel.saveCustomLayoutSlot(slotIdx, layout)
                            },
                            onClearSlot = { slotIdx ->
                                viewModel.clearCustomLayoutSlot(slotIdx)
                            },
                            onSave = { updated, slotIdx ->
                                viewModel.setControlLayout(updated, slotIdx)
                                showMenuCustomizer = false
                            },
                            onCancel = { showMenuCustomizer = false }
                        )
                    } else {
                        SettingsScreen(
                            settings = settings,
                            perfMetricsFlow = viewModel.performanceMetrics,
                            initialTab = SettingsTab.CONTROLS,
                            onOpenControlCustomizer = { showMenuCustomizer = true },
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onBack = { viewModel.navigateTo(ScreenMode.MAIN_MENU) }
                        )
                    }
                }

                ScreenMode.ABOUT -> {
                    AboutScreen(
                        onBack = { viewModel.navigateTo(ScreenMode.MAIN_MENU) }
                    )
                }
            }
        }
    }
}

/**
 * Applies real hardware framebuffer resolution scaling via SurfaceHolder.setFixedSize()
 * (upscaled for free by Android SurfaceFlinger) whenever the GraphicsPreset or
 * AdaptiveQualityController changes the target scale. Uses physical View layout bounds
 * so scaling never feeds back into itself.
 */
@Composable
private fun HardwareResolutionScaler(
    glView: GLSurfaceView?,
    baseWidth: Int,
    baseHeight: Int,
    scaleFlow: StateFlow<Float>
) {
    val targetScale by scaleFlow.collectAsStateWithLifecycle()
    var lastAppliedW by remember(glView) { mutableIntStateOf(0) }
    var lastAppliedH by remember(glView) { mutableIntStateOf(0) }

    LaunchedEffect(glView, baseWidth, baseHeight, targetScale) {
        val view = glView ?: return@LaunchedEffect
        if (baseWidth <= 0 || baseHeight <= 0) return@LaunchedEffect
        val clampedScale = targetScale.coerceIn(0.60f, 1.0f)
        val scaledW = (((baseWidth * clampedScale).roundToInt().coerceAtLeast(320)) / 4) * 4
        val scaledH = (((baseHeight * clampedScale).roundToInt().coerceAtLeast(180)) / 4) * 4
        if (abs(scaledW - lastAppliedW) >= 4 || abs(scaledH - lastAppliedH) >= 4) {
            lastAppliedW = scaledW
            lastAppliedH = scaledH
            view.holder.setFixedSize(scaledW, scaledH)
        }
    }
}

/**
 * Isolates MobileControlsOverlay from high-frequency telemetry ticks so touch steering,
 * gas, brake, reverse, and handbrake never recompose when speed or RPM updates.
 */
@Composable
private fun PlayingControlsHost(
    viewModel: GameViewModel,
    settings: com.example.game.model.GameSettings,
    cameraMode: com.example.game.model.CameraMode
) {
    val onOrbit = remember(viewModel) {
        { dx: Float, dy: Float -> viewModel.camera.addPlayOrbitDelta(dx, dy) }
    }
    MobileControlsOverlay(
        settings = settings,
        cameraMode = cameraMode,
        telemetryFlow = viewModel.telemetry,
        onSteerChange = viewModel::setTouchSteer,
        onThrottleChange = viewModel::setTouchThrottle,
        onBrakeChange = viewModel::setTouchBrake,
        onReverseChange = viewModel::setTouchReverse,
        onHandbrakeChange = viewModel::setTouchHandbrake,
        onHornChange = viewModel::setTouchHorn,
        onCycleCamera = viewModel::cycleCameraMode,
        onGearUp = viewModel::shiftGearUp,
        onGearDown = viewModel::shiftGearDown,
        onToggleAwd = viewModel::toggleAwd,
        onToggleDiffLock = viewModel::toggleDiffLock,
        onToggleLowRange = viewModel::toggleLowRange,
        onToggleLights = viewModel::toggleHeadlights,
        onToggleHazards = viewModel::toggleHazards,
        onToggleWinch = viewModel::toggleWinch,
        onToggleEngine = viewModel::toggleEngine,
        onCameraOrbitDrag = onOrbit
    )
}

@Composable
private fun BrandedSplashScreen(isOnline: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(ForestSlate, PineObsidian)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(ForestSlate)
                    .border(1.5.dp, ExpeditionAmber, RoundedCornerShape(24.dp))
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_offroad_odyssey_fg_1796881709356),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.menu_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.menu_subtitle),
                style = MaterialTheme.typography.labelLarge,
                color = ExpeditionAmber
            )
            Spacer(modifier = Modifier.height(20.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .width(220.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = ExpeditionAmber,
                trackColor = ForestSlate
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForestSlate.copy(alpha = 0.8f))
                    .border(1.dp, HudBorderLight, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isOnline) SageLeaf else ExpeditionAmber)
                )
                Text(
                    text = if (isOnline) {
                        stringResource(R.string.loading_green_valley)
                    } else {
                        "Offline Mode • Loading Green Valley…"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSecondary
                )
            }
        }
    }
}

@Composable
private fun MultiplayerFlowRouter(
    mpVm: MultiplayerViewModel,
    gameVm: GameViewModel,
    isOnline: Boolean,
    onSignOut: () -> Unit,
    onBackToMainMenu: () -> Unit
) {
    val route by mpVm.route.collectAsStateWithLifecycle()
    val profile by mpVm.profile.collectAsStateWithLifecycle()
    val connectionStatus by mpVm.connectionStatus.collectAsStateWithLifecycle()
    val publicRooms by mpVm.publicRooms.collectAsStateWithLifecycle()
    val activeRoom by mpVm.activeRoom.collectAsStateWithLifecycle()
    val members by mpVm.members.collectAsStateWithLifecycle()
    val friends by mpVm.friends.collectAsStateWithLifecycle()
    val isBusy by mpVm.isBusy.collectAsStateWithLifecycle()
    val errorBanner by mpVm.errorBanner.collectAsStateWithLifecycle()
    val noticeBanner by mpVm.noticeBanner.collectAsStateWithLifecycle()
    val pendingJoinCode by mpVm.pendingJoinCode.collectAsStateWithLifecycle()

    val selectedVehicle by gameVm.selectedVehicle.collectAsStateWithLifecycle()
    val selectedPaint by gameVm.selectedPaint.collectAsStateWithLifecycle()
    val selectedWheelStyle by gameVm.selectedWheelStyle.collectAsStateWithLifecycle()

    when (route) {
        MultiplayerRoute.HUB -> {
            MultiplayerHubScreen(
                profile = profile,
                connectionStatus = connectionStatus,
                publicRoomCount = publicRooms.size,
                friendCount = friends.size,
                isBusy = isBusy,
                errorBanner = errorBanner,
                noticeBanner = noticeBanner,
                isOnline = isOnline,
                onNavigate = { mpVm.navigateTo(it) },
                onQuickJoin = {
                    mpVm.quickJoin(selectedVehicle.id, selectedPaint.id, selectedWheelStyle.id)
                },
                onSignOut = onSignOut,
                onBack = onBackToMainMenu
            )
        }

        MultiplayerRoute.CREATE_ROOM -> {
            CreateRoomScreen(
                isBusy = isBusy,
                errorBanner = errorBanner,
                onCreateRoom = { cfg ->
                    mpVm.createRoom(cfg, selectedVehicle.id, selectedPaint.id, selectedWheelStyle.id)
                },
                onBack = { mpVm.navigateTo(MultiplayerRoute.HUB) }
            )
        }

        MultiplayerRoute.JOIN_ROOM -> {
            JoinRoomScreen(
                prefilledCode = pendingJoinCode,
                publicRooms = publicRooms,
                isBusy = isBusy,
                errorBanner = errorBanner,
                onJoinByCode = { code, pass ->
                    mpVm.joinRoomByCode(code, pass, selectedVehicle.id, selectedPaint.id, selectedWheelStyle.id)
                },
                onRefreshPublicRooms = { mpVm.refreshPublicRooms() },
                onBack = { mpVm.navigateTo(MultiplayerRoute.HUB) }
            )
        }

        MultiplayerRoute.LOBBY -> {
            val room = activeRoom
            if (room == null) {
                mpVm.navigateTo(MultiplayerRoute.HUB)
            } else {
                MultiplayerLobbyScreen(
                    room = room,
                    members = members,
                    currentUserId = mpVm.currentUserId,
                    selectedVehicle = selectedVehicle,
                    selectedPaint = selectedPaint,
                    selectedWheelStyle = selectedWheelStyle,
                    isBusy = isBusy,
                    errorBanner = errorBanner,
                    noticeBanner = noticeBanner,
                    onEditDisplayName = { mpVm.updateDisplayName(it) },
                    onSelectVehicle = { v ->
                        gameVm.selectVehicle(v)
                        mpVm.updateMyVehicleChoice(v.id, selectedPaint.id, selectedWheelStyle.id)
                    },
                    onSelectPaint = { p ->
                        gameVm.selectPaint(p)
                        mpVm.updateMyVehicleChoice(selectedVehicle.id, p.id, selectedWheelStyle.id)
                    },
                    onSelectWheelStyle = { ws ->
                        gameVm.selectWheelStyle(ws)
                        mpVm.updateMyVehicleChoice(selectedVehicle.id, selectedPaint.id, ws.id)
                    },
                    onToggleReady = { mpVm.toggleReady() },
                    onKickPlayer = { mpVm.kickPlayer(it) },
                    onUpdateHostSettings = { w, t, m, r, pub ->
                        mpVm.updateHostSettings(
                            weather = w,
                            timeOfDay = t,
                            gameMode = m,
                            vehicleRestriction = r,
                            publicRoom = pub
                        )
                    },
                    onStartGame = { mpVm.startSession() },
                    onCloseRoom = { mpVm.closeRoomAsHost() },
                    onLeaveRoom = { mpVm.leaveActiveRoom() },
                    onCopyNotice = { mpVm.postNotice(it) }
                )
            }
        }

        MultiplayerRoute.FRIENDS -> {
            FriendsScreen(
                profile = profile,
                friends = friends,
                isBusy = isBusy,
                errorBanner = errorBanner,
                noticeBanner = noticeBanner,
                onAddFriend = { mpVm.addFriendByCode(it) },
                onRemoveFriend = { mpVm.removeFriend(it) },
                onJoinFriendRoom = { code ->
                    mpVm.prefillInviteCode(code)
                    mpVm.joinRoomByCode(code, "", selectedVehicle.id, selectedPaint.id, selectedWheelStyle.id)
                },
                onCopyNotice = { mpVm.postNotice(it) },
                onBack = { mpVm.navigateTo(MultiplayerRoute.HUB) }
            )
        }
    }
}

/**
 * Synchronizes active multiplayer room settings, vehicle restrictions, staggered spawn positions,
 * 60fps remote vehicle interpolation, and host-authoritative checkpoint verification with GameRenderer.
 */
@Composable
private fun MultiplayerRendererBridge(
    mpVm: MultiplayerViewModel,
    gameVm: GameViewModel,
    session: WorldSession,
    inviteCode: String?,
    onConsumeInviteCode: () -> Unit,
    onProjectedTags: (List<ProjectedPlayerTag>) -> Unit,
    onExitPhotoMode: () -> Unit
) {
    val activeRoom by mpVm.activeRoom.collectAsStateWithLifecycle()
    var lastLaunchedRoomId by remember { mutableStateOf<String?>(null) }

    // Apply deep-link invite code once signed in
    LaunchedEffect(inviteCode) {
        if (!inviteCode.isNullOrBlank()) {
            mpVm.prefillInviteCode(inviteCode)
            onConsumeInviteCode()
        }
    }

    // Mirror host room environment (weather & time of day) and vehicle restrictions in real time
    LaunchedEffect(activeRoom?.weather, activeRoom?.timeOfDay, activeRoom?.vehicleRestriction) {
        val room = activeRoom ?: return@LaunchedEffect
        gameVm.updateSettings {
            it.copy(
                weather = room.resolvedWeather(),
                timeOfDay = room.resolvedTimeOfDay(),
                autoTimeCycle = false
            )
        }
        val restrictedId = room.resolvedRestriction().allowedVehicleId
        if (restrictedId != null && gameVm.selectedVehicle.value.id != restrictedId) {
            GameCatalog.vehicles.firstOrNull { it.id == restrictedId }?.let { forced ->
                gameVm.selectVehicle(forced)
                mpVm.updateMyVehicleChoice(
                    forced.id,
                    gameVm.selectedPaint.value.id,
                    gameVm.selectedWheelStyle.value.id
                )
            }
        }
    }

    // Transition seamlessly into 3D driving when room becomes PLAYING, or return if room closes
    val roomStatus = activeRoom?.resolvedStatus()
    LaunchedEffect(activeRoom?.id, roomStatus) {
        val room = activeRoom
        if (room != null && roomStatus == RoomStatus.PLAYING) {
            if (lastLaunchedRoomId != room.id) {
                lastLaunchedRoomId = room.id
                val baseVp = session.terrain.viewpoints.first()
                val slotIndex = room.memberUids.indexOf(mpVm.currentUserId).coerceAtLeast(0)
                val lateralOffset = (slotIndex - 1.5f) * 4.4f
                val spawnX = baseVp.x + cos(baseVp.spawnYawRad) * lateralOffset
                val spawnZ = baseVp.z - sin(baseVp.spawnYawRad) * lateralOffset
                session.renderer.queueSpawnAtCoordinates(spawnX, spawnZ, baseVp.spawnYawRad)
                gameVm.navigateTo(ScreenMode.PLAYING)
            }
        } else {
            if (lastLaunchedRoomId != null) {
                lastLaunchedRoomId = null
                onExitPhotoMode()
                if (gameVm.screenMode.value == ScreenMode.PLAYING) {
                    gameVm.navigateTo(ScreenMode.MULTIPLAYER)
                }
            }
        }
    }

    // Attach/detach GameRenderer multiplayer hooks cleanly
    DisposableEffect(session, mpVm, roomStatus) {
        if (roomStatus == RoomStatus.PLAYING) {
            session.renderer.multiplayerInterpolator = mpVm.interpolator
            session.renderer.multiplayerLocalUid = mpVm.currentUserId
            session.renderer.onMultiplayerPhysicsTick = { phys, throttle, brake ->
                mpVm.publishLocalPhysicsState(phys, throttle, brake)
                mpVm.checkAuthoritativeCheckpointRace(phys, session.terrain.viewpoints)
            }
            session.renderer.onRemoteTagsProjected = { tags ->
                onProjectedTags(tags)
            }
        } else {
            session.renderer.multiplayerInterpolator = null
            session.renderer.multiplayerLocalUid = ""
            session.renderer.onMultiplayerPhysicsTick = null
            session.renderer.onRemoteTagsProjected = null
            onProjectedTags(emptyList())
        }
        onDispose {
            session.renderer.multiplayerInterpolator = null
            session.renderer.multiplayerLocalUid = ""
            session.renderer.onMultiplayerPhysicsTick = null
            session.renderer.onRemoteTagsProjected = null
            onProjectedTags(emptyList())
        }
    }
}
