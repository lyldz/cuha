package com.lyldz.cuha.physics

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object ClothIntegrator {

    fun stepBall(
        ball: BallState,
        dt: Double,
        spec: TableGeometrySpec
    ): BallState {
        if (ball.status == BallStatus.POCKETED) return ball

        if (ball.status == BallStatus.FALLING) {
            return stepFallingBall(ball, dt, spec)
        }

        val r = PhysicsConstants.BALL_RADIUS
        val g = PhysicsConstants.GRAVITY

        var vx = ball.vel.x
        var vz = ball.vel.z
        var wx = ball.omega.x
        var wy = ball.omega.y
        var wz = ball.omega.z
        var x = ball.pos.x
        var z = ball.pos.z
        var orient = ball.orientation

        // Alt temas noktası bağıl hızı: u = v + ω × (0, -R, 0) = (vx + R*ωz, 0, vz - R*ωx)
        val ux = vx + r * wz
        val uz = vz - r * wx
        val slipSpeed = sqrt(ux * ux + uz * uz)

        if (slipSpeed > 1e-4) {
            val tToRoll = slipSpeed / (3.5 * PhysicsConstants.MU_SLIDE * g)
            val slideDt = min(dt, tToRoll)
            val dirX = ux / slipSpeed
            val dirZ = uz / slipSpeed
            val af = PhysicsConstants.MU_SLIDE * g
            val afx = -af * dirX
            val afz = -af * dirZ

            x += vx * slideDt + 0.5 * afx * slideDt * slideDt
            z += vz * slideDt + 0.5 * afz * slideDt * slideDt
            vx += afx * slideDt
            vz += afz * slideDt

            // τ = (0,-R,0) × (m*afx, 0, m*afz) => Δωx = -(5/(2R))*afz*dt, Δωz = +(5/(2R))*afx*dt
            val angFactor = 2.5 / r
            wx -= angFactor * afz * slideDt
            wz += angFactor * afx * slideDt

            orient = orient.integrateAngularVelocity(Vec3(wx, wy, wz), slideDt)

            val remDt = dt - slideDt
            if (remDt > 1e-8) {
                // Saf yuvarlanma eşitlemesi
                wx = vz / r
                wz = -vx / r
                val rolled = applyRolling(x, z, vx, vz, wy, orient, remDt, r, g)
                x = rolled.x
                z = rolled.z
                vx = rolled.vx
                vz = rolled.vz
                wx = rolled.wx
                wz = rolled.wz
                wy = rolled.wy
                orient = rolled.orient
            }
        } else {
            wx = vz / r
            wz = -vx / r
            val rolled = applyRolling(x, z, vx, vz, wy, orient, dt, r, g)
            x = rolled.x
            z = rolled.z
            vx = rolled.vx
            vz = rolled.vz
            wx = rolled.wx
            wz = rolled.wz
            wy = rolled.wy
            orient = rolled.orient
        }

        // Dikey spin (ωy) kayma sırasında da çuha burulmasıyla sönümlenir
        if (slipSpeed > 1e-4) {
            wy = decayVerticalSpin(wy, dt, r, g)
        }

        val linSpeed = sqrt(vx * vx + vz * vz)
        val angSpeed = sqrt(wx * wx + wy * wy + wz * wz)
        if (linSpeed < PhysicsConstants.STOP_LINEAR_SPEED && angSpeed < PhysicsConstants.STOP_ANGULAR_SPEED) {
            vx = 0.0
            vz = 0.0
            wx = 0.0
            wy = 0.0
            wz = 0.0
        }

        return ball.copy(
            pos = Vec3(x, r, z),
            vel = Vec3(vx, 0.0, vz),
            omega = Vec3(wx, wy, wz),
            orientation = orient
        )
    }

    private data class RollResult(
        val x: Double,
        val z: Double,
        val vx: Double,
        val vz: Double,
        val wx: Double,
        val wy: Double,
        val wz: Double,
        val orient: Quat
    )

    private fun applyRolling(
        x0: Double,
        z0: Double,
        vx0: Double,
        vz0: Double,
        wy0: Double,
        orient0: Quat,
        dt: Double,
        r: Double,
        g: Double
    ): RollResult {
        var x = x0
        var z = z0
        var vx = vx0
        var vz = vz0

        val speed = sqrt(vx * vx + vz * vz)
        if (speed > 1e-9) {
            val decel = PhysicsConstants.MU_ROLL * g
            val dv = decel * dt
            if (dv >= speed) {
                val tStop = speed / decel
                x += 0.5 * vx * tStop
                z += 0.5 * vz * tStop
                vx = 0.0
                vz = 0.0
            } else {
                val nx = vx / speed
                val nz = vz / speed
                val ax = -decel * nx
                val az = -decel * nz
                x += vx * dt + 0.5 * ax * dt * dt
                z += vz * dt + 0.5 * az * dt * dt
                vx += ax * dt
                vz += az * dt
            }
        }

        val wx = vz / r
        val wz = -vx / r
        val wy = decayVerticalSpin(wy0, dt, r, g)
        val orient = orient0.integrateAngularVelocity(Vec3(wx, wy, wz), dt)
        return RollResult(x, z, vx, vz, wx, wy, wz, orient)
    }

    private fun decayVerticalSpin(wy: Double, dt: Double, r: Double, g: Double): Double {
        if (abs(wy) < 1e-9) return 0.0
        val dwy = (2.5 * PhysicsConstants.MU_SPIN * g / r) * dt
        return if (abs(wy) <= dwy) 0.0 else if (wy > 0.0) wy - dwy else wy + dwy
    }

    private fun stepFallingBall(ball: BallState, dt: Double, spec: TableGeometrySpec): BallState {
        val r = PhysicsConstants.BALL_RADIUS
        val pocket = spec.pockets.getOrNull(ball.pocketIndex) ?: return ball.copy(
            status = BallStatus.POCKETED,
            vel = Vec3.ZERO,
            omega = Vec3.ZERO
        )

        var x = ball.pos.x + ball.vel.x * dt
        var y = ball.pos.y + ball.vel.y * dt - 0.5 * PhysicsConstants.GRAVITY * dt * dt
        var z = ball.pos.z + ball.vel.z * dt

        var vx = ball.vel.x * 0.96
        var vy = ball.vel.y - PhysicsConstants.GRAVITY * dt
        var vz = ball.vel.z * 0.96

        val dx = x - pocket.x
        val dz = z - pocket.z
        val dist = sqrt(dx * dx + dz * dz)
        val maxOffset = max(0.008, pocket.visualRadius - r * 0.45)
        if (dist > maxOffset && dist > 1e-9) {
            val nx = dx / dist
            val nz = dz / dist
            x = pocket.x + nx * maxOffset
            z = pocket.z + nz * maxOffset
            val vn = vx * nx + vz * nz
            if (vn > 0.0) {
                vx -= 1.3 * vn * nx
                vz -= 1.3 * vn * nz
            }
        }

        val orient = ball.orientation.integrateAngularVelocity(ball.omega, dt)
        return if (y <= -2.6 * r) {
            ball.copy(
                pos = Vec3(pocket.x, -2.6 * r, pocket.z),
                vel = Vec3.ZERO,
                omega = Vec3.ZERO,
                orientation = orient,
                status = BallStatus.POCKETED
            )
        } else {
            ball.copy(
                pos = Vec3(x, y, z),
                vel = Vec3(vx, vy, vz),
                orientation = orient
            )
        }
    }
}
