package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Pool
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DropClaim
import com.example.data.GameEmote
import com.example.data.MapLibrary
import com.example.data.OperatorMode
import com.example.data.PlayerPresence
import com.example.data.VehicleType
import com.example.game.GameEngine
import com.example.game.HudSnapshot
import com.example.game.drawAtlasMinimap
import com.example.game.drawAtlasWorld
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun GameArenaScreen(
    mapId: String,
    roomCode: String?,
    localUid: String,
    localCallsign: String,
    localAccentHex: Long,
    remotePlayers: List<PlayerPresence>,
    dropClaims: List<DropClaim>,
    memberUids: List<String>,
    onPublishPresence: (String, PlayerPresence) -> Unit,
    onMerchPickedUp: (roomCode: String?, dropId: String, merchId: String) -> Unit,
    onScoreMilestone: (deltaScore: Long, deltaTags: Long) -> Unit,
    onExitMatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        onExitMatch()
    }

    val map = remember(mapId) { MapLibrary.byId(mapId) }
    val engine = remember(mapId, localUid) {
        GameEngine(
            map = map,
            localUid = localUid,
            localCallsign = localCallsign,
            localAccentHex = localAccentHex,
            onMerchPickedUp = { dropId, merchId -> onMerchPickedUp(roomCode, dropId, merchId) },
            onScoreMilestone = onScoreMilestone,
        )
    }

    // Keep operator cosmetics synced
    LaunchedEffect(localCallsign, localAccentHex) {
        engine.localCallsign = localCallsign
        engine.localAccentHex = localAccentHex
    }

    // Keep online squad & claimed Merch crates synced
    LaunchedEffect(remotePlayers) {
        engine.remotePlayers = remotePlayers
    }
    LaunchedEffect(dropClaims) {
        engine.applyRemoteDrops(dropClaims.map { it.id }.toSet())
    }

    // Flush pending stats when exiting screen
    DisposableEffect(Unit) {
        onDispose { engine.flushPendingStats() }
    }

    var frameTick by remember { mutableLongStateOf(0L) }
    var hud by remember { mutableStateOf(engine.snapshotHud()) }
    var showEmotePicker by remember { mutableStateOf(false) }

    // 60 FPS Game Loop
    LaunchedEffect(engine) {
        var lastNanos = 0L
        var hudAccum = 0f
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    engine.step(dt)
                    hudAccum += dt
                    if (hudAccum >= 0.08f) {
                        hudAccum = 0f
                        hud = engine.snapshotHud()
                    }
                    frameTick = nanos
                }
                lastNanos = nanos
            }
        }
    }

    // Throttled live multiplayer presence sync (~3 Hz)
    LaunchedEffect(roomCode, memberUids) {
        if (roomCode != null) {
            while (true) {
                onPublishPresence(roomCode, engine.buildLocalPresence(roomCode, memberUids))
                delay(320L)
            }
        }
    }

    var stickOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(map.waterDeepHex)),
    ) {
        // Full-bleed game world canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick to redraw at 60 FPS
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            drawAtlasWorld(engine)
        }

        // Top HUD row
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            // Left: Back + Status + HP/Shield
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF07111E).copy(alpha = 0.78f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            engine.flushPendingStats()
                            onExitMatch()
                        },
                        modifier = Modifier.testTag("game_exit_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_leave_match),
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.padding(end = 8.dp)) {
                        Text(
                            text = "${map.name}${if (roomCode != null) " · $roomCode" else ""}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                        Text(
                            text = "${hud.mode.label}  ·  ${hud.score} XP  ·  ${hud.tags} Tags",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF38BDF8),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("HP", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                    LinearProgressIndicator(
                        progress = { hud.hp / 100f },
                        color = Color(0xFF34D399),
                        trackColor = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .width(72.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                    Text("SHD", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                    LinearProgressIndicator(
                        progress = { hud.shield / 100f },
                        color = Color(0xFF38BDF8),
                        trackColor = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .width(56.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                }
                if (hud.mode == OperatorMode.DIVE) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("O₂", style = MaterialTheme.typography.labelSmall, color = Color(0xFF7DD3FC))
                        LinearProgressIndicator(
                            progress = { hud.breath },
                            color = Color(0xFF7DD3FC),
                            trackColor = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .width(110.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }
                }
            }

            // Right: Live circular radar minimap
            Canvas(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape),
            ) {
                @Suppress("UNUSED_EXPRESSION")
                frameTick
                drawAtlasMinimap(engine)
            }
        }

        // Merch Pickup Celebratory Banner
        AnimatedVisibility(
            visible = hud.lastMerchName != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 112.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0F172A).copy(alpha = 0.92f))
                    .border(1.5.dp, Color(0xFFFACC15), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Checkroom, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size(18.dp))
                Text(
                    text = "MERCH UNLOCKED: ${hud.lastMerchName.orEmpty()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFFACC15),
                )
            }
        }

        // Bottom Controls Layer
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            // Left: Virtual Thumbstick
            val maxStickRadius = 56f
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF07111E).copy(alpha = 0.50f))
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                stickOffset = Offset.Zero
                                engine.moveX = 0f
                                engine.moveY = 0f
                            },
                            onDragCancel = {
                                stickOffset = Offset.Zero
                                engine.moveX = 0f
                                engine.moveY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val next = stickOffset + dragAmount
                                val dist = hypot(next.x, next.y)
                                val clamped = if (dist > maxStickRadius) {
                                    Offset(next.x / dist * maxStickRadius, next.y / dist * maxStickRadius)
                                } else next
                                stickOffset = clamped
                                engine.moveX = clamped.x / maxStickRadius
                                engine.moveY = clamped.y / maxStickRadius
                            },
                        )
                    }
                    .testTag("game_joystick"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(stickOffset.x.roundToInt(), stickOffset.y.roundToInt()) }
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8).copy(alpha = 0.85f))
                        .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                )
            }

            // Right: Action cluster (Contextual Vehicle / Dive / Boost / Emote / Fire)
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Emote tray popup
                AnimatedVisibility(visible = showEmotePicker) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF0F172A).copy(alpha = 0.88f))
                            .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(50))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        GameEmote.entries.forEach { emote ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        engine.sendEmote(emote)
                                        showEmotePicker = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(emote.symbol, style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B))
                            }
                        }
                    }
                }

                // Secondary contextual buttons row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Emote Signal button
                    ActionCirclePill(
                        label = "MSG",
                        color = Color(0xFFF59E0B),
                        testTag = "game_emote_button",
                        onClick = { showEmotePicker = !showEmotePicker },
                    ) {
                        Icon(Icons.Outlined.WavingHand, contentDescription = "Signal", tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                    }

                    // Dive / Surface button (when swimming or in submarine)
                    if (hud.canDive) {
                        ActionCirclePill(
                            label = if (hud.isSubmerged) "UP" else "DIVE",
                            color = Color(0xFF7DD3FC),
                            testTag = "game_dive_button",
                            onClick = { engine.toggleDive() },
                        ) {
                            Icon(Icons.Outlined.Pool, contentDescription = "Dive", tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp))
                        }
                    }

                    // Enter / Exit Vehicle button
                    val showVehicleBtn = hud.nearbyVehicle != null || engine.activeVehicle != null
                    if (showVehicleBtn) {
                        val vIcon = when (engine.activeVehicle?.type ?: hud.nearbyVehicle) {
                            VehicleType.CAR -> Icons.Outlined.DirectionsCar
                            VehicleType.HELI -> Icons.Outlined.Flight
                            VehicleType.SUB -> Icons.Outlined.Sailing
                            null -> Icons.Outlined.DirectionsCar
                        }
                        ActionCirclePill(
                            label = if (engine.activeVehicle != null) "EXIT" else "RIDE",
                            color = Color(0xFF34D399),
                            testTag = "game_vehicle_button",
                            onClick = { engine.toggleVehicle() },
                        ) {
                            Icon(vIcon, contentDescription = "Vehicle", tint = Color(0xFF34D399), modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Primary row: BOOST + FIRE trigger
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0E1D30).copy(alpha = 0.85f))
                            .border(2.dp, Color(0xFF38BDF8).copy(alpha = hud.boostReady), CircleShape)
                            .clickable { engine.triggerBoost() }
                            .testTag("game_boost_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Bolt, contentDescription = "Boost", tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                            Text("DASH", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }

                    // Hold-to-fire pulse trigger
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFB7185).copy(alpha = 0.88f))
                            .border(2.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    engine.firingHeld = true
                                    engine.fireWeapon()
                                    waitForUpOrCancellation()
                                    engine.firingHeld = false
                                }
                            }
                            .testTag("game_fire_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.GpsFixed, contentDescription = stringResource(R.string.action_fire), tint = Color.White, modifier = Modifier.size(28.dp))
                            Text("FIRE", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionCirclePill(
    label: String,
    color: Color,
    testTag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(Color(0xFF07111E).copy(alpha = 0.84f))
            .border(1.5.dp, color, CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            icon()
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
