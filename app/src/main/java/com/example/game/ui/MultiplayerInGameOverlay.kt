package com.example.game.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.game.model.VehicleTelemetry
import com.example.game.model.Viewpoint
import com.example.game.multiplayer.ChatMessageDoc
import com.example.game.multiplayer.ConnectionStatus
import com.example.game.multiplayer.MultiplayerQuickChats
import com.example.game.multiplayer.MultiplayerRoomDoc
import com.example.game.multiplayer.ProjectedPlayerTag
import com.example.game.multiplayer.RoomMemberDoc
import com.example.ui.theme.AlpineGold
import com.example.ui.theme.BrakeCrimson
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.ForestSlate
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.HudGlassPanel
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.PineObsidian
import com.example.ui.theme.RiverTeal
import com.example.ui.theme.SageLeaf
import com.example.ui.theme.TimberBorder
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * In-Game Online Multiplayer Overlay layered cleanly over the 3D OpenGL view & driving HUD:
 * - Floating 3D-projected remote player name tags with distance, Host crown, and SOS indicator
 * - Compact multiplayer control strip (Room Code + Player count + Connection status, Chat, SOS, Race, Photo, Leave)
 * - Active Checkpoint Race target & winner celebration banner + Host Checkpoint Picker dialog
 * - Stuck-friend Recovery Winch Assist prompt
 * - Collapsible live Chat Drawer with 6 Quick-Chat presets, text input, Mute & Report moderation
 * - Group Screenshot Photo Mode hiding HUD + saving real PixelCopy snapshot to device gallery
 */
@Composable
fun MultiplayerInGameOverlay(
    room: MultiplayerRoomDoc,
    members: List<RoomMemberDoc>,
    currentUserId: String,
    connectionStatus: ConnectionStatus,
    transportLabel: String,
    projectedTags: List<ProjectedPlayerTag>,
    telemetry: VehicleTelemetry,
    viewpoints: List<Viewpoint>,
    chatMessages: List<ChatMessageDoc>,
    isChatOpen: Boolean,
    unreadChatCount: Int,
    mutedUids: Set<String>,
    noticeBanner: String?,
    isPhotoMode: Boolean,
    glSurfaceViewProvider: () -> GLSurfaceView?,
    onSetChatOpen: (Boolean) -> Unit,
    onSendChat: (text: String, quickMessage: Boolean) -> Unit,
    onToggleMute: (String) -> Unit,
    onReportPlayer: (uid: String, name: String, reason: String) -> Unit,
    onToggleHelpRequest: () -> Unit,
    onAssistFriend: (String) -> Unit,
    onStartCheckpointChallenge: (Viewpoint) -> Unit,
    onSetPhotoMode: (Boolean) -> Unit,
    onPostNotice: (String) -> Unit,
    onLeaveSession: () -> Unit
) {
    val context = LocalContext.current
    val isHost = room.hostUid == currentUserId
    val me = members.firstOrNull { it.uid == currentUserId }
    var showChallengePicker by remember { mutableStateOf(false) }
    var showPlayerList by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Host Checkpoint Race Picker Dialog
    if (showChallengePicker && isHost) {
        AlertDialog(
            onDismissRequest = { showChallengePicker = false },
            containerColor = ForestSlate,
            titleContentColor = CreamParchment,
            textContentColor = MistSecondary,
            title = { Text("Start Checkpoint Race") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(230.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(viewpoints, key = { it.id }) { vp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(HudGlassDark)
                                .border(1.dp, TimberBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    onStartCheckpointChallenge(vp)
                                    showChallengePicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("mp_race_target_${vp.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(vp.name, style = MaterialTheme.typography.labelLarge, color = CreamParchment)
                                Text(vp.description, style = MaterialTheme.typography.labelSmall, color = MistSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("RACE", style = MaterialTheme.typography.labelMedium, color = ExpeditionAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChallengePicker = false }) { Text("CLOSE", color = MistSecondary) }
            }
        )
    }

    // Report Player Confirmation Dialog
    reportTarget?.let { (targetUid, targetName) ->
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            containerColor = ForestSlate,
            titleContentColor = CreamParchment,
            textContentColor = MistSecondary,
            title = { Text("Report $targetName") },
            text = { Text("Submit a moderation report for disruptive chat or unsportsmanlike behavior?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReportPlayer(targetUid, targetName, "Disruptive multiplayer behavior")
                        reportTarget = null
                    },
                    modifier = Modifier.testTag("mp_confirm_report_button")
                ) { Text("REPORT", color = BrakeCrimson) }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) { Text("CANCEL", color = MistSecondary) }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. FLOATING 3D-PROJECTED REMOTE PLAYER NAME TAGS (shown in driving & optional clean look)
        if (!isPhotoMode) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { maxHeight.toPx() }
                projectedTags.forEach { tag ->
                    val px = (tag.normalizedX * wPx).roundToInt()
                    val py = (tag.normalizedY * hPx).roundToInt()
                    Row(
                        modifier = Modifier
                            .offset { IntOffset(px - 66, py - 24) }
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (tag.helpRequested) BrakeCrimson.copy(alpha = 0.88f) else HudGlassDark)
                            .border(
                                1.dp,
                                if (tag.helpRequested) CreamParchment else if (tag.isHost) AlpineGold else RiverTeal,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (tag.isHost) {
                            Icon(Icons.Filled.Star, contentDescription = "Host", tint = AlpineGold, modifier = Modifier.size(12.dp))
                        }
                        if (tag.helpRequested) {
                            Text("SOS", style = MaterialTheme.typography.labelSmall, color = CreamParchment, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = tag.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = CreamParchment,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "${tag.distanceMeters}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tag.helpRequested) CreamParchment else MistSecondary
                        )
                    }
                }
            }
        }

        // 2. GROUP SCREENSHOT PHOTO MODE BAR
        if (isPhotoMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ExpeditionAmber)
                        .clickable {
                            captureGroupScreenshot(
                                context = context,
                                glView = glSurfaceViewProvider(),
                                roomCode = room.roomCode,
                                onComplete = { msg -> onPostNotice(msg) }
                            )
                        }
                        .padding(horizontal = 14.dp)
                        .testTag("mp_photo_capture_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Save Group Snapshot", tint = PineObsidian, modifier = Modifier.size(18.dp))
                    Text("SAVE SNAPSHOT", style = MaterialTheme.typography.labelMedium, color = PineObsidian, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ForestSlate)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(10.dp))
                        .clickable { onSetPhotoMode(false) }
                        .padding(horizontal = 14.dp)
                        .testTag("mp_photo_exit_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Exit Photo Mode", tint = CreamParchment, modifier = Modifier.size(16.dp))
                    Text("EXIT PHOTO MODE", style = MaterialTheme.typography.labelMedium, color = CreamParchment)
                }
            }
            return@Box
        }

        // 3. TOP-CENTER MULTIPLAYER ACTION STRIP (cleanly seated beneath top-center digital speedometer)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 66.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Live Room + Connection + Collapsible Player List toggle
                val dotCol = when (connectionStatus) {
                    ConnectionStatus.CONNECTED -> SageLeaf
                    ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> AlpineGold
                    else -> BrakeCrimson
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (showPlayerList) RiverTeal.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { showPlayerList = !showPlayerList }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("mp_player_list_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotCol))
                    Icon(Icons.Filled.Groups, contentDescription = "Toggle player list", tint = RiverTeal, modifier = Modifier.size(14.dp))
                    Text(
                        text = "${room.roomCode} • ${members.size}/${room.maxPlayers} • $transportLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = CreamParchment,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Chat toggle with unread badge
                MpHudActionChip(
                    label = if (unreadChatCount > 0) "CHAT ($unreadChatCount)" else "CHAT",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    accent = if (unreadChatCount > 0) ExpeditionAmber else RiverTeal,
                    testTag = "mp_ingame_chat_button",
                    onClick = { onSetChatOpen(!isChatOpen) }
                )

                // Help Me / SOS toggle
                val mySos = me?.helpRequested == true
                MpHudActionChip(
                    label = if (mySos) "SOS ON" else "HELP",
                    icon = Icons.Filled.Sos,
                    accent = if (mySos) BrakeCrimson else MistSecondary,
                    testTag = "mp_ingame_sos_button",
                    onClick = onToggleHelpRequest
                )

                // Host Checkpoint Race Launcher
                if (isHost) {
                    MpHudActionChip(
                        label = "RACE",
                        icon = Icons.Filled.EmojiEvents,
                        accent = AlpineGold,
                        testTag = "mp_ingame_race_button",
                        onClick = { showChallengePicker = true }
                    )
                }

                // Group Screenshot Mode
                MpHudActionChip(
                    label = "PHOTO",
                    icon = Icons.Filled.CameraAlt,
                    accent = SageLeaf,
                    testTag = "mp_ingame_photo_button",
                    onClick = { onSetPhotoMode(true) }
                )

                // Leave Multiplayer Session
                MpHudActionChip(
                    label = "LEAVE",
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    accent = BrakeCrimson,
                    testTag = "mp_ingame_leave_button",
                    onClick = onLeaveSession
                )
            }

            // Collapsible Compact Player List Drawer
            AnimatedVisibility(visible = showPlayerList, enter = fadeIn(), exit = fadeOut()) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 240.dp, max = 310.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("mp_player_list_panel"),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${room.roomName.uppercase()} • CREW (${members.size}/${room.maxPlayers})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExpeditionAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close player list",
                            tint = MistSecondary,
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { showPlayerList = false }
                        )
                    }
                    members.forEach { member ->
                        val tag = projectedTags.firstOrNull { it.uid == member.uid }
                        val distLabel = when {
                            member.uid == currentUserId -> "YOU"
                            tag != null -> "${tag.distanceMeters}m"
                            else -> "ON TRAIL"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForestSlate.copy(alpha = 0.78f))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (member.uid == room.hostUid) {
                                    Icon(Icons.Filled.Star, contentDescription = "Host", tint = AlpineGold, modifier = Modifier.size(12.dp))
                                }
                                Text(
                                    text = member.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CreamParchment,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (member.helpRequested) {
                                    Text("SOS", style = MaterialTheme.typography.labelSmall, color = BrakeCrimson, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                text = distLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (member.uid == currentUserId) SageLeaf else RiverTeal
                            )
                        }
                    }
                }
            }

            // Active Checkpoint Challenge Banner
            val targetVp = viewpoints.firstOrNull { it.id == room.activeCheckpointId }
            if (targetVp != null) {
                val distM = hypot(
                    (telemetry.posX - targetVp.x).toDouble(),
                    (telemetry.posZ - targetVp.z).toDouble()
                ).roundToInt()
                val hasWinner = room.challengeWinnerName.isNotBlank()
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (hasWinner) SageLeaf.copy(alpha = 0.25f) else HudGlassDark)
                        .border(1.dp, if (hasWinner) SageLeaf else AlpineGold, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = AlpineGold, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (hasWinner) {
                            "WINNER: ${room.challengeWinnerName} reached ${targetVp.name}!"
                        } else {
                            "RACE TO ${targetVp.name.uppercase()} • ${distM}m"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = CreamParchment,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Stuck Friend Winch Assist Prompt
            val stuckFriend = members.firstOrNull { it.uid != currentUserId && it.helpRequested }
            if (stuckFriend != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(BrakeCrimson.copy(alpha = 0.85f))
                        .clickable { onAssistFriend(stuckFriend.displayName) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("mp_assist_friend_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Build, contentDescription = "Assist friend", tint = CreamParchment, modifier = Modifier.size(15.dp))
                    Text(
                        text = "SOS: ${stuckFriend.displayName} needs a tow — TAP TO ASSIST",
                        style = MaterialTheme.typography.labelSmall,
                        color = CreamParchment,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Transient Notice Banner (host migration, disconnects, quick chats, screenshot saved)
            AnimatedVisibility(visible = !noticeBanner.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, ExpeditionAmber, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = noticeBanner.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = CreamParchment
                    )
                }
            }
        }

        // 4. COLLAPSIBLE LIVE MULTIPLAYER CHAT DRAWER (Left-Side Overlay)
        AnimatedVisibility(
            visible = isChatOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(start = 14.dp, top = 62.dp, bottom = 62.dp)
        ) {
            var draftMsg by remember { mutableStateOf("") }
            val listState = rememberLazyListState()
            LaunchedEffect(chatMessages.size) {
                if (chatMessages.isNotEmpty()) {
                    listState.animateScrollToItem(chatMessages.lastIndex)
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 330.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("EXPEDITION RADIO CHAT", style = MaterialTheme.typography.labelMedium, color = RiverTeal)
                    IconButton(
                        onClick = { onSetChatOpen(false) },
                        modifier = Modifier.size(36.dp).testTag("mp_chat_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close chat", tint = CreamParchment, modifier = Modifier.size(18.dp))
                    }
                }

                // Quick Chat Presets Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MultiplayerQuickChats.presets.forEachIndexed { idx, preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForestSlate)
                                .border(1.dp, TimberBorder, RoundedCornerShape(8.dp))
                                .clickable { onSendChat(preset, true) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("mp_quick_chat_$idx")
                        ) {
                            Text(preset, style = MaterialTheme.typography.labelSmall, color = ExpeditionAmber)
                        }
                    }
                }

                // Message Feed
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(chatMessages, key = { it.id.ifBlank { "${it.senderUid}_${it.text.hashCode()}" } }) { msg ->
                        val isRemoteUser = !msg.systemNotice && msg.senderUid != currentUserId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (msg.systemNotice) SageLeaf.copy(alpha = 0.16f) else ForestSlate.copy(alpha = 0.85f))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (msg.systemNotice) msg.text else "${msg.senderName}: ${msg.text}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.systemNotice) SageLeaf else CreamParchment
                                )
                            }
                            if (isRemoteUser) {
                                Row {
                                    val isMuted = msg.senderUid in mutedUids
                                    IconButton(
                                        onClick = { onToggleMute(msg.senderUid) },
                                        modifier = Modifier.size(28.dp).testTag("mp_mute_${msg.senderUid}")
                                    ) {
                                        Icon(
                                            Icons.Filled.VolumeOff,
                                            contentDescription = "Mute ${msg.senderName}",
                                            tint = if (isMuted) BrakeCrimson else MistSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { reportTarget = msg.senderUid to msg.senderName },
                                        modifier = Modifier.size(28.dp).testTag("mp_report_${msg.senderUid}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Flag,
                                            contentDescription = "Report ${msg.senderName}",
                                            tint = MistSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compose Box
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = draftMsg,
                        onValueChange = { if (it.length <= 160) draftMsg = it },
                        placeholder = { Text("Message crew…", color = MistSecondary) },
                        singleLine = true,
                        colors = mpTextFieldColors(),
                        modifier = Modifier.weight(1f).testTag("mp_chat_input")
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (draftMsg.isNotBlank()) ExpeditionAmber else ForestSlate)
                            .clickable(enabled = draftMsg.isNotBlank()) {
                                onSendChat(draftMsg.trim(), false)
                                draftMsg = ""
                            }
                            .testTag("mp_chat_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send chat message",
                            tint = if (draftMsg.isNotBlank()) PineObsidian else MistSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MpHudActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ForestSlate)
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = CreamParchment,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Captures the live 3D GLSurfaceView via PixelCopy and saves directly into MediaStore Pictures (zero storage permissions). */
private fun captureGroupScreenshot(
    context: Context,
    glView: GLSurfaceView?,
    roomCode: String,
    onComplete: (String) -> Unit
) {
    if (glView == null || glView.width <= 0 || glView.height <= 0) {
        onComplete("Camera not ready for snapshot")
        return
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        onComplete("Snapshot requires Android 8.0+")
        return
    }
    val bmp = Bitmap.createBitmap(glView.width, glView.height, Bitmap.Config.ARGB_8888)
    PixelCopy.request(
        glView,
        bmp,
        { result ->
            if (result == PixelCopy.SUCCESS) {
                val saved = runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "OffroadOdyssey_${roomCode}_${System.currentTimeMillis()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OffroadOdyssey")
                        }
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                bmp.recycle()
                onComplete(if (saved) "Group snapshot saved to Gallery!" else "Could not save snapshot")
            } else {
                bmp.recycle()
                onComplete("Snapshot capture failed ($result)")
            }
        },
        Handler(Looper.getMainLooper())
    )
}
