package com.antigravity.templedash.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.antigravity.templedash.game.GamePhase
import com.antigravity.templedash.game.HudSnapshot
import com.antigravity.templedash.game.ScoreStore
import com.antigravity.templedash.game.SoundEffects
import com.antigravity.templedash.game.TempleDashEngine
import com.antigravity.templedash.ui.theme.EmeraldSafe
import com.antigravity.templedash.ui.theme.GoldPrimary
import com.antigravity.templedash.ui.theme.TurquoiseAccent
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TempleDashScreen() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val scoreStore = remember { ScoreStore(context) }
    val soundFx = remember { SoundEffects() }
    val engine = remember { TempleDashEngine(initialScores = scoreStore.load()) }

    var hud by remember { mutableStateOf(engine.snapshotHud()) }
    var frameTick by remember { mutableIntStateOf(0) }
    var isMuted by remember { mutableStateOf(false) }

    val swipeThresholdPx = with(density) { 28.dp.toPx() }

    // Clean up AudioTrack thread when composable leaves
    DisposableEffect(Unit) {
        onDispose { soundFx.release() }
    }

    // Auto-pause when user leaves the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && engine.phase == GamePhase.PLAYING) {
                engine.pause()
                hud = engine.snapshotHud()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Main 60-120Hz Compose frame loop
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var lastHudUpdate = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = (now - lastNanos) / 1_000_000_000f
                    engine.update(dt)

                    for (ev in engine.consumeEvents()) {
                        when (ev) {
                            TempleDashEngine.GameEvent.CoinPicked -> {
                                soundFx.playCoin()
                            }
                            TempleDashEngine.GameEvent.Jumped -> {
                                soundFx.playJump()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            TempleDashEngine.GameEvent.Slid -> {
                                soundFx.playSlide()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            TempleDashEngine.GameEvent.LaneMoved -> {
                                soundFx.playLane()
                            }
                            TempleDashEngine.GameEvent.PowerUpPicked -> {
                                soundFx.playPowerUp()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            TempleDashEngine.GameEvent.ObstacleSmashed -> {
                                soundFx.playSmash()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            TempleDashEngine.GameEvent.Crashed -> {
                                soundFx.playCrash()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            is TempleDashEngine.GameEvent.RunEnded -> {
                                val (updated, isNewBest) = scoreStore.recordRun(
                                    score = ev.score,
                                    distance = ev.distance,
                                    coinsCollected = ev.coins
                                )
                                engine.applyRecordedScores(updated, isNewBest)
                                hud = engine.snapshotHud()
                            }
                        }
                    }

                    // Trigger Canvas redraw every frame
                    frameTick++

                    // Refresh Compose HUD text at ~15 Hz to keep GC tiny
                    if (now - lastHudUpdate > 65_000_000L) {
                        hud = engine.snapshotHud()
                        lastHudUpdate = now
                    }
                }
                lastNanos = now
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var totalDx = 0f
                var totalDy = 0f
                var gestureHandled = false

                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                        gestureHandled = false
                    },
                    onDrag = { change, dragAmount ->
                        if (engine.phase != GamePhase.PLAYING) return@detectDragGestures
                        change.consume()
                        if (gestureHandled) return@detectDragGestures
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y

                        if (abs(totalDx) >= swipeThresholdPx || abs(totalDy) >= swipeThresholdPx) {
                            gestureHandled = true
                            if (abs(totalDx) > abs(totalDy)) {
                                if (totalDx > 0f) engine.moveRight() else engine.moveLeft()
                            } else {
                                if (totalDy < 0f) engine.jump() else engine.slide()
                            }
                        }
                    }
                )
            }
    ) {
        // Full-screen hardware-accelerated pseudo-3D game canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick so Compose invalidates draw phase every frame
            val ignored = frameTick
            if (ignored >= 0) {
                renderTempleScene(engine)
            }
        }

        // Crisp floating popups (Coin milestones, Power-ups, Smash!)
        for (ft in engine.floatingTexts) {
            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ft.text,
                    color = Color(ft.colorHex).copy(alpha = ft.life.coerceIn(0f, 1f)),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (ft.xNorm * 360f).roundToInt(),
                            y = ((ft.yNorm - 0.5f) * 1400f).roundToInt()
                        )
                    }
                )
            }
        }

        // Active gameplay HUD
        AnimatedVisibility(
            visible = hud.phase == GamePhase.PLAYING || hud.phase == GamePhase.PAUSED,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Score & Distance pill
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xAA0E1911),
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${hud.score}",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GoldPrimary
                                )
                                Text(
                                    text = "${hud.distanceMeters} m",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE6EBD8)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "● ${hud.coins}",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFE082)
                                )
                                Text(
                                    text = "${hud.speedKmh} km/h",
                                    fontSize = 11.sp,
                                    color = Color(0xFFB5CCB3)
                                )
                            }
                        }
                    }

                    // Mute + Pause controls
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                isMuted = !isMuted
                                soundFx.muted = isMuted
                            },
                            shape = CircleShape,
                            color = Color(0xAA0E1911),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isMuted) "✕" else "♪",
                                    color = if (isMuted) Color(0xFFFF8A80) else Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                if (engine.phase == GamePhase.PLAYING) {
                                    engine.pause()
                                } else {
                                    engine.resume()
                                }
                                hud = engine.snapshotHud()
                            },
                            shape = CircleShape,
                            color = Color(0xAA0E1911),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (hud.phase == GamePhase.PAUSED) "▶" else "❚❚",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Active power-up badges
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hud.shieldActive) {
                        PowerBadge(label = "SHIELD", color = EmeraldSafe)
                    }
                    if (hud.magnetRemaining > 0f) {
                        PowerBadge(
                            label = "MAGNET ${hud.magnetRemaining.toInt() + 1}s",
                            color = TurquoiseAccent
                        )
                    }
                    if (hud.turboRemaining > 0f) {
                        PowerBadge(
                            label = "TURBO ${hud.turboRemaining.toInt() + 1}s",
                            color = GoldPrimary
                        )
                    }
                }
            }
        }

        // Title Screen overlay right over live animated temple runway
        AnimatedVisibility(
            visible = hud.phase == GamePhase.TITLE,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x660B1810),
                                Color(0x22000000),
                                Color(0xBB0A140C)
                            )
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TEMPLE DASH",
                        style = MaterialTheme.typography.displaySmall,
                        color = GoldPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "RUN • DODGE • JUMP • SLIDE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.2.sp,
                        color = Color(0xFFE5F6F3)
                    )
                    if (hud.bestScore > 0) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0x99122416),
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "BEST ${hud.bestScore}  •  ${hud.bestDistance} m  •  ● ${hud.totalCoins}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFE59A),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .padding(bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HintPill("← →  Dodge")
                        HintPill("↑  Jump")
                        HintPill("↓  Slide")
                    }

                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            engine.startRun()
                            hud = engine.snapshotHud()
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = Color(0xFF281800)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                    ) {
                        Text(
                            text = "PLAY",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp
                        )
                    }
                }
            }
        }

        // Pause Modal
        AnimatedVisibility(
            visible = hud.phase == GamePhase.PAUSED,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99060E08)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, GoldPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp)
                        .widthIn(max = 340.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("PAUSED", style = MaterialTheme.typography.headlineSmall, color = GoldPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                engine.resume()
                                hud = engine.snapshotHud()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("RESUME")
                        }
                        OutlinedButton(
                            onClick = {
                                engine.startRun()
                                hud = engine.snapshotHud()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("RESTART")
                        }
                        OutlinedButton(
                            onClick = {
                                engine.returnToTitle()
                                hud = engine.snapshotHud()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("MAIN MENU")
                        }
                    }
                }
            }
        }

        // Game Over Overlay
        AnimatedVisibility(
            visible = hud.phase == GamePhase.GAME_OVER,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA08100A)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.5.dp,
                        if (hud.isNewBest) GoldPrimary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .widthIn(max = 360.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (hud.isNewBest) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = GoldPrimary.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, GoldPrimary)
                            ) {
                                Text(
                                    text = "★ NEW BEST RECORD ★",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GoldPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "RUN OVER",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (hud.deathReason.isNotEmpty()) {
                            Text(
                                text = hud.deathReason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatBox("SCORE", "${hud.score}", GoldPrimary, Modifier.weight(1f))
                            StatBox("DIST", "${hud.distanceMeters}m", TurquoiseAccent, Modifier.weight(1f))
                            StatBox("COINS", "${hud.coins}", Color(0xFFFFE082), Modifier.weight(1f))
                        }

                        Text(
                            text = "Best: ${hud.bestScore}  •  Total Coins: ${hud.totalCoins}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                engine.startRun()
                                hud = engine.snapshotHud()
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldPrimary,
                                contentColor = Color(0xFF281800)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text("PLAY AGAIN", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        }

                        OutlinedButton(
                            onClick = {
                                engine.returnToTitle()
                                hud = engine.snapshotHud()
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text("MAIN MENU")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, color)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun HintPill(text: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0x880C1710),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFF3F6E9),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
    }
}
