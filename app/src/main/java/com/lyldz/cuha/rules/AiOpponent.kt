package com.lyldz.cuha.rules

import com.lyldz.cuha.physics.BallState
import com.lyldz.cuha.physics.BallStatus
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.ShotParams
import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

object AiOpponent {

    data class AiDecision(
        val shot: ShotParams,
        val calledPocketIndex: Int,
        val cuePlacement: Vec3?
    )

    fun chooseShot(
        balls: List<BallState>,
        state: EightBallState,
        spec: TableGeometrySpec,
        difficulty: AiDifficulty,
        rng: Random = Random.Default
    ): AiDecision {
        // Önce gerekirse eldeki topu yerleştir
        var workingBalls = balls
        var placement: Vec3? = null
        if (state.ballInHand) {
            placement = pickBestCuePlacement(balls, state, spec)
            workingBalls = balls.map {
                if (it.isCueBall) {
                    it.copy(pos = placement, vel = Vec3.ZERO, omega = Vec3.ZERO, status = BallStatus.ON_TABLE)
                } else it
            }
        }

        val cue = workingBalls.firstOrNull { it.isCueBall && it.isActiveOnTable }
            ?: return AiDecision(ShotParams(0.0, 0.04, 0.0, 0.0, 3.0), 0, placement)

        if (state.isBreakShot) {
            val aimAngle = atan2(0.0 - cue.pos.z, spec.footSpotX - cue.pos.x)
            val jitter = when (difficulty) {
                AiDifficulty.EASY -> (rng.nextDouble() - 0.5) * 0.06
                AiDifficulty.MEDIUM -> (rng.nextDouble() - 0.5) * 0.025
                AiDifficulty.HARD -> (rng.nextDouble() - 0.5) * 0.01
            }
            val speed = when (difficulty) {
                AiDifficulty.EASY -> 6.8 + rng.nextDouble() * 0.8
                AiDifficulty.MEDIUM -> 7.6 + rng.nextDouble() * 0.7
                AiDifficulty.HARD -> 8.2 + rng.nextDouble() * 0.6
            }
            val elev = spec.minCueElevationForBall(cue.pos, aimAngle + jitter)
            return AiDecision(
                shot = ShotParams(aimAngle + jitter, elev, 0.0, 0.14, speed),
                calledPocketIndex = -1,
                cuePlacement = placement
            )
        }

        val group = state.currentGroup()
        val legalIds = EightBallRules.legalTargetIds(workingBalls, group)
        val targets = workingBalls.filter { it.isActiveOnTable && it.id in legalIds }
        val r = PhysicsConstants.BALL_RADIUS

        data class Candidate(
            val score: Double,
            val azimuth: Double,
            val speed: Double,
            val tipY: Double,
            val tipX: Double,
            val pocketIdx: Int
        )

        var best: Candidate? = null

        for (target in targets) {
            for (pocket in spec.pockets) {
                val toPocketX = pocket.x - target.pos.x
                val toPocketZ = pocket.z - target.pos.z
                val objToPocketDist = sqrt(toPocketX * toPocketX + toPocketZ * toPocketZ)
                if (objToPocketDist < 1e-4) continue

                val ux = toPocketX / objToPocketDist
                val uz = toPocketZ / objToPocketDist

                // Hayalet top konumu: target - u * 2R
                val ghostX = target.pos.x - ux * (2.0 * r)
                val ghostZ = target.pos.z - uz * (2.0 * r)
                if (abs(ghostX) > spec.halfL - r || abs(ghostZ) > spec.halfW - r) continue

                val cueToGhostX = ghostX - cue.pos.x
                val cueToGhostZ = ghostZ - cue.pos.z
                val cueToGhostDist = sqrt(cueToGhostX * cueToGhostX + cueToGhostZ * cueToGhostZ)
                if (cueToGhostDist < 1e-4) continue

                val cx = cueToGhostX / cueToGhostDist
                val cz = cueToGhostZ / cueToGhostDist

                // Kesme açısı kontrolü
                val cosCut = cx * ux + cz * uz
                if (cosCut < 0.28) continue // ~73 derece üstü aşırı ince kesim

                // Yol engeli taraması
                if (isPathBlocked(cue.pos.x, cue.pos.z, ghostX, ghostZ, workingBalls, ignoreA = 0, ignoreB = target.id, r = r)) {
                    continue
                }
                if (isPathBlocked(target.pos.x, target.pos.z, pocket.x, pocket.z, workingBalls, ignoreA = target.id, ignoreB = 0, r = r)) {
                    continue
                }

                // Teğet çizgide scratch tehlikesi kontrolü
                val scratchPenalty = estimateScratchPenalty(ghostX, ghostZ, cx, cz, ux, uz, spec)

                val alignmentScore = cosCut * 4.5
                val distancePenalty = cueToGhostDist * 1.1 + objToPocketDist * 1.4
                val pocketBonus = if (pocket.isCorner) 0.15 else 0.0
                val score = alignmentScore + pocketBonus - distancePenalty - scratchPenalty

                val baseSpeed = (2.1 + (cueToGhostDist + objToPocketDist) * 1.35 + (1.0 - cosCut) * 1.4)
                    .coerceIn(1.8, 6.2)

                var tipY = 0.0
                var tipX = 0.0
                if (difficulty == AiDifficulty.MEDIUM) {
                    tipY = if (cosCut > 0.85) -0.18 else 0.15
                } else if (difficulty == AiDifficulty.HARD) {
                    tipY = if (scratchPenalty > 0.5) -0.35 else if (cosCut > 0.88) 0.25 else 0.10
                    tipX = if (abs(cue.pos.z) > spec.halfW * 0.65) 0.15 else 0.0
                }

                if (best == null || score > best.score) {
                    best = Candidate(
                        score = score,
                        azimuth = atan2(cz, cx),
                        speed = baseSpeed,
                        tipY = tipY,
                        tipX = tipX,
                        pocketIdx = pocket.index
                    )
                }
            }
        }

        // Temiz delik atışı yoksa güvenli yasal temas atışı seç
        val chosen = best ?: run {
            var safety: Candidate? = null
            for (target in targets) {
                val dx = target.pos.x - cue.pos.x
                val dz = target.pos.z - cue.pos.z
                val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-4)
                val blocked = isPathBlocked(cue.pos.x, cue.pos.z, target.pos.x, target.pos.z, workingBalls, 0, target.id, r)
                val score = (if (blocked) -5.0 else 0.0) - d
                if (safety == null || score > safety.score) {
                    safety = Candidate(
                        score = score,
                        azimuth = atan2(dz, dx),
                        speed = (1.8 + d * 1.2).coerceIn(1.7, 4.0),
                        tipY = -0.15,
                        tipX = 0.0,
                        pocketIdx = 0
                    )
                }
            }
            safety ?: Candidate(0.0, 0.0, 2.6, 0.0, 0.0, 0)
        }

        val aimNoiseDeg = when (difficulty) {
            AiDifficulty.EASY -> 3.2
            AiDifficulty.MEDIUM -> 1.0
            AiDifficulty.HARD -> 0.22
        }
        val speedNoise = when (difficulty) {
            AiDifficulty.EASY -> 0.18
            AiDifficulty.MEDIUM -> 0.07
            AiDifficulty.HARD -> 0.025
        }
        val noisyAzimuth = chosen.azimuth + (rng.nextDouble() - 0.5) * 2.0 * (aimNoiseDeg * PI / 180.0)
        val noisySpeed = (chosen.speed * (1.0 + (rng.nextDouble() - 0.5) * 2.0 * speedNoise))
            .coerceIn(PhysicsConstants.MIN_CUE_SPEED, PhysicsConstants.MAX_CUE_SPEED)
        val elev = spec.minCueElevationForBall(cue.pos, noisyAzimuth)

        val called = if (EightBallRules.isPlayerOnEightBall(workingBalls, group)) chosen.pocketIdx else -1
        return AiDecision(
            shot = ShotParams(noisyAzimuth, elev, chosen.tipX, chosen.tipY, noisySpeed),
            calledPocketIndex = called,
            cuePlacement = placement
        )
    }

    private fun pickBestCuePlacement(
        balls: List<BallState>,
        state: EightBallState,
        spec: TableGeometrySpec
    ): Vec3 {
        val group = state.currentGroup()
        val legalIds = EightBallRules.legalTargetIds(balls, group)
        val targets = balls.filter { it.isActiveOnTable && it.id in legalIds }
        val r = PhysicsConstants.BALL_RADIUS

        for (target in targets) {
            for (pocket in spec.pockets) {
                val dx = pocket.x - target.pos.x
                val dz = pocket.z - target.pos.z
                val len = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-4)
                val ux = dx / len
                val uz = dz / len
                val candX = target.pos.x - ux * 0.28
                val candZ = target.pos.z - uz * 0.28
                val cand = Vec3(candX, r, candZ)
                if (EightBallRules.isValidBallPosition(cand, balls, 0, spec, state.ballInHandBehindHeadString)) {
                    return cand
                }
            }
        }
        return EightBallRules.findFreeSpotNear(
            preferredX = spec.headStringX,
            preferredZ = 0.0,
            balls = balls,
            movingBallId = 0,
            spec = spec,
            behindHeadString = state.ballInHandBehindHeadString
        )
    }

    private fun isPathBlocked(
        ax: Double,
        az: Double,
        bx: Double,
        bz: Double,
        balls: List<BallState>,
        ignoreA: Int,
        ignoreB: Int,
        r: Double
    ): Boolean {
        val vx = bx - ax
        val vz = bz - az
        val segLenSq = vx * vx + vz * vz
        if (segLenSq < 1e-8) return false
        val clearance = 2.0 * r * 0.98
        val clearanceSq = clearance * clearance

        for (ball in balls) {
            if (!ball.isActiveOnTable || ball.id == ignoreA || ball.id == ignoreB) continue
            val t = (((ball.pos.x - ax) * vx + (ball.pos.z - az) * vz) / segLenSq).coerceIn(0.0, 1.0)
            if (t <= 0.01 || t >= 0.99) continue
            val px = ax + t * vx
            val pz = az + t * vz
            val dx = ball.pos.x - px
            val dz = ball.pos.z - pz
            if (dx * dx + dz * dz < clearanceSq) return true
        }
        return false
    }

    private fun estimateScratchPenalty(
        gx: Double,
        gz: Double,
        cx: Double,
        cz: Double,
        ux: Double,
        uz: Double,
        spec: TableGeometrySpec
    ): Double {
        var tx = cx - (cx * ux + cz * uz) * ux
        var tz = cz - (cx * ux + cz * uz) * uz
        val tMag = sqrt(tx * tx + tz * tz)
        if (tMag < 1e-4) return 0.0
        tx /= tMag
        tz /= tMag

        for (p in spec.pockets) {
            val dx = p.x - gx
            val dz = p.z - gz
            val proj = dx * tx + dz * tz
            if (proj <= 0.0 || proj > 1.2) continue
            val perp = sqrt(max(0.0, dx * dx + dz * dz - proj * proj))
            if (perp < p.dropRadius * 1.1) return 2.2
        }
        return 0.0
    }
}
