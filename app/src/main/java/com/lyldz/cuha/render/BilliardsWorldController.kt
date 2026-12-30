package com.lyldz.cuha.render

import com.lyldz.cuha.audio.HapticEngine
import com.lyldz.cuha.audio.SoundEngine
import com.lyldz.cuha.data.CuhaSettings
import com.lyldz.cuha.physics.BallState
import com.lyldz.cuha.physics.BallStatus
import com.lyldz.cuha.physics.CollisionEvent
import com.lyldz.cuha.physics.CollisionSolver
import com.lyldz.cuha.physics.CueStrikeModel
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.PhysicsProfile
import com.lyldz.cuha.physics.ShotParams
import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.TrajectoryGuide
import com.lyldz.cuha.physics.TrajectoryPreview
import com.lyldz.cuha.physics.Vec3
import com.lyldz.cuha.rules.AiDifficulty
import com.lyldz.cuha.rules.AiOpponent
import com.lyldz.cuha.rules.BallGroup
import com.lyldz.cuha.rules.EightBallRules
import com.lyldz.cuha.rules.EightBallState
import com.lyldz.cuha.rules.GameMode
import com.lyldz.cuha.rules.PracticeManager
import com.lyldz.cuha.rules.PracticePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import java.util.Locale

enum class TurnPhase {
    AIMING,
    AI_THINKING,
    AI_ANIMATING,
    SIMULATING,
    GAME_OVER
}

data class HudSnapshot(
    val mode: GameMode = GameMode.EIGHT_BALL_AI,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val phase: TurnPhase = TurnPhase.AIMING,
    val currentPlayer: Int = 1,
    val player1Group: BallGroup = BallGroup.OPEN,
    val player2Group: BallGroup = BallGroup.OPEN,
    val solidsRemaining: List<Int> = (1..7).toList(),
    val stripesRemaining: List<Int> = (9..15).toList(),
    val eightBallOnTable: Boolean = true,
    val ballInHand: Boolean = false,
    val ballInHandBehindHeadString: Boolean = false,
    val needsPocketCall: Boolean = false,
    val calledPocketIndex: Int = -1,
    val winner: Int = 0,
    val statusMessage: String = "",
    val toastMessage: String? = null,
    val toastCounter: Long = 0L,
    val azimuthDeg: Float = 0f,
    val elevationDeg: Float = 2f,
    val minElevationDeg: Float = 2f,
    val tipOffsetX: Float = 0f,
    val tipOffsetY: Float = 0f,
    val lastShotSpeedMps: Float = 0f,
    val isMiscueRisk: Boolean = false,
    val canUndo: Boolean = false,
    val canReplay: Boolean = false
)

class BilliardsWorldController(
    private val soundEngine: SoundEngine,
    private val hapticEngine: HapticEngine,
    private val postToGlThread: (() -> Unit) -> Unit,
    private val onHudUpdated: (HudSnapshot) -> Unit
) {
    private val aiScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var aiJob: Job? = null

    var settings = CuhaSettings()
        private set
    var spec = TableGeometrySpec(settings.tableSize)
        private set

    var mode: GameMode = GameMode.EIGHT_BALL_AI
        private set
    var aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM
        private set

    var balls: List<BallState> = CollisionSolver.rackEightBall(spec)
        private set
    var rulesState = EightBallState()
        private set
    val practiceManager = PracticeManager()

    var phase: TurnPhase = TurnPhase.AIMING
        private set

    // Aktif atış parametreleri
    var azimuthRad: Double = 0.0
        private set
    var elevationRad: Double = 0.035
        private set
    var minElevationRad: Double = 0.035
        private set
    var tipOffsetX: Double = 0.0
        private set
    var tipOffsetY: Double = 0.0
        private set
    var cuePullbackMeters: Double = 0.025
        private set
    var lastShotSpeedMps: Double = 0.0
        private set
    var followThroughTimer: Double = 0.0
        private set

    // Dokunmatik top taşıma (Eldeki top veya Antrenman)
    var draggingBallId: Int? = null
        private set
    var dragCandidatePos: Vec3? = null
        private set
    var dragCandidateValid: Boolean = true
        private set

    // Tur sonu değerlendirmesi için kayıtlar
    private var turnBeforeBalls: List<BallState> = balls
    private val turnEvents = ArrayList<CollisionEvent>()
    private var pendingFireAfterFollowThrough: ShotParams? = null
    private var simElapsedSec = 0.0

    // AI animasyon durumu
    private var pendingAiDecision: AiOpponent.AiDecision? = null
    private var aiStartAzimuth = 0.0
    private var aiAnimElapsed = 0.0

    // Toast / Bildirim throttle
    private var toastText: String? = null
    private var toastSeq: Long = 0L
    private var lastHudEmitMs = 0L
    private var rackSeed = 42L

    // Dinamik callback'ler (TableSize / TableTheme değiştiğinde renderer'a sinyal)
    var onGeometryChanged: ((TableGeometrySpec) -> Unit)? = null
    var onThemeChanged: ((TableTheme) -> Unit)? = null

    init {
        recomputeMinElevation()
        emitHud(force = true)
    }

    fun applySettings(newSettings: CuhaSettings) {
        val prevSize = settings.tableSize
        val prevTheme = settings.tableTheme
        settings = newSettings
        if (newSettings.tableSize != prevSize) {
            spec = TableGeometrySpec(newSettings.tableSize)
            onGeometryChanged?.invoke(spec)
            startNewGame(mode, aiDifficulty)
            return
        }
        if (newSettings.tableTheme != prevTheme) {
            onThemeChanged?.invoke(newSettings.tableTheme)
        }
        recomputeMinElevation()
        emitHud(force = true)
    }

    fun startNewGame(newMode: GameMode, difficulty: AiDifficulty = aiDifficulty) {
        aiJob?.cancel()
        resetTransientShotState()
        mode = newMode
        aiDifficulty = difficulty
        rackSeed += 1L
        practiceManager.clear()

        balls = CollisionSolver.rackEightBall(spec, rackSeed)
        tipOffsetX = 0.0
        tipOffsetY = 0.0
        cuePullbackMeters = 0.025
        lastShotSpeedMps = 0.0

        rulesState = when (mode) {
            GameMode.PRACTICE -> EightBallState(
                currentPlayer = 1,
                isBreakShot = false,
                statusMessage = "Serbest Antrenman — Topları taşıyabilir veya dizebilirsin"
            )
            GameMode.EIGHT_BALL_AI -> EightBallState(
                currentPlayer = 1,
                isBreakShot = true,
                statusMessage = "Açılış vuruşu — Oyuncu 1"
            )
            GameMode.EIGHT_BALL_TWO_PLAYER -> EightBallState(
                currentPlayer = 1,
                isBreakShot = true,
                statusMessage = "Açılış vuruşu — Oyuncu 1"
            )
        }
        phase = TurnPhase.AIMING
        aimCueAtNearestTarget()
        emitHud(force = true, toast = if (mode == GameMode.PRACTICE) "Antrenman Modu" else "Yeni Oyun")
    }

    fun loadPracticePreset(preset: PracticePreset) {
        if (mode != GameMode.PRACTICE) {
            mode = GameMode.PRACTICE
        }
        aiJob?.cancel()
        practiceManager.clear()
        resetTransientShotState()
        val (presetBalls, presetShot) = practiceManager.buildPreset(preset, spec)
        balls = presetBalls
        azimuthRad = presetShot.azimuthRad
        tipOffsetX = presetShot.tipOffsetX
        tipOffsetY = presetShot.tipOffsetY
        recomputeMinElevation()
        elevationRad = max(minElevationRad, presetShot.elevationRad)
        cuePullbackMeters = 0.025
        phase = TurnPhase.AIMING
        rulesState = rulesState.copy(
            ballInHand = false,
            winner = 0,
            statusMessage = "Fizik Dizilimi yüklendi — Hız önerisi: ${String.format(Locale.ROOT, "%.1f", presetShot.cueSpeedMps)} m/s"
        )
        emitHud(force = true, toast = "Dizilim yüklendi")
    }

    private fun resetTransientShotState() {
        pendingAiDecision = null
        pendingFireAfterFollowThrough = null
        followThroughTimer = 0.0
        turnEvents.clear()
        simElapsedSec = 0.0
        draggingBallId = null
        dragCandidatePos = null
    }

    fun undoPracticeShot() {
        if (mode != GameMode.PRACTICE || phase != TurnPhase.AIMING) return
        val restored = practiceManager.undo() ?: return
        balls = restored
        recomputeMinElevation()
        emitHud(force = true, toast = "Önceki duruma dönüldü")
    }

    fun replayPracticeShot() {
        if (mode != GameMode.PRACTICE || phase != TurnPhase.AIMING) return
        val (snap, shot) = practiceManager.getLastReplay() ?: return
        balls = snap.balls.map { it.copy() }
        azimuthRad = shot.azimuthRad
        elevationRad = shot.elevationRad
        tipOffsetX = shot.tipOffsetX
        tipOffsetY = shot.tipOffsetY
        launchShot(shot, recordInPractice = false)
    }

    fun setTipOffset(x: Double, y: Double) {
        if (phase != TurnPhase.AIMING) return
        tipOffsetX = x.coerceIn(-1.0, 1.0)
        tipOffsetY = y.coerceIn(-1.0, 1.0)
        emitHud(force = false)
    }

    fun resetTipOffset() {
        setTipOffset(0.0, 0.0)
    }

    fun setElevationDeg(deg: Float) {
        if (phase != TurnPhase.AIMING) return
        val req = (deg.toDouble() * PI / 180.0).coerceIn(0.0, PhysicsConstants.MAX_ELEVATION_RAD)
        recomputeMinElevation()
        elevationRad = max(minElevationRad, req)
        emitHud(force = false)
    }

    fun adjustAzimuthDelta(deltaRad: Double) {
        if (phase != TurnPhase.AIMING) return
        azimuthRad = normalizeAngle(azimuthRad + deltaRad)
        recomputeMinElevation()
        emitHud(force = false)
    }

    fun setCuePullbackNormalized(norm: Float) {
        if (phase != TurnPhase.AIMING) return
        cuePullbackMeters = 0.025 + norm.coerceIn(0f, 1f) * 0.30
    }

    fun firePlayerShot(speedMps: Double) {
        if (phase != TurnPhase.AIMING) return
        if (mode != GameMode.PRACTICE && rulesState.needsPocketCall && rulesState.calledPocketIndex < 0) {
            emitHud(force = true, toast = "Önce 8-Top için bir delik seç!")
            hapticEngine.tick(settings.hapticsEnabled)
            return
        }
        val clampedSpeed = speedMps.coerceIn(PhysicsConstants.MIN_CUE_SPEED, PhysicsConstants.MAX_CUE_SPEED)
        recomputeMinElevation()
        val shot = ShotParams(
            azimuthRad = azimuthRad,
            elevationRad = max(minElevationRad, elevationRad),
            tipOffsetX = tipOffsetX,
            tipOffsetY = tipOffsetY,
            cueSpeedMps = clampedSpeed
        )
        launchShot(shot, recordInPractice = (mode == GameMode.PRACTICE))
    }

    fun selectCalledPocket(pocketIndex: Int) {
        if (phase != TurnPhase.AIMING || !rulesState.needsPocketCall) return
        if (pocketIndex !in spec.pockets.indices) return
        rulesState = rulesState.copy(
            calledPocketIndex = pocketIndex,
            statusMessage = "8-Top deliği seçildi — Vuruşa hazır"
        )
        hapticEngine.tick(settings.hapticsEnabled)
        emitHud(force = true)
    }

    // Masa dokunmatik etkileşimi (nişan, top taşıma, delik seçimi)
    fun onTableTouchDown(worldX: Double, worldZ: Double, maxPocketTapRadius: Double) {
        if (phase != TurnPhase.AIMING) return

        // 8-Top delik seçimi aktifse önce cep dokunuşunu kontrol et
        if (mode != GameMode.PRACTICE && rulesState.needsPocketCall) {
            for (p in spec.pockets) {
                val d = hypot(worldX - p.x, worldZ - p.z)
                if (d <= max(p.visualRadius * 1.9, maxPocketTapRadius)) {
                    selectCalledPocket(p.index)
                    return
                }
            }
        }

        // Eldeki top veya Antrenman top taşıma
        val r = PhysicsConstants.BALL_RADIUS
        if (rulesState.ballInHand) {
            val cue = balls.firstOrNull { it.isCueBall && it.isActiveOnTable }
            if (cue != null && hypot(worldX - cue.pos.x, worldZ - cue.pos.z) <= r * 3.4) {
                draggingBallId = 0
                updateBallDragPosition(worldX, worldZ)
                return
            }
        } else if (mode == GameMode.PRACTICE) {
            val hit = balls.firstOrNull { b ->
                b.isActiveOnTable && hypot(worldX - b.pos.x, worldZ - b.pos.z) <= r * 2.6
            }
            if (hit != null) {
                draggingBallId = hit.id
                updateBallDragPosition(worldX, worldZ)
                return
            }
        }

        // Aksi halde nişan açısını dokunulan noktaya çevir
        pointCueToward(worldX, worldZ)
    }

    fun onTableTouchMove(worldX: Double, worldZ: Double) {
        if (phase != TurnPhase.AIMING) return
        if (draggingBallId != null) {
            updateBallDragPosition(worldX, worldZ)
        } else {
            pointCueToward(worldX, worldZ)
        }
    }

    fun onTableTouchUp() {
        val dragId = draggingBallId ?: return
        val cand = dragCandidatePos
        if (cand != null && dragCandidateValid) {
            balls = balls.map {
                if (it.id == dragId) it.copy(pos = cand, vel = Vec3.ZERO, omega = Vec3.ZERO) else it
            }
            hapticEngine.tick(settings.hapticsEnabled)
        }
        draggingBallId = null
        dragCandidatePos = null
        recomputeMinElevation()
        emitHud(force = false)
    }

    private fun updateBallDragPosition(fingerWorldX: Double, fingerWorldZ: Double) {
        val dragId = draggingBallId ?: return
        val r = PhysicsConstants.BALL_RADIUS
        // Parmak topu kapatmasın diye dokunulan noktanın ~24dp yukarısında (-Z) tut
        val candidateZ = (fingerWorldZ - 0.082).coerceIn(-spec.halfW + r + 0.003, spec.halfW - r - 0.003)
        val maxAllowedX = if (rulesState.ballInHand && rulesState.ballInHandBehindHeadString) {
            spec.headStringX
        } else {
            spec.halfL - r - 0.003
        }
        val candidateX = fingerWorldX.coerceIn(-spec.halfL + r + 0.003, maxAllowedX)
        val cand = Vec3(candidateX, r, candidateZ)
        val valid = EightBallRules.isValidBallPosition(
            candidate = cand,
            balls = balls,
            movingBallId = dragId,
            spec = spec,
            behindHeadString = (dragId == 0 && rulesState.ballInHand && rulesState.ballInHandBehindHeadString)
        )
        dragCandidatePos = cand
        dragCandidateValid = valid
        if (valid) {
            balls = balls.map { if (it.id == dragId) it.copy(pos = cand) else it }
            recomputeMinElevation()
        }
    }

    private fun pointCueToward(worldX: Double, worldZ: Double) {
        val cue = balls.firstOrNull { it.isCueBall && it.isActiveOnTable } ?: return
        val dx = worldX - cue.pos.x
        val dz = worldZ - cue.pos.z
        if (dx * dx + dz * dz < 1e-5) return
        azimuthRad = atan2(dz, dx)
        recomputeMinElevation()
        emitHud(force = false)
    }

    fun stepFrame(dtSec: Double) {
        val dt = dtSec.coerceIn(0.0, 0.05)
        when (phase) {
            TurnPhase.AI_ANIMATING -> {
                val decision = pendingAiDecision ?: return
                aiAnimElapsed += dt
                val t = (aiAnimElapsed / 0.72).coerceIn(0.0, 1.0)
                val diff = normalizeAngle(decision.shot.azimuthRad - aiStartAzimuth)
                val ease = t * t * (3.0 - 2.0 * t)
                azimuthRad = normalizeAngle(aiStartAzimuth + diff * minOf(1.0, ease * 1.4))
                elevationRad = decision.shot.elevationRad
                tipOffsetX = decision.shot.tipOffsetX
                tipOffsetY = decision.shot.tipOffsetY
                cuePullbackMeters = if (t < 0.75) {
                    0.025 + (t / 0.75) * 0.24
                } else {
                    0.265 * (1.0 - (t - 0.75) / 0.25)
                }
                if (t >= 1.0) {
                    pendingAiDecision = null
                    launchShot(decision.shot, recordInPractice = false)
                }
            }
            TurnPhase.SIMULATING -> {
                if (followThroughTimer > 0.0) {
                    followThroughTimer = max(0.0, followThroughTimer - dt)
                    cuePullbackMeters = -0.04 * (1.0 - followThroughTimer / 0.07)
                    val readyShot = pendingFireAfterFollowThrough
                    if (followThroughTimer <= 0.0 && readyShot != null) {
                        pendingFireAfterFollowThrough = null
                        executeStrikeNow(readyShot)
                    }
                    return
                }

                simElapsedSec += dt
                val (nextBalls, events) = CollisionSolver.step(balls, dt, spec, settings.physicsProfile)
                balls = nextBalls
                if (events.isNotEmpty()) {
                    turnEvents.addAll(events)
                    for (ev in events) {
                        soundEngine.playEvent(ev, settings.soundEnabled)
                        if (ev is CollisionEvent.Pocketed) {
                            hapticEngine.pocket(settings.hapticsEnabled)
                        }
                    }
                }

                // Aşırı uzun sürünmeye karşı güvenli durma sınırı (18s)
                if (CollisionSolver.isWorldAtRest(balls) || simElapsedSec > 18.0) {
                    finishTurn()
                }
            }
            else -> Unit
        }
    }

    fun currentTrajectoryGuide(): TrajectoryGuide? {
        if (phase != TurnPhase.AIMING && phase != TurnPhase.AI_ANIMATING) return null
        val shot = ShotParams(azimuthRad, elevationRad, tipOffsetX, tipOffsetY, 3.0)
        return TrajectoryPreview.compute(balls, shot, spec, settings.aimGuideLevel)
    }

    private fun launchShot(shot: ShotParams, recordInPractice: Boolean) {
        turnBeforeBalls = balls.map { it.copy() }
        if (recordInPractice) {
            practiceManager.recordShot(turnBeforeBalls, shot)
        }
        turnEvents.clear()
        simElapsedSec = 0.0
        lastShotSpeedMps = shot.cueSpeedMps
        draggingBallId = null
        dragCandidatePos = null
        phase = TurnPhase.SIMULATING
        followThroughTimer = 0.065
        pendingFireAfterFollowThrough = shot
        emitHud(force = true)
    }

    private fun executeStrikeNow(shot: ShotParams) {
        val cueIdx = balls.indexOfFirst { it.isCueBall && it.isActiveOnTable }
        if (cueIdx < 0) {
            finishTurn()
            return
        }
        val (struckCue, strikeEvent) = CueStrikeModel.applyStrike(balls[cueIdx], shot, settings.physicsProfile)
        balls = balls.toMutableList().apply { set(cueIdx, struckCue) }
        turnEvents.add(strikeEvent)
        soundEngine.playEvent(strikeEvent, settings.soundEnabled)
        hapticEngine.strike(strikeEvent.speedMps, strikeEvent.isMiscue, settings.hapticsEnabled)
        cuePullbackMeters = 0.025
        if (strikeEvent.isMiscue) {
            emitHud(force = true, toast = "Uç Kaydı! (Miscue)")
        }
    }

    private fun finishTurn() {
        // Simülasyon sonunda hala hareketli görünen çok yavaş topları sıfırla
        balls = balls.map { b ->
            if (b.status == BallStatus.FALLING) {
                val p = spec.pockets.getOrNull(b.pocketIndex)
                b.copy(
                    status = BallStatus.POCKETED,
                    pos = Vec3(p?.x ?: b.pos.x, -2.6 * PhysicsConstants.BALL_RADIUS, p?.z ?: b.pos.z),
                    vel = Vec3.ZERO,
                    omega = Vec3.ZERO
                )
            } else {
                b.copy(vel = Vec3.ZERO, omega = Vec3.ZERO)
            }
        }

        if (mode == GameMode.PRACTICE) {
            // Antrenmanda beyaz top deliğe düştüyse otomatik başlangıç noktasına koy
            val cue = balls.firstOrNull { it.isCueBall }
            if (cue == null || cue.status == BallStatus.POCKETED) {
                val spot = EightBallRules.findFreeSpotNear(spec.headStringX, 0.0, balls, 0, spec, false)
                balls = balls.map {
                    if (it.isCueBall) it.copy(pos = spot, status = BallStatus.ON_TABLE, pocketIndex = -1) else it
                }
            }
            phase = TurnPhase.AIMING
            recomputeMinElevation()
            emitHud(force = true)
            return
        }

        val isAi = mode == GameMode.EIGHT_BALL_AI
        val eval = EightBallRules.evaluateTurn(
            state = rulesState,
            beforeBalls = turnBeforeBalls,
            afterBalls = balls,
            events = turnEvents,
            spec = spec,
            callPocketEnabled = settings.callPocketEnabled,
            isAiMatch = isAi
        )
        balls = eval.updatedBalls
        rulesState = eval.nextState

        if (rulesState.winner != 0) {
            phase = TurnPhase.GAME_OVER
            emitHud(force = true, toast = rulesState.statusMessage)
            return
        }

        val toast = if (eval.wasFoul || rulesState.needsPocketCall) rulesState.statusMessage else null

        if (isAi && rulesState.currentPlayer == 2) {
            phase = TurnPhase.AI_THINKING
            emitHud(force = true, toast = toast)
            triggerAiTurn()
        } else {
            phase = TurnPhase.AIMING
            aimCueAtNearestTarget()
            recomputeMinElevation()
            emitHud(force = true, toast = toast)
        }
    }

    private fun triggerAiTurn() {
        val snapBalls = balls.map { it.copy() }
        val snapRules = rulesState
        val snapSpec = spec
        val diff = aiDifficulty
        aiJob?.cancel()
        aiJob = aiScope.launch {
            val decision = AiOpponent.chooseShot(snapBalls, snapRules, snapSpec, diff)
            postToGlThread {
                if (phase != TurnPhase.AI_THINKING) return@postToGlThread
                if (decision.cuePlacement != null) {
                    balls = balls.map {
                        if (it.isCueBall) {
                            it.copy(
                                pos = decision.cuePlacement,
                                vel = Vec3.ZERO,
                                omega = Vec3.ZERO,
                                status = BallStatus.ON_TABLE
                            )
                        } else it
                    }
                }
                if (decision.calledPocketIndex >= 0) {
                    rulesState = rulesState.copy(calledPocketIndex = decision.calledPocketIndex)
                }
                pendingAiDecision = decision
                aiStartAzimuth = azimuthRad
                aiAnimElapsed = 0.0
                phase = TurnPhase.AI_ANIMATING
                emitHud(force = true)
            }
        }
    }

    private fun aimCueAtNearestTarget() {
        val cue = balls.firstOrNull { it.isCueBall && it.isActiveOnTable } ?: return
        val targets = if (mode == GameMode.PRACTICE) {
            balls.filter { it.isActiveOnTable && !it.isCueBall }
        } else {
            val legal = EightBallRules.legalTargetIds(balls, rulesState.currentGroup())
            balls.filter { it.isActiveOnTable && it.id in legal }
        }
        val nearest = targets.minByOrNull { b ->
            val dx = b.pos.x - cue.pos.x
            val dz = b.pos.z - cue.pos.z
            dx * dx + dz * dz
        } ?: return
        azimuthRad = atan2(nearest.pos.z - cue.pos.z, nearest.pos.x - cue.pos.x)
        recomputeMinElevation()
    }

    private fun recomputeMinElevation() {
        val cue = balls.firstOrNull { it.isCueBall && it.isActiveOnTable }
        minElevationRad = if (cue != null) spec.minCueElevationForBall(cue.pos, azimuthRad) else 0.035
        if (elevationRad < minElevationRad) {
            elevationRad = minElevationRad
        }
    }

    private fun emitHud(force: Boolean, toast: String? = null) {
        val now = android.os.SystemClock.uptimeMillis()
        if (!force && now - lastHudEmitMs < 40L) return
        lastHudEmitMs = now
        if (toast != null) {
            toastText = toast
            toastSeq += 1L
        }

        val solids = balls.filter { it.isSolid && it.status != BallStatus.POCKETED }.map { it.id }.sorted()
        val stripes = balls.filter { it.isStripe && it.status != BallStatus.POCKETED }.map { it.id }.sorted()
        val eightOn = balls.any { it.isEightBall && it.status != BallStatus.POCKETED }
        val deg = ((azimuthRad * 180.0 / PI) % 360.0 + 360.0) % 360.0
        val elevDeg = (elevationRad * 180.0 / PI).toFloat()
        val minElevDeg = (minElevationRad * 180.0 / PI).toFloat()
        val offsetRatio = hypot(
            tipOffsetX * PhysicsConstants.MAX_TIP_OFFSET_RATIO,
            tipOffsetY * PhysicsConstants.MAX_TIP_OFFSET_RATIO
        )
        val miscueRisk = settings.physicsProfile == PhysicsProfile.SIMULATION &&
            offsetRatio > PhysicsConstants.MISCUE_RADIUS_RATIO

        onHudUpdated(
            HudSnapshot(
                mode = mode,
                aiDifficulty = aiDifficulty,
                phase = phase,
                currentPlayer = rulesState.currentPlayer,
                player1Group = rulesState.player1Group,
                player2Group = rulesState.player2Group,
                solidsRemaining = solids,
                stripesRemaining = stripes,
                eightBallOnTable = eightOn,
                ballInHand = rulesState.ballInHand,
                ballInHandBehindHeadString = rulesState.ballInHandBehindHeadString,
                needsPocketCall = rulesState.needsPocketCall,
                calledPocketIndex = rulesState.calledPocketIndex,
                winner = rulesState.winner,
                statusMessage = rulesState.statusMessage,
                toastMessage = toastText,
                toastCounter = toastSeq,
                azimuthDeg = deg.toFloat(),
                elevationDeg = elevDeg,
                minElevationDeg = minElevDeg,
                tipOffsetX = tipOffsetX.toFloat(),
                tipOffsetY = tipOffsetY.toFloat(),
                lastShotSpeedMps = lastShotSpeedMps.toFloat(),
                isMiscueRisk = miscueRisk,
                canUndo = practiceManager.canUndo,
                canReplay = practiceManager.canReplay
            )
        )
    }

    fun dispose() {
        aiJob?.cancel()
    }

    private fun normalizeAngle(a: Double): Double {
        var r = a % (2.0 * PI)
        if (r > PI) r -= 2.0 * PI
        if (r <= -PI) r += 2.0 * PI
        return r
    }
}
