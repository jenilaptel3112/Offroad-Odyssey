package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.GameSettings
import com.example.game.model.ScreenMode
import com.example.game.model.VehicleSpec
import com.example.ui.theme.AlpineGold
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.HudGlassDark
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.PineObsidian
import com.example.ui.theme.RiverTeal
import com.example.ui.theme.SageLeaf

/**
 * Cinematic asymmetric Main Menu floating over the live 3D Green Valley forest & parked 4x4 SUV.
 */
@Composable
fun MainMenuScreen(
    selectedVehicle: VehicleSpec,
    settings: GameSettings,
    discoveredCount: Int,
    totalViewpoints: Int,
    distanceKm: Float,
    onNavigate: (ScreenMode) -> Unit,
    onCycleWeather: () -> Unit,
    onCycleTime: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.0f to PineObsidian.copy(alpha = 0.88f),
                    0.42f to PineObsidian.copy(alpha = 0.42f),
                    0.75f to Color.Transparent
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp)
        ) {
            // Left Column: Brand Header + Navigation Stack
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(284.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.dp)
                            .background(ExpeditionAmber)
                    )
                    Text(
                        text = stringResource(R.string.menu_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = ExpeditionAmber
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.menu_title),
                    style = MaterialTheme.typography.displayLarge,
                    color = CreamParchment
                )

                Spacer(Modifier.height(14.dp))

                // Primary PLAY button
                MenuButton(
                    label = stringResource(R.string.menu_play),
                    icon = Icons.Filled.PlayArrow,
                    isPrimary = true,
                    testTag = "menu_play_button",
                    onClick = { onNavigate(ScreenMode.PLAYING) }
                )
                Spacer(Modifier.height(8.dp))
                // Online MULTIPLAYER button
                MenuButton(
                    label = stringResource(R.string.menu_multiplayer),
                    icon = Icons.Filled.Groups,
                    isPrimary = false,
                    accentBorder = RiverTeal,
                    iconTintOverride = RiverTeal,
                    testTag = "menu_multiplayer_button",
                    onClick = { onNavigate(ScreenMode.MULTIPLAYER) }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MenuButton(
                        label = stringResource(R.string.menu_garage),
                        icon = Icons.Filled.Build,
                        isPrimary = false,
                        testTag = "menu_garage_button",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(ScreenMode.GARAGE) }
                    )
                    MenuButton(
                        label = stringResource(R.string.menu_maps),
                        icon = Icons.Filled.Map,
                        isPrimary = false,
                        testTag = "menu_maps_button",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(ScreenMode.MAPS) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MenuButton(
                        label = stringResource(R.string.menu_settings),
                        icon = Icons.Filled.Settings,
                        isPrimary = false,
                        testTag = "menu_settings_button",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(ScreenMode.SETTINGS) }
                    )
                    MenuButton(
                        label = stringResource(R.string.menu_about),
                        icon = Icons.Filled.Info,
                        isPrimary = false,
                        testTag = "menu_about_button",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(ScreenMode.ABOUT) }
                    )
                }
            }

            // Top-Right: Active Vehicle & Exploration Progress Badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(14.dp))
                    .background(HudGlassDark)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = selectedVehicle.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = CreamParchment
                    )
                    Text(
                        text = "%.1f KM DRIVEN".format(distanceKm),
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(HudBorderLight)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Explore,
                        contentDescription = "Discovered viewpoints",
                        tint = AlpineGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$discoveredCount / $totalViewpoints",
                        style = MaterialTheme.typography.labelMedium,
                        color = SageLeaf
                    )
                }
            }

            // Bottom-Right: Live Atmosphere Quick Switcher on Title Screen
            Row(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlassDark)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                        .clickable(onClick = onCycleWeather)
                        .padding(horizontal = 12.dp)
                        .testTag("menu_weather_cycle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = "Cycle weather",
                        tint = ExpeditionAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = settings.weather.label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = CreamParchment
                    )
                }

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlassDark)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                        .clickable(onClick = onCycleTime)
                        .padding(horizontal = 12.dp)
                        .testTag("menu_time_cycle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = settings.timeOfDay.label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MistSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuButton(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    iconTintOverride: Color? = null,
    onClick: () -> Unit
) {
    val bg = if (isPrimary) ExpeditionAmber else HudGlassDark
    val fg = if (isPrimary) PineObsidian else CreamParchment
    val borderCol = when {
        isPrimary -> ExpeditionAmber
        accentBorder != null -> accentBorder
        else -> HudBorderLight
    }
    val iconTint = iconTintOverride ?: fg

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.2.dp, borderCol, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1
        )
    }
}
