package com.lyldz.cuha.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object CueStrikeModel {

    private fun Double.finiteOr(fallback: Double): Double = if (isFinite()) this else fallback

    private fun Vec3.finiteOrZero(): Vec3 = if (isFinite()) this else Vec3.ZERO

    fun applyStrike(
        cueBall: BallState,
        shot: ShotParams,
        profile: PhysicsProfile
    ): Pair<BallState, CollisionEvent.CueStrike> {
        val r = PhysicsConstants.BALL_RADIUS
        val m = PhysicsConstants.BALL_MASS
        val cueMass = PhysicsConstants.CUE_EFFECTIVE_MASS
        val speed = shot.cueSpeedMps
            .finiteOr(PhysicsConstants.MIN_CUE_SPEED)
            .coerceIn(PhysicsConstants.MIN_CUE_SPEED, PhysicsConstants.MAX_CUE_SPEED)
        val theta = shot.elevationRad
            .finiteOr(0.0)
            .coerceIn(0.0, PhysicsConstants.MAX_ELEVATION_RAD)

        var aNorm = shot.tipOffsetX
            .finiteOr(0.0)
            .coerceIn(-1.0, 1.0) * PhysicsConstants.MAX_TIP_OFFSET_RATIO
        var bNorm = shot.tipOffsetY
            .finiteOr(0.0)
            .coerceIn(-1.0, 1.0) * PhysicsConstants.MAX_TIP_OFFSET_RATIO
        val offsetMag = hypot(aNorm, bNorm)

        var isMiscue = false
        if (profile == PhysicsProfile.SIMULATION && offsetMag > PhysicsConstants.MISCUE_RADIUS_RATIO) {
            isMiscue = true
        } else if (profile == PhysicsProfile.RELAXED && offsetMag > 0.52) {
            val scale = 0.52 / offsetMag
            aNorm *= scale
            bNorm *= scale
        }

        val azimuth = shot.azimuthRad.finiteOr(0.0)
        val fwd = Vec3(cos(azimuth), 0.0, sin(azimuth))
        val right = Vec3(-sin(azimuth), 0.0, cos(azimuth))
        val up = Vec3.UP

        if (isMiscue) {
            // Deterministik uç kayması: zayıf itki ve ofset yönünün tersine kaçma
            val dirMag = offsetMag.coerceAtLeast(1e-4)
            val ux = aNorm / dirMag
            val uy = bNorm / dirMag
            val deflectSpeed = speed * 0.36
            val vel = (fwd * 0.65 + right * (ux * 0.72)) * deflectSpeed
            val omega = Vec3(0.0, ux * 18.0, -uy * 12.0)
            val updated = cueBall.copy(
                vel = Vec3(vel.x, 0.0, vel.z).finiteOrZero(),
                omega = omega.finiteOrZero()
            )
            return updated to CollisionEvent.CueStrike(
                deflectSpeed.finiteOr(0.0),
                isMiscue = true
            )
        }

        val a = aNorm * r
        val b = bNorm * r

        // Alciatore efektif darbe-momentum formülü
        val jEff = (1.0 + PhysicsConstants.E_TIP) * m * cueMass * speed /
            (m + cueMass + (5.0 / (2.0 * r * r)) * m * (a * a + b * b))

        val vForward = (jEff / m) * cos(theta)
        val squirtCoeff = if (profile == PhysicsProfile.SIMULATION) {
            PhysicsConstants.SQUIRT_SIM
        } else {
            PhysicsConstants.SQUIRT_RELAXED
        }
        val vSquirt = -squirtCoeff * aNorm * vForward
        val v0 = fwd * vForward + right * vSquirt

        // Sağ falso (a > 0) ve dikey eğim (theta > 0) -> fwd*sin(theta) bileşeniyle sağa kavis (swerve) verir
        // Üst falso (b > 0) -> -right ekseninde dönüşle ileri yuvarlanma (follow) verir
        val spinFactor = 5.0 * jEff / (2.0 * m * r * r)
        val spinAxisTerm = fwd * (a * sin(theta)) + up * (a * cos(theta)) - right * b
        val omega0 = spinAxisTerm * spinFactor

        // Aşırı düşük değerleri temizle
        val cleanVel = Vec3(
            if (abs(v0.x) < 1e-9) 0.0 else v0.x,
            0.0,
            if (abs(v0.z) < 1e-9) 0.0 else v0.z
        )

        val updated = cueBall.copy(
            vel = cleanVel.finiteOrZero(),
            omega = omega0.finiteOrZero()
        )
        return updated to CollisionEvent.CueStrike(speed.finiteOr(0.0), isMiscue = false)
    }
}
