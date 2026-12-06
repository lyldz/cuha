package com.lyldz.cuha.physics

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class AimGuideLevel {
    FULL,
    CLASSIC,
    PRO
}

data class TrajectoryGuide(
    val cueLineEnd: Vec2,
    val ghostCenter: Vec2?,
    val hitBallId: Int?,
    val objectLineEnd: Vec2?,
    val objectBounceEnd: Vec2?,
    val cueDeflectEnd: Vec2?,
    val cueDeflectBendMid: Vec2?
)

object TrajectoryPreview {

    fun compute(
        balls: List<BallState>,
        shot: ShotParams,
        spec: TableGeometrySpec,
        level: AimGuideLevel
    ): TrajectoryGuide? {
        val cue = balls.firstOrNull { it.isCueBall && it.isActiveOnTable } ?: return null
        val dx = cos(shot.azimuthRad)
        val dz = sin(shot.azimuthRad)
        val r = PhysicsConstants.BALL_RADIUS

        if (level == AimGuideLevel.PRO) {
            val proEnd = Vec2(cue.pos.x + dx * 0.24, cue.pos.z + dz * 0.24)
            return TrajectoryGuide(
                cueLineEnd = proEnd,
                ghostCenter = null,
                hitBallId = null,
                objectLineEnd = null,
                objectBounceEnd = null,
                cueDeflectEnd = null,
                cueDeflectBendMid = null
            )
        }

        // İlk top çarpışmasını tara
        var bestT = Double.MAX_VALUE
        var hitBall: BallState? = null
        val twoR = 2.0 * r
        val twoRSq = twoR * twoR

        for (b in balls) {
            if (!b.isActiveOnTable || b.isCueBall) continue
            val ocX = b.pos.x - cue.pos.x
            val ocZ = b.pos.z - cue.pos.z
            val proj = ocX * dx + ocZ * dz
            if (proj <= 0.0) continue
            val perpSq = ocX * ocX + ocZ * ocZ - proj * proj
            if (perpSq >= twoRSq) continue
            val thc = sqrt(twoRSq - perpSq)
            val t = proj - thc
            if (t >= 0.0 && t < bestT) {
                bestT = t
                hitBall = b
            }
        }

        // Bant mesafesini de kontrol et
        val railHit = raycastWalls(cue.pos.x, cue.pos.z, dx, dz, r, spec)
        if (hitBall == null || (railHit != null && railHit.t < bestT)) {
            val end = if (railHit != null) {
                Vec2(cue.pos.x + dx * railHit.t, cue.pos.z + dz * railHit.t)
            } else {
                Vec2(cue.pos.x + dx * 0.8, cue.pos.z + dz * 0.8)
            }
            var bounceEnd: Vec2? = null
            if (level == AimGuideLevel.FULL && railHit != null) {
                val dotN = dx * railHit.nx + dz * railHit.nz
                val rx = dx - 2.0 * dotN * railHit.nx
                val rz = dz - 2.0 * dotN * railHit.nz
                val second = raycastWalls(end.x + railHit.nx * 0.002, end.y + railHit.nz * 0.002, rx, rz, r, spec)
                val bLen = min(second?.t ?: 0.35, 0.45)
                bounceEnd = Vec2(end.x + rx * bLen, end.y + rz * bLen)
            }
            return TrajectoryGuide(
                cueLineEnd = end,
                ghostCenter = end,
                hitBallId = null,
                objectLineEnd = null,
                objectBounceEnd = null,
                cueDeflectEnd = bounceEnd,
                cueDeflectBendMid = null
            )
        }

        val ghost = Vec2(cue.pos.x + dx * bestT, cue.pos.z + dz * bestT)
        val objDirX = hitBall.pos.x - ghost.x
        val objDirZ = hitBall.pos.z - ghost.y
        val objLen = sqrt(objDirX * objDirX + objDirZ * objDirZ).coerceAtLeast(1e-9)
        val ux = objDirX / objLen
        val uz = objDirZ / objLen

        // Teğet ekseni (beyaz topun ayrılma yönü)
        var tx = dx - (dx * ux + dz * uz) * ux
        var tz = dz - (dx * ux + dz * uz) * uz
        val tMag = sqrt(tx * tx + tz * tz)
        if (tMag > 1e-4) {
            tx /= tMag
            tz /= tMag
        } else {
            tx = -uz
            tz = ux
        }

        val objWall = raycastWalls(hitBall.pos.x, hitBall.pos.z, ux, uz, r, spec)
        val objMaxDist = if (level == AimGuideLevel.CLASSIC) 0.28 else (objWall?.t ?: 0.70)
        val objActualDist = min(objWall?.t ?: objMaxDist, objMaxDist)
        val objEnd = Vec2(hitBall.pos.x + ux * objActualDist, hitBall.pos.z + uz * objActualDist)

        var objBounce: Vec2? = null
        if (level == AimGuideLevel.FULL && objWall != null && !objWall.intoPocket) {
            val dotN = ux * objWall.nx + uz * objWall.nz
            val rx = ux - 2.0 * dotN * objWall.nx
            val rz = uz - 2.0 * dotN * objWall.nz
            objBounce = Vec2(objEnd.x + rx * 0.24, objEnd.y + rz * 0.24)
        }

        val deflectLen = if (level == AimGuideLevel.CLASSIC) 0.14 else 0.26
        // Follow/Draw görsel ipucu (tipOffsetY > 0 ileri, < 0 geri)
        val followBias = shot.tipOffsetY * 0.55
        val blendX = tx + dx * followBias
        val blendZ = tz + dz * followBias
        val bMag = sqrt(blendX * blendX + blendZ * blendZ).coerceAtLeast(1e-6)
        val cueEnd = Vec2(ghost.x + (blendX / bMag) * deflectLen, ghost.y + (blendZ / bMag) * deflectLen)
        val mid = if (level == AimGuideLevel.FULL) {
            Vec2(ghost.x + tx * (deflectLen * 0.45), ghost.y + tz * (deflectLen * 0.45))
        } else null

        return TrajectoryGuide(
            cueLineEnd = ghost,
            ghostCenter = ghost,
            hitBallId = hitBall.id,
            objectLineEnd = objEnd,
            objectBounceEnd = objBounce,
            cueDeflectEnd = cueEnd,
            cueDeflectBendMid = mid
        )
    }

    private data class RayWallHit(
        val t: Double,
        val nx: Double,
        val nz: Double,
        val intoPocket: Boolean
    )

    private fun raycastWalls(
        ox: Double,
        oz: Double,
        dx: Double,
        dz: Double,
        r: Double,
        spec: TableGeometrySpec
    ): RayWallHit? {
        var bestT = Double.MAX_VALUE
        var bestNx = 0.0
        var bestNz = 0.0
        var intoPocket = false

        // Delik merkezi kontrolü
        for (p in spec.pockets) {
            val ocX = p.x - ox
            val ocZ = p.z - oz
            val proj = ocX * dx + ocZ * dz
            if (proj <= 0.0) continue
            val perpSq = ocX * ocX + ocZ * ocZ - proj * proj
            val pRadSq = p.dropRadius * p.dropRadius
            if (perpSq < pRadSq) {
                val thc = sqrt(pRadSq - perpSq)
                val t = proj - thc
                if (t > 0.0 && t < bestT) {
                    bestT = t
                    bestNx = -dx
                    bestNz = -dz
                    intoPocket = true
                }
            }
        }

        // Bant sınırları (hızlı ve temiz düzlem raycast)
        if (dx > 1e-6) {
            val t = (spec.halfL - r - ox) / dx
            if (t > 0.0 && t < bestT) {
                bestT = t; bestNx = -1.0; bestNz = 0.0; intoPocket = false
            }
        } else if (dx < -1e-6) {
            val t = (-spec.halfL + r - ox) / dx
            if (t > 0.0 && t < bestT) {
                bestT = t; bestNx = 1.0; bestNz = 0.0; intoPocket = false
            }
        }
        if (dz > 1e-6) {
            val t = (spec.halfW - r - oz) / dz
            if (t > 0.0 && t < bestT) {
                bestT = t; bestNx = 0.0; bestNz = -1.0; intoPocket = false
            }
        } else if (dz < -1e-6) {
            val t = (-spec.halfW + r - oz) / dz
            if (t > 0.0 && t < bestT) {
                bestT = t; bestNx = 0.0; bestNz = 1.0; intoPocket = false
            }
        }

        return if (bestT < Double.MAX_VALUE) RayWallHit(bestT, bestNx, bestNz, intoPocket) else null
    }
}
