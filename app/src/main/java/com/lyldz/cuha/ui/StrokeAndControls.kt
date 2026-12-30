package com.lyldz.cuha.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyldz.cuha.R
import com.lyldz.cuha.data.PushSensitivity
import com.lyldz.cuha.data.StrokeMode
import com.lyldz.cuha.physics.PhysicsConstants
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import java.util.Locale

val GlassBg = Color(0xCC0C1513)
val GlassBorder = Color(0x40D4AF37)
val TextPrimary = Color(0xFFF3EFE6)
val TextSecondary = Color(0xFFA6B8B0)

@Composable
fun FineAimWheel(
    enabled: Boolean,
    accentColor: Color,
    onDeltaAzimuthRad: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var scrollPhase by remember { mutableFloatStateOf(0f) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(GlassBg)
            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Text(
            text = stringResource(R.string.fine_aim_label),
            color = TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(82.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF15221E))
                .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        scrollPhase += dragAmount.y
                        // 1 dp sürükleme ~ 0.11 derece ince açı ayarı
                        val deltaDeg = (dragAmount.y / density) * 0.11
                        onDeltaAzimuthRad(deltaDeg * PI / 180.0)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 12f
                val offset = ((scrollPhase % step) + step) % step
                var y = offset
                while (y < size.height) {
                    val alpha = 1f - abs(y - size.height * 0.5f) / (size.height * 0.65f)
                    drawLine(
                        color = accentColor.copy(alpha = alpha.coerceIn(0.12f, 0.78f)),
                        start = Offset(6f, y),
                        end = Offset(size.width - 6f, y),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                    y += step
                }
            }
        }
    }
}

@Composable
fun ElevationMiniControl(
    elevationDeg: Float,
    minElevationDeg: Float,
    enabled: Boolean,
    accentColor: Color,
    onElevationDegChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(GlassBg)
            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val delta = -(dragAmount.y / density) * 0.45f
                    val next = (elevationDeg + delta).coerceIn(minElevationDeg, 60f)
                    onElevationDegChanged(next)
                }
            }
    ) {
        Text(
            text = "${elevationDeg.toInt()}°",
            color = if (elevationDeg <= minElevationDeg + 0.8f && minElevationDeg > 4f) {
                Color(0xFFFBBF24)
            } else {
                TextPrimary
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        // Yandan görünüm: beyaz top ve yükselen ıstaka silüeti (tepe kamerada açı hissiyatı verir)
        Canvas(
            modifier = Modifier
                .width(50.dp)
                .height(34.dp)
        ) {
            val groundY = size.height - 4f
            // Çuha çizgisi
            drawLine(
                color = Color(0xFF4ADE80).copy(alpha = 0.45f),
                start = Offset(2f, groundY),
                end = Offset(size.width - 2f, groundY),
                strokeWidth = 1.5f
            )
            val ballR = 7f
            val bx = size.width - 12f
            val by = groundY - ballR
            drawCircle(
                color = Color(0xFFF6F1E0),
                radius = ballR,
                center = Offset(bx, by)
            )
            val rad = (elevationDeg * PI / 180.0).toFloat()
            val tipX = bx - ballR - 2f
            val tipY = by
            val stickLen = 30f
            val endX = tipX - cos(rad) * stickLen
            val endY = (tipY - sin(rad) * stickLen).coerceAtLeast(3f)
            drawLine(
                color = accentColor,
                start = Offset(tipX, tipY),
                end = Offset(endX, endY),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
        Text(
            text = stringResource(R.string.elevation_label),
            color = TextSecondary,
            fontSize = 9.sp
        )
    }
}

@Composable
fun TipMiniButton(
    tipOffsetX: Float,
    tipOffsetY: Float,
    isMiscueRisk: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(GlassBg)
            .border(
                width = 1.5.dp,
                color = if (isMiscueRisk) Color(0xFFEF4444) else GlassBorder,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(5.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.48f
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFDF7), Color(0xFFD8D0BC)),
                    center = Offset(c.x - r * 0.25f, c.y - r * 0.25f),
                    radius = r * 1.4f
                ),
                radius = r,
                center = c
            )
            // Çarpı kılavuzu
            drawLine(
                color = Color(0x33000000),
                start = Offset(c.x - r * 0.7f, c.y),
                end = Offset(c.x + r * 0.7f, c.y),
                strokeWidth = 1f
            )
            drawLine(
                color = Color(0x33000000),
                start = Offset(c.x, c.y - r * 0.7f),
                end = Offset(c.x, c.y + r * 0.7f),
                strokeWidth = 1f
            )
            val dotX = c.x + tipOffsetX * r * PhysicsConstants.MAX_TIP_OFFSET_RATIO.toFloat()
            val dotY = c.y - tipOffsetY * r * PhysicsConstants.MAX_TIP_OFFSET_RATIO.toFloat()
            drawCircle(
                color = if (isMiscueRisk) Color(0xFFDC2626) else Color(0xFF1D4ED8),
                radius = 4.2f,
                center = Offset(dotX, dotY)
            )
        }
    }
}

@Composable
fun TipPrecisionPopover(
    tipOffsetX: Float,
    tipOffsetY: Float,
    isMiscueRisk: Boolean,
    onOffsetChange: (Double, Double) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(196.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF00B1412))
            .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.tip_picker_title),
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))

        var boxSize by remember { mutableStateOf(IntSize(136, 136)) }
        Box(
            modifier = Modifier
                .size(136.dp)
                .onSizeChanged { boxSize = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun dispatch(pos: Offset) {
                            val cx = boxSize.width * 0.5f
                            val cy = boxSize.height * 0.5f
                            val rad = max(1f, minOf(cx, cy) - 8f)
                            var nx = ((pos.x - cx) / rad)
                            var ny = -((pos.y - cy) / rad)
                            val mag = hypot(nx, ny)
                            if (mag > 1f) {
                                nx /= mag
                                ny /= mag
                            }
                            onOffsetChange(nx.toDouble(), ny.toDouble())
                        }
                        dispatch(down.position)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pt = ev.changes.firstOrNull() ?: break
                            if (!pt.pressed) break
                            dispatch(pt.position)
                            pt.consume()
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val rad = size.minDimension * 0.46f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFFEF9), Color(0xFFCBC2AC)),
                        center = Offset(c.x - rad * 0.25f, c.y - rad * 0.25f),
                        radius = rad * 1.4f
                    ),
                    radius = rad,
                    center = c
                )
                // Miscue sınır halkası (0.55R / 0.68R)
                val miscueRatio = (PhysicsConstants.MISCUE_RADIUS_RATIO / PhysicsConstants.MAX_TIP_OFFSET_RATIO).toFloat()
                drawCircle(
                    color = Color(0x99EF4444),
                    radius = rad * miscueRatio,
                    center = c,
                    style = Stroke(
                        width = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                )
                drawLine(Color(0x30000000), Offset(c.x - rad, c.y), Offset(c.x + rad, c.y), 1.5f)
                drawLine(Color(0x30000000), Offset(c.x, c.y - rad), Offset(c.x, c.y + rad), 1.5f)

                val px = c.x + tipOffsetX * rad
                val py = c.y - tipOffsetY * rad
                drawCircle(
                    color = if (isMiscueRisk) Color(0xFFDC2626) else Color(0xFF2563EB),
                    radius = 9f,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = Color.White,
                    radius = 9f,
                    center = Offset(px, py),
                    style = Stroke(width = 2f)
                )
            }
        }

        if (isMiscueRisk) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.tip_miscue_warn),
                color = Color(0xFFF87171),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.tip_reset), color = Color(0xFF93C5FD), fontSize = 11.sp)
            }
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.close), color = TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun DualSafetyStrokeChannel(
    enabled: Boolean,
    strokeMode: StrokeMode,
    sensitivity: PushSensitivity,
    accentColor: Color,
    onTickHaptic: () -> Unit,
    onPullbackChanged: (Float) -> Unit,
    onStrike: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    var channelSize by remember { mutableStateOf(IntSize(1, 200)) }
    var handleNorm by remember { mutableFloatStateOf(0f) }
    var isCocked by remember { mutableStateOf(false) }
    var isCancelled by remember { mutableStateOf(false) }
    var liveSpeedMps by remember { mutableFloatStateOf(0f) }

    val statusText = when {
        isCancelled -> "İPTAL"
        strokeMode == StrokeMode.DYNAMIC_PUSH && isCocked -> stringResource(R.string.stroke_ready)
        strokeMode == StrokeMode.DYNAMIC_PUSH -> stringResource(R.string.stroke_pull)
        liveSpeedMps > 0.1f -> "${String.format(Locale.ROOT, "%.1f", liveSpeedMps)} m/s"
        else -> stringResource(R.string.stroke_pull)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(GlassBg)
            .border(
                width = 1.dp,
                color = when {
                    isCancelled -> Color(0x88EF4444)
                    isCocked -> Color(0xAA4ADE80)
                    else -> GlassBorder
                },
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Text(
            text = statusText,
            color = when {
                isCancelled -> Color(0xFFF87171)
                isCocked -> Color(0xFF4ADE80)
                else -> accentColor
            },
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .width(56.dp)
                .weight(1f)
                .onSizeChanged { channelSize = it }
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF101B18))
                .pointerInput(enabled, strokeMode, sensitivity) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val h = max(80f, channelSize.height.toFloat())
                        val topStrikeY = h * 0.16f
                        val usableH = h * 0.76f
                        val startX = down.position.x
                        val startY = down.position.y
                        var prevY = startY
                        var prevTimeMs = SystemClock.uptimeMillis()
                        var localCocked = false
                        var localCancelled = false
                        val velSamples = ArrayDeque<Pair<Long, Float>>()

                        handleNorm = 0f
                        isCocked = false
                        isCancelled = false
                        liveSpeedMps = 0f

                        var fired = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull() ?: break
                            val nowMs = SystemClock.uptimeMillis()

                            if (!ch.pressed) {
                                // Parmak kaldırıldı
                                if (!localCancelled && !fired && strokeMode == StrokeMode.CLASSIC_PULLBACK) {
                                    val finalNorm = handleNorm
                                    if (finalNorm >= 0.08f) {
                                        val spd = PhysicsConstants.MIN_CUE_SPEED +
                                            finalNorm.toDouble().pow(1.22) *
                                            (PhysicsConstants.MAX_CUE_SPEED - PhysicsConstants.MIN_CUE_SPEED)
                                        onStrike(spd)
                                    }
                                }
                                handleNorm = 0f
                                isCocked = false
                                isCancelled = false
                                liveSpeedMps = 0f
                                onPullbackChanged(0f)
                                break
                            }
                            ch.consume()

                            val curX = ch.position.x
                            val curY = ch.position.y
                            if (!localCancelled && abs(curX - startX) > 48f * density) {
                                localCancelled = true
                                isCancelled = true
                                isCocked = false
                                onPullbackChanged(0f)
                                onTickHaptic()
                            }
                            if (localCancelled) {
                                prevY = curY
                                prevTimeMs = nowMs
                                continue
                            }

                            if (strokeMode == StrokeMode.DYNAMIC_PUSH) {
                                val downDp = (curY - startY) / density
                                val norm = ((curY - topStrikeY) / usableH).coerceIn(0f, 1f)
                                handleNorm = norm
                                onPullbackChanged(norm)

                                if (!localCocked && downDp >= 26f) {
                                    localCocked = true
                                    isCocked = true
                                    onTickHaptic()
                                }

                                val dtSec = ((nowMs - prevTimeMs) / 1000f).coerceAtLeast(0.004f)
                                val vyUpDp = ((prevY - curY) / density) / dtSec
                                if (vyUpDp > 0f) {
                                    velSamples.addLast(nowMs to vyUpDp)
                                }
                                while (velSamples.isNotEmpty() && nowMs - velSamples.first().first > 80L) {
                                    velSamples.removeFirst()
                                }
                                val peakUpDp = velSamples.maxOfOrNull { it.second } ?: 0f
                                val scaledPeak = peakUpDp * sensitivity.gain
                                val mappedRatio = ((scaledPeak - 80f) / 1750f).toDouble().coerceIn(0.0, 1.0)
                                val previewSpd = if (scaledPeak > 80f) {
                                    PhysicsConstants.MIN_CUE_SPEED +
                                        mappedRatio.pow(0.84) *
                                        (PhysicsConstants.MAX_CUE_SPEED - PhysicsConstants.MIN_CUE_SPEED)
                                } else 0.0
                                liveSpeedMps = previewSpd.toFloat()

                                // Temas çizgisine dönüşte ateşle
                                val crossedStrike = curY <= topStrikeY ||
                                    (curY <= startY + 6f * density && vyUpDp > 40f)
                                if (localCocked && crossedStrike) {
                                    if (scaledPeak > 85f) {
                                        fired = true
                                        onStrike(previewSpd.coerceIn(PhysicsConstants.MIN_CUE_SPEED, PhysicsConstants.MAX_CUE_SPEED))
                                        handleNorm = 0f
                                        isCocked = false
                                        onPullbackChanged(0f)
                                        break
                                    } else {
                                        // Çok yavaş geri dönüldü -> kazara vuruşu önle
                                        localCocked = false
                                        isCocked = false
                                    }
                                }
                            } else {
                                // KLASİK ÇEK-BIRAK
                                val pullNorm = ((curY - startY) / (h * 0.74f)).coerceIn(0f, 1f)
                                handleNorm = pullNorm
                                onPullbackChanged(pullNorm)
                                liveSpeedMps = (PhysicsConstants.MIN_CUE_SPEED +
                                    pullNorm.toDouble().pow(1.22) *
                                    (PhysicsConstants.MAX_CUE_SPEED - PhysicsConstants.MIN_CUE_SPEED)).toFloat()
                            }

                            prevY = curY
                            prevTimeMs = nowMs
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val strikeY = h * 0.16f
                val bottomY = h * 0.92f
                val handleY = strikeY + handleNorm * (bottomY - strikeY)

                // Güç/Hız skalası
                val ratio = ((liveSpeedMps - PhysicsConstants.MIN_CUE_SPEED.toFloat()) /
                    (PhysicsConstants.MAX_CUE_SPEED - PhysicsConstants.MIN_CUE_SPEED).toFloat())
                    .coerceIn(0f, 1f)
                if (ratio > 0.02f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFFEF4444), Color(0xFFFBBF24), Color(0xFF22C55E))
                        ),
                        topLeft = Offset(4f, bottomY - ratio * (bottomY - strikeY)),
                        size = Size(5f, ratio * (bottomY - strikeY)),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }

                // Temas çizgisi
                drawLine(
                    color = Color(0xCC4ADE80),
                    start = Offset(10f, strikeY),
                    end = Offset(w - 6f, strikeY),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )

                // Mini ıstaka sapı çizimi
                val cx = w * 0.54f
                drawLine(
                    color = Color(0xFFE5C185),
                    start = Offset(cx, handleY),
                    end = Offset(cx, (handleY + 46f).coerceAtMost(h - 4f)),
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF2B1B14),
                    start = Offset(cx, (handleY + 22f).coerceAtMost(h - 4f)),
                    end = Offset(cx, (handleY + 46f).coerceAtMost(h - 4f)),
                    strokeWidth = 10f,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = if (isCocked) Color(0xFF4ADE80) else accentColor,
                    radius = 6f,
                    center = Offset(cx, handleY)
                )
            }
        }

        Spacer(Modifier.height(3.dp))
        Text(
            text = if (liveSpeedMps > 0.1f) {
                "${String.format(Locale.ROOT, "%.1f", liveSpeedMps)} m/s"
            } else {
                stringResource(R.string.stroke_cancel)
            },
            color = if (liveSpeedMps > 0.1f) TextPrimary else TextSecondary,
            fontSize = 8.sp,
            textAlign = TextAlign.Center
        )
    }
}
