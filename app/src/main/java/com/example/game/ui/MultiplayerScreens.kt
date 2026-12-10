package com.example.game.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.TimeOfDay
import com.example.game.model.WeatherType
import com.example.game.multiplayer.ConnectionStatus
import com.example.game.multiplayer.CreateRoomConfig
import com.example.game.multiplayer.FriendWithPresence
import com.example.game.multiplayer.MultiplayerCrypto
import com.example.game.multiplayer.MultiplayerGameMode
import com.example.game.multiplayer.MultiplayerRoomDoc
import com.example.game.multiplayer.MultiplayerRoute
import com.example.game.multiplayer.UserProfileDoc
import com.example.game.multiplayer.VehicleRestriction
import com.example.ui.theme.AlpineGold
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.ForestSlate
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.HudGlassPanel
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.MossSurface
import com.example.ui.theme.PineObsidian
import com.example.ui.theme.RiverTeal
import com.example.ui.theme.SageLeaf
import com.example.ui.theme.TimberBorder

// ==================== GOOGLE SIGN-IN AUTH GATE ====================

@Composable
fun MultiplayerAuthScreen(
    isSigningIn: Boolean,
    authError: String?,
    isOnline: Boolean = true,
    onGoogleSignIn: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.78f))
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(HudGlassPanel)
                .border(1.2.dp, HudBorderLight, RoundedCornerShape(20.dp))
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Groups,
                    contentDescription = "Online Multiplayer",
                    tint = RiverTeal,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = stringResource(R.string.mp_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = CreamParchment
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Drive Green Valley together with friends, create private or public expedition rooms, sync 4x4 physics in real time, and race to mountain viewpoints.",
                style = MaterialTheme.typography.bodyMedium,
                color = MistSecondary
            )

            if (!isOnline) {
                Spacer(Modifier.height(12.dp))
                MpBannerBar(
                    text = "You are offline. Single-player Green Valley works fully offline — connect to the internet for Online Multiplayer.",
                    isError = true
                )
            } else if (!authError.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                MpBannerBar(text = authError, isError = true)
            }

            Spacer(Modifier.height(20.dp))
            val canSignIn = isOnline && !isSigningIn
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (canSignIn) ExpeditionAmber else MossSurface)
                    .clickable(enabled = canSignIn, onClick = onGoogleSignIn)
                    .padding(horizontal = 16.dp)
                    .testTag("mp_google_sign_in_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = CreamParchment,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "CONNECTING TO GOOGLE…",
                        style = MaterialTheme.typography.labelLarge,
                        color = CreamParchment
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Login,
                        contentDescription = stringResource(R.string.mp_sign_in_google),
                        tint = PineObsidian,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.mp_sign_in_google),
                        style = MaterialTheme.typography.labelLarge,
                        color = PineObsidian,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HudGlassDark)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack)
                    .testTag("mp_auth_back_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Main Menu",
                    tint = CreamParchment,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.btn_back),
                    style = MaterialTheme.typography.labelLarge,
                    color = CreamParchment
                )
            }
        }
    }
}

// ==================== MULTIPLAYER HUB MENU ====================

@Composable
fun MultiplayerHubScreen(
    profile: UserProfileDoc?,
    connectionStatus: ConnectionStatus,
    publicRoomCount: Int,
    friendCount: Int,
    isBusy: Boolean,
    errorBanner: String?,
    noticeBanner: String?,
    isOnline: Boolean = true,
    onNavigate: (MultiplayerRoute) -> Unit,
    onQuickJoin: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.0f to PineObsidian.copy(alpha = 0.90f),
                    0.50f to PineObsidian.copy(alpha = 0.56f),
                    0.85f to PineObsidian.copy(alpha = 0.25f)
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        // Left Column: 5 required Multiplayer Menu Actions
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(304.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.width(22.dp).height(3.dp).background(RiverTeal))
                Text(
                    text = "PLAY WITH FRIENDS",
                    style = MaterialTheme.typography.labelMedium,
                    color = RiverTeal
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.mp_title),
                style = MaterialTheme.typography.headlineMedium,
                color = CreamParchment
            )

            if (!isOnline) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(
                    text = "Offline — Single-Player works offline; reconnect for live rooms & sync.",
                    isError = true
                )
            } else if (!errorBanner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(text = errorBanner, isError = true)
            } else if (!noticeBanner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(text = noticeBanner, isError = false)
            }

            Spacer(Modifier.height(12.dp))
            MpHubButton(
                label = stringResource(R.string.mp_create_room),
                subtitle = "Host up to 4 drivers",
                icon = Icons.Filled.AddCircle,
                isPrimary = true,
                enabled = isOnline && !isBusy,
                testTag = "mp_create_room_button",
                onClick = { onNavigate(MultiplayerRoute.CREATE_ROOM) }
            )
            Spacer(Modifier.height(8.dp))
            MpHubButton(
                label = stringResource(R.string.mp_join_room),
                subtitle = "Enter code or browse ($publicRoomCount open)",
                icon = Icons.Filled.Key,
                isPrimary = false,
                enabled = isOnline && !isBusy,
                testTag = "mp_join_room_button",
                onClick = { onNavigate(MultiplayerRoute.JOIN_ROOM) }
            )
            Spacer(Modifier.height(8.dp))
            MpHubButton(
                label = if (isBusy) "MATCHING…" else stringResource(R.string.mp_quick_join),
                subtitle = "Jump into an open public lobby",
                icon = Icons.Filled.FlashOn,
                isPrimary = false,
                enabled = isOnline && !isBusy,
                testTag = "mp_quick_join_button",
                onClick = onQuickJoin
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MpCompactButton(
                    label = "${stringResource(R.string.mp_friends)} ($friendCount)",
                    icon = Icons.Filled.Groups,
                    testTag = "mp_friends_button",
                    modifier = Modifier.weight(1.3f),
                    onClick = { onNavigate(MultiplayerRoute.FRIENDS) }
                )
                MpCompactButton(
                    label = stringResource(R.string.btn_back),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    testTag = "mp_back_button",
                    modifier = Modifier.weight(0.9f),
                    onClick = onBack
                )
            }
        }

        // Top-Right: Signed-In Driver Profile & Live Backend Status
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(RoundedCornerShape(14.dp))
                .background(HudGlassPanel)
                .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MpAvatarBadge(
                name = profile?.displayName ?: "Driver",
                seed = profile?.avatarSeed ?: 0L,
                sizeDp = 36
            )
            Column {
                Text(
                    text = profile?.displayName ?: "Connecting…",
                    style = MaterialTheme.typography.labelLarge,
                    color = CreamParchment,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = when (connectionStatus) {
                        ConnectionStatus.CONNECTED -> SageLeaf
                        ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> AlpineGold
                        else -> BrakeCrimson
                    }
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                    Text(
                        text = "${connectionStatus.label} • ${profile?.friendCode.orEmpty()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSecondary
                    )
                }
            }
            IconButton(
                onClick = onSignOut,
                modifier = Modifier.size(48.dp).testTag("mp_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Sign out of Google",
                    tint = MistSecondary
                )
            }
        }
    }
}

// ==================== CREATE ROOM SCREEN ====================

@Composable
fun CreateRoomScreen(
    isBusy: Boolean,
    errorBanner: String?,
    onCreateRoom: (CreateRoomConfig) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var roomName by remember { mutableStateOf("Mountain Explorers") }
    var maxPlayers by remember { mutableIntStateOf(4) }
    var weather by remember { mutableStateOf(WeatherType.SUNNY) }
    var timeOfDay by remember { mutableStateOf(TimeOfDay.GOLDEN_HOUR) }
    var gameMode by remember { mutableStateOf(MultiplayerGameMode.FREE_ROAM) }
    var publicRoom by remember { mutableStateOf(true) }
    var passwordProtected by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var restriction by remember { mutableStateOf(VehicleRestriction.ALL) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.86f))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MpHeaderBar(
                title = stringResource(R.string.mp_create_room),
                subtitle = "MAP: GREEN VALLEY • UP TO 4 DRIVERS",
                onBack = onBack
            )

            if (!errorBanner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(text = errorBanner, isError = true)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left Card: Room Identity, Access, Password & Max Players
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("ROOM DETAILS", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { if (it.length <= 36) roomName = it },
                        label = { Text("Room Name") },
                        singleLine = true,
                        colors = mpTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("create_room_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("MAX PLAYERS", style = MaterialTheme.typography.labelMedium, color = MistSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(2, 3, 4).forEach { count ->
                                MpOptionChip(
                                    label = "$count",
                                    selected = maxPlayers == count,
                                    testTag = "create_max_players_$count",
                                    onClick = { maxPlayers = count }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("PUBLIC ROOM", style = MaterialTheme.typography.labelMedium, color = CreamParchment)
                            Text(
                                text = if (publicRoom) "Visible in Quick Join & browser" else "Invite code only",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSecondary
                            )
                        }
                        Switch(
                            checked = publicRoom,
                            onCheckedChange = { publicRoom = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = SageLeaf),
                            modifier = Modifier.testTag("create_public_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("PASSWORD PROTECTION", style = MaterialTheme.typography.labelMedium, color = CreamParchment)
                            Text(
                                text = if (passwordProtected) "Require room password to join" else "Open without password",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSecondary
                            )
                        }
                        Switch(
                            checked = passwordProtected,
                            onCheckedChange = { passwordProtected = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = ExpeditionAmber),
                            modifier = Modifier.testTag("create_password_switch")
                        )
                    }

                    if (passwordProtected) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { if (it.length <= 24) password = it },
                            label = { Text("Room Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = mpTextFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("create_password_input")
                        )
                    }
                }

                // Right Card: Environment, Game Mode & Vehicle Restrictions
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("WORLD & MODE", style = MaterialTheme.typography.labelMedium, color = RiverTeal)

                    Text("GAME MODE", style = MaterialTheme.typography.labelSmall, color = MistSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MultiplayerGameMode.entries.forEach { mode ->
                            MpOptionChip(
                                label = mode.label,
                                selected = gameMode == mode,
                                testTag = "create_mode_${mode.name}",
                                onClick = { gameMode = mode }
                            )
                        }
                    }

                    Text("WEATHER", style = MaterialTheme.typography.labelSmall, color = MistSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WeatherType.entries.forEach { w ->
                            MpOptionChip(
                                label = w.label,
                                selected = weather == w,
                                testTag = "create_weather_${w.name}",
                                onClick = { weather = w }
                            )
                        }
                    }

                    Text("TIME OF DAY", style = MaterialTheme.typography.labelSmall, color = MistSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TimeOfDay.entries.forEach { t ->
                            MpOptionChip(
                                label = t.label,
                                selected = timeOfDay == t,
                                testTag = "create_time_${t.name}",
                                onClick = { timeOfDay = t }
                            )
                        }
                    }

                    Text("VEHICLE RESTRICTION", style = MaterialTheme.typography.labelSmall, color = MistSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VehicleRestriction.entries.forEach { r ->
                            MpOptionChip(
                                label = r.label,
                                selected = restriction == r,
                                testTag = "create_restriction_${r.name}",
                                onClick = { restriction = r }
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    val canSubmit = !isBusy && (!passwordProtected || password.trim().isNotEmpty())
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (canSubmit) ExpeditionAmber else MossSurface)
                            .clickable(enabled = canSubmit) {
                                onCreateRoom(
                                    CreateRoomConfig(
                                        roomName = roomName.trim().ifBlank { "Mountain Explorers" },
                                        maxPlayers = maxPlayers,
                                        mapId = "green_valley",
                                        weather = weather,
                                        timeOfDay = timeOfDay,
                                        gameMode = gameMode,
                                        publicRoom = publicRoom,
                                        passwordProtected = passwordProtected,
                                        password = password.trim(),
                                        vehicleRestriction = restriction
                                    )
                                )
                            }
                            .testTag("create_room_submit_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = CreamParchment,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("CREATING SESSION…", style = MaterialTheme.typography.labelLarge, color = CreamParchment)
                        } else {
                            Icon(Icons.Filled.AddCircle, contentDescription = null, tint = PineObsidian, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.mp_create_room),
                                style = MaterialTheme.typography.labelLarge,
                                color = PineObsidian,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==================== JOIN ROOM SCREEN ====================

@Composable
fun JoinRoomScreen(
    prefilledCode: String,
    publicRooms: List<MultiplayerRoomDoc>,
    isBusy: Boolean,
    errorBanner: String?,
    onJoinByCode: (code: String, password: String) -> Unit,
    onRefreshPublicRooms: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var roomCode by remember(prefilledCode) { mutableStateOf(prefilledCode) }
    var password by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.86f))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MpHeaderBar(
                title = stringResource(R.string.mp_join_room),
                subtitle = "ENTER ROOM CODE OR PICK AN OPEN PUBLIC LOBBY",
                onBack = onBack
            )

            if (!errorBanner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(text = errorBanner, isError = true)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left: Join by Code Form
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("JOIN BY ROOM CODE", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
                    OutlinedTextField(
                        value = roomCode,
                        onValueChange = { roomCode = MultiplayerCrypto.normalizeRoomCode(it) },
                        label = { Text("Room Code (e.g. OFF472)") },
                        singleLine = true,
                        colors = mpTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("join_room_code_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { if (it.length <= 24) password = it },
                        label = { Text("Password (if private/locked)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = mpTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("join_room_password_input")
                    )

                    val canJoin = !isBusy && roomCode.length >= 4
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (canJoin) ExpeditionAmber else MossSurface)
                            .clickable(enabled = canJoin) { onJoinByCode(roomCode, password) }
                            .testTag("join_room_submit_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = CreamParchment,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("JOINING ROOM…", style = MaterialTheme.typography.labelLarge, color = CreamParchment)
                        } else {
                            Text(
                                text = stringResource(R.string.mp_join_room),
                                style = MaterialTheme.typography.labelLarge,
                                color = PineObsidian,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Right: Live Public Rooms Browser
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Public, contentDescription = null, tint = RiverTeal, modifier = Modifier.size(18.dp))
                            Text("PUBLIC WAITING ROOMS", style = MaterialTheme.typography.labelMedium, color = RiverTeal)
                        }
                        IconButton(
                            onClick = onRefreshPublicRooms,
                            modifier = Modifier.size(48.dp).testTag("join_refresh_rooms_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh public rooms", tint = CreamParchment)
                        }
                    }

                    if (publicRooms.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No open public lobbies right now.\nCreate a room or enter a friend's room code!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(publicRooms, key = { it.id }) { room ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ForestSlate)
                                        .border(1.dp, TimberBorder, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = room.roomName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CreamParchment,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (room.passwordProtected) {
                                                Icon(Icons.Filled.Lock, contentDescription = "Password protected", tint = AlpineGold, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        Text(
                                            text = "${room.roomCode} • ${room.memberUids.size}/${room.maxPlayers} • ${room.resolvedGameMode().label} • ${room.resolvedWeather().label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MistSecondary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(RiverTeal)
                                            .clickable(enabled = !isBusy) {
                                                if (room.passwordProtected) {
                                                    roomCode = room.roomCode
                                                } else {
                                                    onJoinByCode(room.roomCode, "")
                                                }
                                            }
                                            .padding(horizontal = 14.dp)
                                            .testTag("join_public_room_${room.roomCode}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (room.passwordProtected) "ENTER PASS" else "JOIN",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = PineObsidian,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== FRIENDS SCREEN ====================

@Composable
fun FriendsScreen(
    profile: UserProfileDoc?,
    friends: List<FriendWithPresence>,
    isBusy: Boolean,
    errorBanner: String?,
    noticeBanner: String?,
    onAddFriend: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onJoinFriendRoom: (String) -> Unit,
    onCopyNotice: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var friendCodeInput by remember { mutableStateOf("") }
    val myCode = profile?.friendCode.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.86f))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MpHeaderBar(
                title = stringResource(R.string.mp_friends),
                subtitle = "ADD FRIENDS BY CODE & JOIN ACTIVE EXPEDITIONS",
                onBack = onBack
            )

            if (!errorBanner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(text = errorBanner, isError = true)
            } else if (!noticeBanner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                MpBannerBar(text = noticeBanner, isError = false)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left: Your Friend Code + Add Friend
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("YOUR FRIEND CODE", style = MaterialTheme.typography.labelMedium, color = RiverTeal)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ForestSlate)
                            .border(1.dp, RiverTeal.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = myCode.ifBlank { "LOADING…" },
                            style = MaterialTheme.typography.titleLarge,
                            color = CreamParchment,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    copyToClipboard(context, "Friend Code", myCode)
                                    onCopyNotice("Copied friend code $myCode")
                                },
                                modifier = Modifier.size(48.dp).testTag("friends_copy_code_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy friend code", tint = ExpeditionAmber)
                            }
                            IconButton(
                                onClick = {
                                    shareText(
                                        context,
                                        "Add me on Offroad Odyssey! My Friend Code is $myCode."
                                    )
                                },
                                modifier = Modifier.size(48.dp).testTag("friends_share_code_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share friend code", tint = RiverTeal)
                            }
                        }
                    }

                    Text("ADD A FRIEND", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber)
                    OutlinedTextField(
                        value = friendCodeInput,
                        onValueChange = { friendCodeInput = MultiplayerCrypto.normalizeFriendCode(it) },
                        label = { Text("Friend Code (e.g. OD-7K4M)") },
                        singleLine = true,
                        colors = mpTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("friends_add_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!isBusy && friendCodeInput.length >= 4) ExpeditionAmber else MossSurface)
                            .clickable(enabled = !isBusy && friendCodeInput.length >= 4) {
                                onAddFriend(friendCodeInput)
                                friendCodeInput = ""
                            }
                            .testTag("friends_add_submit_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = PineObsidian, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("ADD FRIEND", style = MaterialTheme.typography.labelLarge, color = PineObsidian, fontWeight = FontWeight.Bold)
                    }
                }

                // Right: Live Friends List
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "EXPEDITION FRIENDS (${friends.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = SageLeaf
                    )
                    Spacer(Modifier.height(8.dp))

                    if (friends.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No friends added yet.\nShare your Friend Code or add a friend's code to drive together!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(friends, key = { it.record.friendUid }) { f ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ForestSlate)
                                        .border(1.dp, TimberBorder, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MpAvatarBadge(name = f.record.friendName, seed = f.record.avatarSeed, sizeDp = 36)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = f.record.friendName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = CreamParchment
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (f.online) SageLeaf else MistSecondary.copy(alpha = 0.4f))
                                            )
                                            Text(
                                                text = if (f.online && f.currentRoomCode.isNotBlank()) {
                                                    "In Room ${f.currentRoomCode} • ${f.vehicleName}"
                                                } else if (f.online) {
                                                    "Online • ${f.vehicleName}"
                                                } else {
                                                    "Offline • ${f.record.friendCode}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MistSecondary
                                            )
                                        }
                                    }

                                    if (f.online && f.currentRoomCode.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ExpeditionAmber)
                                                .clickable { onJoinFriendRoom(f.currentRoomCode) }
                                                .padding(horizontal = 12.dp)
                                                .testTag("friend_join_${f.record.friendUid}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("JOIN", style = MaterialTheme.typography.labelMedium, color = PineObsidian, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    IconButton(
                                        onClick = { onRemoveFriend(f.record.friendUid) },
                                        modifier = Modifier.size(48.dp).testTag("friend_remove_${f.record.friendUid}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove friend", tint = MistSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== SHARED MULTIPLAYER UI PRIMITIVES ====================

@Composable
internal fun MpHeaderBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HudGlassDark)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack)
                    .testTag("mp_header_back_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CreamParchment)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = CreamParchment)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MistSecondary)
            }
        }
        trailing?.invoke()
    }
}

@Composable
internal fun MpOptionChip(
    label: String,
    selected: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> ExpeditionAmber
        !enabled -> ForestSlate.copy(alpha = 0.5f)
        else -> ForestSlate
    }
    val fg = when {
        selected -> PineObsidian
        !enabled -> MistSecondary.copy(alpha = 0.5f)
        else -> CreamParchment
    }
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, if (selected) ExpeditionAmber else TimberBorder, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
internal fun MpAvatarBadge(name: String, seed: Long, sizeDp: Int) {
    val palette = listOf(ExpeditionAmber, RiverTeal, SageLeaf, AlpineGold, Color(0xFFC46D5E))
    val bg = palette[(kotlin.math.abs(seed.toInt()) % palette.size)]
    val initials = name.trim().split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar() }.take(2).joinToString("").ifBlank { "DR" }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg.copy(alpha = 0.24f))
            .border(1.4.dp, bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelMedium,
            color = CreamParchment,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun MpBannerBar(text: String, isError: Boolean) {
    val accent = if (isError) BrakeCrimson else SageLeaf
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = CreamParchment)
    }
}

@Composable
private fun MpHubButton(
    label: String,
    subtitle: String,
    icon: ImageVector,
    isPrimary: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = if (isPrimary) ExpeditionAmber else HudGlassDark
    val fg = if (isPrimary) PineObsidian else CreamParchment
    val subFg = if (isPrimary) PineObsidian.copy(alpha = 0.75f) else MistSecondary
    val border = if (isPrimary) ExpeditionAmber else HudBorderLight
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.2.dp, border, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = fg, fontWeight = FontWeight.Bold)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = subFg)
        }
    }
}

@Composable
private fun MpCompactButton(
    label: String,
    icon: ImageVector,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(HudGlassDark)
            .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = CreamParchment, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = CreamParchment, maxLines = 1)
    }
}

@Composable
internal fun mpTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = CreamParchment,
    unfocusedTextColor = CreamParchment,
    focusedBorderColor = ExpeditionAmber,
    unfocusedBorderColor = TimberBorder,
    focusedLabelColor = ExpeditionAmber,
    unfocusedLabelColor = MistSecondary,
    cursorColor = ExpeditionAmber
)

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun shareText(context: Context, message: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    context.startActivity(Intent.createChooser(intent, "Invite Friends to Offroad Odyssey"))
}
