package com.lyldz.cuha.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.lyldz.cuha.R
import com.lyldz.cuha.data.StrokeMode
import com.lyldz.cuha.render.BilliardsGLView
import com.lyldz.cuha.render.TurnPhase
import com.lyldz.cuha.rules.BallGroup
import com.lyldz.cuha.rules.GameMode
import kotlinx.coroutines.delay
import kotlin.math.abs
import java.util.Locale

@Composable
fun GameScreen(
    uiState: GameUiState,
    viewModel: GameViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    val glView = remember {
        BilliardsGLView(context, viewModel.controller).also {
            viewModel.attachGlView(it)
        }
    }

    DisposableEffect(lifecycleOwner, glView) {
        val owner = lifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    val hud = uiState.hud
    val settings = uiState.settings
    val accentColor = Color(settings.tableTheme.accentHex)
    val playerCanAct = hud.phase == TurnPhase.AIMING &&
        !(hud.mode == GameMode.EIGHT_BALL_AI && hud.currentPlayer == 2)

    var visibleToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(hud.toastCounter) {
        val msg = hud.toastMessage
        if (hud.toastCounter > 0L && !msg.isNullOrBlank()) {
            visibleToast = msg
            delay(2300L)
            visibleToast = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A110F))
    ) {
        // 1. 3B OpenGL ES 3.0 Sahne
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Kanat Yerleşimli Minimal HUD (Çuhayı %100 açık bırakır)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            if (!settings.leftHandedLayout) {
                AimUtilityWing(uiState, accentColor, playerCanAct, viewModel)
                Spacer(Modifier.weight(1f))
                StrokeWing(uiState, accentColor, playerCanAct, viewModel)
            } else {
                StrokeWing(uiState, accentColor, playerCanAct, viewModel)
                Spacer(Modifier.weight(1f))
                AimUtilityWing(uiState, accentColor, playerCanAct, viewModel)
            }
        }

        // 3. Büyütülmüş Beyaz Top Vuruş Noktası Seçici
        if (uiState.showTipPicker) {
            val align = if (!settings.leftHandedLayout) Alignment.BottomStart else Alignment.BottomEnd
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 96.dp, vertical = 14.dp)
            ) {
                TipPrecisionPopover(
                    tipOffsetX = hud.tipOffsetX,
                    tipOffsetY = hud.tipOffsetY,
                    isMiscueRisk = hud.isMiscueRisk,
                    onOffsetChange = { x, y -> viewModel.setTipOffset(x, y) },
                    onReset = { viewModel.resetTipOffset() },
                    onClose = { viewModel.setShowTipPicker(false) },
                    modifier = Modifier.align(align)
                )
            }
        }

        // 4. Kısa Üst Bilgi Hapı (Tıklamayı engellemez)
        AnimatedVisibility(
            visible = visibleToast != null || hud.needsPocketCall || hud.ballInHand,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 6.dp)
        ) {
            val bannerText = visibleToast ?: when {
                hud.needsPocketCall && hud.calledPocketIndex < 0 -> stringResource(R.string.call_pocket_prompt)
                hud.ballInHand && hud.ballInHandBehindHeadString -> stringResource(R.string.ball_in_hand_kitchen)
                hud.ballInHand -> stringResource(R.string.ball_in_hand_hint)
                else -> ""
            }
            if (bannerText.isNotEmpty()) {
                Text(
                    text = bannerText,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xD90E1815))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }
        }

        // 5. Oyun Bitiş Kartı
        if (hud.winner != 0 && !uiState.showModeDialog) {
            val winName = when {
                hud.winner == 1 -> stringResource(R.string.player_1)
                hud.mode == GameMode.EIGHT_BALL_AI -> stringResource(R.string.player_ai)
                else -> stringResource(R.string.player_2)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99050A09))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xF50E1715))
                        .border(1.5.dp, accentColor, RoundedCornerShape(20.dp))
                        .padding(24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.win_banner, winName),
                        color = accentColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(hud.statusMessage, color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.startNewGame(hud.mode, hud.aiDifficulty) },
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color(0xFF0A110F))
                        ) {
                            Text(stringResource(R.string.play_again), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { viewModel.setShowModeDialog(true) }) {
                            Text(stringResource(R.string.menu), color = TextPrimary)
                        }
                    }
                }
            }
        }

        // 6. Mod Seçim Menüsü, Fizik Dizilimleri ve Ayarlar
        if (uiState.showModeDialog) {
            ModeMenuOverlay(
                aiDifficulty = hud.aiDifficulty,
                hasActiveGame = hud.winner == 0,
                onSelectAi = { diff -> viewModel.startNewGame(GameMode.EIGHT_BALL_AI, diff) },
                onSelectTwoPlayer = { viewModel.startNewGame(GameMode.EIGHT_BALL_TWO_PLAYER) },
                onSelectPractice = { viewModel.startNewGame(GameMode.PRACTICE) },
                onOpenSettings = { viewModel.setShowSettingsSheet(true) },
                onDismiss = { viewModel.setShowModeDialog(false) }
            )
        }

        if (uiState.showPresetsSheet) {
            PracticePresetsOverlay(
                onSelectPreset = { preset -> viewModel.loadPracticePreset(preset) },
                onDismiss = { viewModel.setShowPresetsSheet(false) }
            )
        }

        if (uiState.showSettingsSheet) {
            SettingsOverlay(
                settings = settings,
                updateStatus = uiState.updateStatus,
                onSetTheme = viewModel::setTheme,
                onSetTableSize = viewModel::setTableSize,
                onSetPhysicsProfile = viewModel::setPhysicsProfile,
                onSetStrokeMode = viewModel::setStrokeMode,
                onSetSensitivity = viewModel::setPushSensitivity,
                onSetAimGuide = viewModel::setAimGuideLevel,
                onToggleCallPocket = viewModel::setCallPocketEnabled,
                onToggleLeftHanded = viewModel::setLeftHandedLayout,
                onToggleTelemetry = viewModel::setShowTelemetry,
                onToggleSound = viewModel::setSoundEnabled,
                onToggleHaptics = viewModel::setHapticsEnabled,
                onCheckUpdates = viewModel::checkForUpdates,
                onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                onDismiss = { viewModel.setShowSettingsSheet(false) }
            )
        }
    }
}

@Composable
private fun AimUtilityWing(
    uiState: GameUiState,
    accentColor: Color,
    playerCanAct: Boolean,
    viewModel: GameViewModel
) {
    val hud = uiState.hud
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .width(82.dp)
            .fillMaxHeight()
    ) {
        // Üst: Menü + Sıra & Grup Göstergesi
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(GlassBg)
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = { viewModel.setShowModeDialog(true) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.menu), tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
                val turnTag = when {
                    hud.mode == GameMode.PRACTICE -> "ANT"
                    hud.currentPlayer == 1 -> "O1"
                    hud.mode == GameMode.EIGHT_BALL_AI -> "YZ"
                    else -> "O2"
                }
                Text(
                    text = turnTag,
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            if (hud.mode != GameMode.PRACTICE) {
                val curGroup = if (hud.currentPlayer == 1) hud.player1Group else hud.player2Group
                val activeBalls = when (curGroup) {
                    BallGroup.SOLIDS -> hud.solidsRemaining
                    BallGroup.STRIPES -> hud.stripesRemaining
                    BallGroup.OPEN -> emptyList()
                }
                if (activeBalls.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                    ) {
                        activeBalls.take(7).forEach { id ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ballMiniColor(id))
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (curGroup == BallGroup.OPEN) "Açık" else "8-TOP",
                        color = if (curGroup == BallGroup.OPEN) TextSecondary else accentColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Orta: İnce Ayar Tekerleği
        FineAimWheel(
            enabled = playerCanAct,
            accentColor = accentColor,
            onDeltaAzimuthRad = viewModel::adjustAzimuthDelta
        )

        // Alt: Beyaz Top Vuruş Noktası + Eğim Göstergesi
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TipMiniButton(
                tipOffsetX = hud.tipOffsetX,
                tipOffsetY = hud.tipOffsetY,
                isMiscueRisk = hud.isMiscueRisk,
                onClick = viewModel::toggleTipPicker
            )
            ElevationMiniControl(
                elevationDeg = hud.elevationDeg,
                minElevationDeg = hud.minElevationDeg,
                enabled = playerCanAct,
                accentColor = accentColor,
                onElevationDegChanged = viewModel::setElevationDeg
            )
        }
    }
}

@Composable
private fun StrokeWing(
    uiState: GameUiState,
    accentColor: Color,
    playerCanAct: Boolean,
    viewModel: GameViewModel
) {
    val hud = uiState.hud
    val settings = uiState.settings
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
    ) {
        // Üst: Hız modu hızlı geçiş + Antrenman araçları
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val modeLabel = if (settings.strokeMode == StrokeMode.DYNAMIC_PUSH) {
                stringResource(R.string.stroke_mode_push)
            } else {
                stringResource(R.string.stroke_mode_pullback)
            }
            Text(
                text = modeLabel,
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(GlassBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                    .clickable(onClick = viewModel::toggleStrokeModeQuick)
                    .padding(vertical = 6.dp)
            )

            if (hud.mode == GameMode.PRACTICE) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassBg)
                        .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                        .padding(vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = viewModel::undoPracticeShot,
                        enabled = hud.canUndo && playerCanAct,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.undo_shot),
                            tint = if (hud.canUndo) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = viewModel::replayPracticeShot,
                        enabled = hud.canReplay && playerCanAct,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Replay,
                            contentDescription = stringResource(R.string.replay_shot),
                            tint = if (hud.canReplay) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setShowPresetsSheet(true) },
                        enabled = playerCanAct,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = stringResource(R.string.presets_title),
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Ana vuruş kanalı
        DualSafetyStrokeChannel(
            enabled = playerCanAct,
            strokeMode = settings.strokeMode,
            sensitivity = settings.pushSensitivity,
            accentColor = accentColor,
            onTickHaptic = { viewModel.hapticEngine.tick(settings.hapticsEnabled) },
            onPullbackChanged = viewModel::setCuePullbackNormalized,
            onStrike = viewModel::fireShot,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 6.dp)
        )

        // Alt: Canlı Telemetri
        if (settings.showTelemetry) {
            val spinDesc = buildSpinSummary(hud.tipOffsetX, hud.tipOffsetY)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(GlassBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 4.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${String.format(Locale.ROOT, "%.1f", hud.azimuthDeg)}° · θ${hud.elevationDeg.toInt()}°",
                    color = TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (hud.lastShotSpeedMps > 0.05f) {
                        "${String.format(Locale.ROOT, "%.1f", hud.lastShotSpeedMps)} m/s · $spinDesc"
                    } else {
                        spinDesc
                    },
                    color = TextSecondary,
                    fontSize = 8.sp
                )
            }
        }
    }
}

private fun buildSpinSummary(x: Float, y: Float): String {
    val v = when {
        y > 0.15f -> "Üst"
        y < -0.15f -> "Alt"
        else -> "Orta"
    }
    val h = when {
        x > 0.15f -> "+Sağ"
        x < -0.15f -> "+Sol"
        else -> ""
    }
    return if (abs(x) <= 0.15f && abs(y) <= 0.15f) "Merkez" else "$v$h"
}

private fun ballMiniColor(id: Int): Color = when (id) {
    1, 9 -> Color(0xFFF2BC16)
    2, 10 -> Color(0xFF2563EB)
    3, 11 -> Color(0xFFDC2626)
    4, 12 -> Color(0xFF9333EA)
    5, 13 -> Color(0xFFF97316)
    6, 14 -> Color(0xFF16A34A)
    7, 15 -> Color(0xFF991B1B)
    else -> Color(0xFF1F2937)
}
