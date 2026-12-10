package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.GameCatalog
import com.example.game.model.PaintOption
import com.example.game.model.VehicleSpec
import com.example.game.model.WheelStyle
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.ExpeditionAmber
import com.example.ui.theme.HudBorderLight
import com.example.ui.theme.HudGlassPanel
import com.example.ui.theme.MistSecondary
import com.example.ui.theme.PineObsidian
import com.example.ui.theme.SageLeaf

/**
 * Interactive 3D Expedition Garage overlay:
 * - Full drag-to-rotate 3D vehicle turntable preview
 * - Vehicle selector with real performance specifications
 * - 8 Paint finish swatches & 3 Off-road wheel styles
 */
@Composable
fun GarageScreen(
    selectedVehicle: VehicleSpec,
    selectedPaint: PaintOption,
    selectedWheelStyle: WheelStyle,
    onSelectVehicle: (VehicleSpec) -> Unit,
    onSelectPaint: (PaintOption) -> Unit,
    onSelectWheelStyle: (WheelStyle) -> Unit,
    onOrbitDrag: (Float, Float) -> Unit,
    onDriveNow: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Box(modifier = Modifier.fillMaxSize()) {
        // Drag anywhere on the open 3D turntable to inspect the vehicle from any angle
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onOrbitDrag(dragAmount.x, dragAmount.y)
                    }
                }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top Bar: Back + Title + Drag Hint
            Row(
                modifier = Modifier.align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HudGlassPanel)
                        .border(1.dp, HudBorderLight, RoundedCornerShape(12.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 14.dp)
                        .testTag("garage_back_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.btn_back),
                        tint = CreamParchment,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.btn_back),
                        style = MaterialTheme.typography.labelLarge,
                        color = CreamParchment
                    )
                }

                Text(
                    text = stringResource(R.string.garage_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CreamParchment
                )
            }

            // Bottom-Center 360 Rotation Hint
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(20.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Rotate 3D preview",
                    tint = ExpeditionAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.garage_drag_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSecondary
                )
            }

            // Left Panel: Vehicle Selector & Technical Specs
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(top = 56.dp, bottom = 6.dp)
                    .width(236.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "4X4 FLEET",
                    style = MaterialTheme.typography.labelMedium,
                    color = ExpeditionAmber
                )
                GameCatalog.vehicles.forEach { v ->
                    val active = v.id == selectedVehicle.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) ExpeditionAmber.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
                            .border(
                                1.2.dp,
                                if (active) ExpeditionAmber else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectVehicle(v) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("garage_vehicle_${v.id}")
                    ) {
                        Text(
                            text = v.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) ExpeditionAmber else CreamParchment
                        )
                        Text(
                            text = v.tagline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistSecondary,
                            maxLines = 2
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "SPECIFICATIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = ExpeditionAmber
                )
                SpecBar("TORQUE", selectedVehicle.powerRating)
                SpecBar("OFF-ROAD GRIP", selectedVehicle.gripRating)
                SpecBar("SUSPENSION", selectedVehicle.suspensionRating)
                SpecBar("CHASSIS MASS", selectedVehicle.weightRating)
            }

            // Right Panel: Paint Swatches, Wheel Styles & Drive Now
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 8.dp, bottom = 6.dp)
                    .width(236.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(HudGlassPanel)
                    .border(1.dp, HudBorderLight, RoundedCornerShape(16.dp))
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.garage_paint),
                        style = MaterialTheme.typography.labelMedium,
                        color = ExpeditionAmber
                    )
                    Text(
                        text = selectedPaint.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = CreamParchment
                    )

                    // 2 rows x 4 paint swatches
                    GameCatalog.paintOptions.chunked(4).forEach { rowPaints ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowPaints.forEach { paint ->
                                val isSel = paint.id == selectedPaint.id
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(paint.hexColor))
                                        .border(
                                            width = if (isSel) 3.dp else 1.2.dp,
                                            color = if (isSel) CreamParchment else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectPaint(paint) }
                                        .testTag("garage_paint_${paint.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = paint.name,
                                            tint = PineObsidian,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.garage_wheels),
                        style = MaterialTheme.typography.labelMedium,
                        color = ExpeditionAmber
                    )
                    WheelStyle.entries.forEach { style ->
                        val active = style == selectedWheelStyle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SageLeaf.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f))
                                .border(1.dp, if (active) SageLeaf else Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                .clickable { onSelectWheelStyle(style) }
                                .padding(horizontal = 12.dp)
                                .testTag("garage_wheel_${style.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CreamParchment
                            )
                            if (active) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = style.label,
                                    tint = SageLeaf,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ExpeditionAmber)
                        .clickable(onClick = onDriveNow)
                        .testTag("garage_drive_now_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Drive now",
                        tint = PineObsidian,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.garage_drive),
                        style = MaterialTheme.typography.labelLarge,
                        color = PineObsidian
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecBar(label: String, value: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MistSecondary)
            Text(text = "${(value * 100).toInt()}", style = MaterialTheme.typography.labelSmall, color = CreamParchment)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value.coerceIn(0.05f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ExpeditionAmber)
            )
        }
    }
}
