package com.example.game.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.GameCatalog
import com.example.game.model.PaintOption
import com.example.game.model.TimeOfDay
import com.example.game.model.VehicleSpec
import com.example.game.model.WeatherType
import com.example.game.model.WheelStyle
import com.example.game.multiplayer.MultiplayerCrypto
import com.example.game.multiplayer.MultiplayerGameMode
import com.example.game.multiplayer.MultiplayerRoomDoc
import com.example.game.multiplayer.RoomMemberDoc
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

/**
 * Full-featured Multiplayer Lobby displaying:
 * - Room Name, unique Room Code, Players X/Y, Map, Status, Copy Code & Share Invite Link
 * - Live synced player roster cards (avatar, name, host crown, vehicle/paint, ready state, connection dot, host kick)
 * - Player customization (edit driver name, vehicle honoring restrictions, paint finish, wheel style, Ready toggle, Leave)
 * - Host session controls (weather, time of day, game mode, vehicle restriction, public/private, Start Game, Close Room)
 */
@Composable
fun MultiplayerLobbyScreen(
    room: MultiplayerRoomDoc,
    members: List<RoomMemberDoc>,
    currentUserId: String,
    selectedVehicle: VehicleSpec,
    selectedPaint: PaintOption,
    selectedWheelStyle: WheelStyle,
    isBusy: Boolean,
    errorBanner: String?,
    noticeBanner: String?,
    onEditDisplayName: (String) -> Unit,
    onSelectVehicle: (VehicleSpec) -> Unit,
    onSelectPaint: (PaintOption) -> Unit,
    onSelectWheelStyle: (WheelStyle) -> Unit,
    onToggleReady: () -> Unit,
    onKickPlayer: (String) -> Unit,
    onUpdateHostSettings: (
        weather: WeatherType?,
        timeOfDay: TimeOfDay?,
        gameMode: MultiplayerGameMode?,
        restriction: VehicleRestriction?,
        publicRoom: Boolean?
    ) -> Unit,
    onStartGame: () -> Unit,
    onCloseRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
    onCopyNotice: (String) -> Unit
) {
    BackHandler(onBack = onLeaveRoom)
    val context = LocalContext.current
    val isHost = room.hostUid == currentUserId
    val me = members.firstOrNull { it.uid == currentUserId }
    val restriction = room.resolvedRestriction()
    var showNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(me?.displayName) { mutableStateOf(me?.displayName ?: "Driver") }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = ForestSlate,
            titleContentColor = CreamParchment,
            textContentColor = MistSecondary,
            title = { Text("Edit Driver Name") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 24) draftName = it },
                    singleLine = true,
                    label = { Text("Display Name") },
                    colors = mpTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("lobby_edit_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditDisplayName(draftName)
                        showNameDialog = false
                    },
                    modifier = Modifier.testTag("lobby_save_name_button")
                ) { Text("SAVE", color = ExpeditionAmber) }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("CANCEL", color = MistSecondary) }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PineObsidian.copy(alpha = 0.84f))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Room Info Header with Copy Code & Share Invite
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ROOM NAME: ${room.roomName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = CreamParchment,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "ROOM CODE: ${room.roomCode}  •  PLAYERS: ${room.memberUids.size}/${room.maxPlayers}  •  MAP: Green Valley  •  STATUS: Waiting for players",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ForestSlate)
                            .border(1.dp, ExpeditionAmber, RoundedCornerShape(10.dp))
                            .clickable {
                                copyToClipboard(context, "Room Code", room.roomCode)
                                onCopyNotice("Copied room code ${room.roomCode}")
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("lobby_copy_code_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.mp_copy_code), tint = ExpeditionAmber, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.mp_copy_code), style = MaterialTheme.typography.labelMedium, color = CreamParchment)
                    }

                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(RiverTeal)
                            .clickable {
                                val link = MultiplayerCrypto.buildInviteLink(room.roomCode)
                                shareText(
                                    context,
                                    "Join my Offroad Odyssey expedition \"${room.roomName}\"!\nRoom Code: ${room.roomCode}\nInvite Link: $link"
                                )
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("lobby_share_invite_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.mp_share_invite), tint = PineObsidian, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.mp_share_invite), style = MaterialTheme.typography.labelMedium, color = PineObsidian, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!errorBanner.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                MpBannerBar(text = errorBanner, isError = true)
            } else if (!noticeBanner.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                MpBannerBar(text = noticeBanner, isError = false)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // LEFT PANEL: Player Roster (up to maxPlayers)
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "EXPEDITION CREW (${members.size}/${room.maxPlayers})",
                            style = MaterialTheme.typography.labelMedium,
                            color = RiverTeal
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForestSlate)
                                .clickable { showNameDialog = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("lobby_edit_name_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit driver name", tint = ExpeditionAmber, modifier = Modifier.size(14.dp))
                            Text("EDIT NAME", style = MaterialTheme.typography.labelSmall, color = CreamParchment)
                        }
                    }

                    members.forEach { member ->
                        val memberIsHost = member.uid == room.hostUid
                        val paint = member.resolvedPaint()
                        val vehicle = member.resolvedVehicle()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ForestSlate)
                                .border(
                                    1.dp,
                                    if (member.ready) SageLeaf else if (memberIsHost) AlpineGold.copy(alpha = 0.7f) else TimberBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MpAvatarBadge(name = member.displayName, seed = member.avatarSeed, sizeDp = 38)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = member.displayName + if (member.uid == currentUserId) " (You)" else "",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CreamParchment,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (memberIsHost) {
                                        Icon(Icons.Filled.Star, contentDescription = "Room Host", tint = AlpineGold, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (member.connected) SageLeaf else BrakeCrimson)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(paint.hexColor))
                                    )
                                    Text(
                                        text = "${vehicle.name} • ${member.resolvedWheelStyle().label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MistSecondary
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (member.ready) SageLeaf.copy(alpha = 0.22f) else MossSurface)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (member.ready) "READY" else "PREPARING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (member.ready) SageLeaf else MistSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (isHost && member.uid != currentUserId) {
                                IconButton(
                                    onClick = { onKickPlayer(member.uid) },
                                    modifier = Modifier.size(40.dp).testTag("lobby_kick_${member.uid}")
                                ) {
                                    Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Kick ${member.displayName}", tint = BrakeCrimson)
                                }
                            }
                        }
                    }

                    // Open slot indicators
                    val openSlots = (room.maxPlayers.toInt() - members.size).coerceAtLeast(0)
                    repeat(openSlots) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(HudGlassDark.copy(alpha = 0.6f))
                                .border(1.dp, TimberBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "OPEN SLOT — SHARE CODE ${room.roomCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSecondary.copy(alpha = 0.65f)
                            )
                        }
                    }
                }

                // RIGHT PANEL: Your Vehicle Setup + Host Controls + Start / Ready / Leave
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (restriction == VehicleRestriction.ALL) "YOUR 4x4 RIG" else "YOUR RIG (${restriction.label.uppercase()})",
                        style = MaterialTheme.typography.labelMedium,
                        color = ExpeditionAmber
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GameCatalog.vehicles.forEach { v ->
                            val allowed = restriction.allowedVehicleId == null || restriction.allowedVehicleId == v.id
                            MpOptionChip(
                                label = v.name,
                                selected = selectedVehicle.id == v.id,
                                enabled = allowed,
                                testTag = "lobby_vehicle_${v.id}",
                                onClick = { onSelectVehicle(v) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GameCatalog.paintOptions.forEach { p ->
                            val isSel = p.id == selectedPaint.id
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(p.hexColor))
                                    .border(
                                        width = if (isSel) 2.5.dp else 1.dp,
                                        color = if (isSel) CreamParchment else TimberBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { onSelectPaint(p) }
                                    .testTag("lobby_paint_${p.id}")
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        WheelStyle.entries.forEach { ws ->
                            MpOptionChip(
                                label = ws.label,
                                selected = ws == selectedWheelStyle,
                                testTag = "lobby_wheel_${ws.id}",
                                onClick = { onSelectWheelStyle(ws) }
                            )
                        }
                    }

                    if (isHost) {
                        Text("HOST SESSION CONTROLS", style = MaterialTheme.typography.labelMedium, color = AlpineGold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WeatherType.entries.forEach { w ->
                                MpOptionChip(
                                    label = w.label,
                                    selected = room.resolvedWeather() == w,
                                    testTag = "lobby_host_weather_${w.name}",
                                    onClick = { onUpdateHostSettings(w, null, null, null, null) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TimeOfDay.entries.forEach { t ->
                                MpOptionChip(
                                    label = t.label,
                                    selected = room.resolvedTimeOfDay() == t,
                                    testTag = "lobby_host_time_${t.name}",
                                    onClick = { onUpdateHostSettings(null, t, null, null, null) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MultiplayerGameMode.entries.forEach { m ->
                                MpOptionChip(
                                    label = m.label,
                                    selected = room.resolvedGameMode() == m,
                                    testTag = "lobby_host_mode_${m.name}",
                                    onClick = { onUpdateHostSettings(null, null, m, null, null) }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "SESSION: ${room.resolvedGameMode().label} • ${room.resolvedWeather().label} • ${room.resolvedTimeOfDay().label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistSecondary
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    // Action Buttons Row: Ready, Start (Host), Leave / Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isReady = me?.ready == true
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isReady) SageLeaf else ForestSlate)
                                .border(1.dp, if (isReady) SageLeaf else HudBorderLight, RoundedCornerShape(12.dp))
                                .clickable(onClick = onToggleReady)
                                .testTag("lobby_ready_toggle_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Toggle Ready",
                                tint = if (isReady) PineObsidian else CreamParchment,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isReady) "READY!" else "SET READY",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isReady) PineObsidian else CreamParchment,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isHost) {
                            Row(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (!isBusy) ExpeditionAmber else MossSurface)
                                    .clickable(enabled = !isBusy, onClick = onStartGame)
                                    .testTag("lobby_start_game_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = CreamParchment, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Start Game", tint = PineObsidian, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("START GAME", style = MaterialTheme.typography.labelLarge, color = PineObsidian, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(HudGlassDark)
                                .border(1.dp, HudBorderLight, RoundedCornerShape(10.dp))
                                .clickable(onClick = onLeaveRoom)
                                .testTag("lobby_leave_room_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("LEAVE ROOM", style = MaterialTheme.typography.labelMedium, color = CreamParchment)
                        }

                        if (isHost) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BrakeCrimson.copy(alpha = 0.2f))
                                    .border(1.dp, BrakeCrimson, RoundedCornerShape(10.dp))
                                    .clickable(onClick = onCloseRoom)
                                    .testTag("lobby_close_room_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close room", tint = BrakeCrimson, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("CLOSE ROOM", style = MaterialTheme.typography.labelMedium, color = CreamParchment)
                            }
                        }
                    }
                }
            }
        }
    }
}
