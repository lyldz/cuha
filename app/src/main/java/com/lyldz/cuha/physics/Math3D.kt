package com.lyldz.cuha.physics

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Double) = Vec2(x * s, y * s)
    fun dot(o: Vec2): Double = x * o.x + y * o.y
    fun lenSq(): Double = x * x + y * y
    fun len(): Double = sqrt(lenSq())
    fun normalized(): Vec2 {
        val l = len()
        return if (l > 1e-12) Vec2(x / l, y / l) else ZERO
    }

    companion object {
        val ZERO = Vec2(0.0, 0.0)
    }
}

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Double) = Vec3(x / s, y / s, z / s)

    fun dot(o: Vec3): Double = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lenSq(): Double = x * x + y * y + z * z
    fun len(): Double = sqrt(lenSq())

    fun horizontalLen(): Double = sqrt(x * x + z * z)

    fun normalized(): Vec3 {
        val l = len()
        return if (l > 1e-12) Vec3(x / l, y / l, z / l) else ZERO
    }

    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
        val UP = Vec3(0.0, 1.0, 0.0)
    }
}

data class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    fun isFinite(): Boolean = w.isFinite() && x.isFinite() && y.isFinite() && z.isFinite()

    fun normalized(): Quat {
        val n = sqrt(w * w + x * x + y * y + z * z)
        return if (n > 1e-12) Quat(w / n, x / n, y / n, z / n) else IDENTITY
    }

    operator fun times(o: Quat) = Quat(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w
    )

    fun integrateAngularVelocity(omega: Vec3, dt: Double): Quat {
        val speed = omega.len()
        if (speed < 1e-10 || dt <= 0.0) return this
        val halfAngle = 0.5 * speed * dt
        val s = sin(halfAngle) / speed
        val delta = Quat(cos(halfAngle), omega.x * s, omega.y * s, omega.z * s)
        return (delta * this).normalized()
    }

    /**
     * Column-major 4x4 rotation+translation matrix suitable for OpenGL ES.
     */
    fun toColumnMajorMat4(pos: Vec3, scale: Float = 1f, out: FloatArray) {
        val xx = x * x
        val yy = y * y
        val zz = z * z
        val xy = x * y
        val xz = x * z
        val yz = y * z
        val wx = w * x
        val wy = w * y
        val wz = w * z

        out[0] = ((1.0 - 2.0 * (yy + zz)) * scale).toFloat()
        out[1] = ((2.0 * (xy + wz)) * scale).toFloat()
        out[2] = ((2.0 * (xz - wy)) * scale).toFloat()
        out[3] = 0f

        out[4] = ((2.0 * (xy - wz)) * scale).toFloat()
        out[5] = ((1.0 - 2.0 * (xx + zz)) * scale).toFloat()
        out[6] = ((2.0 * (yz + wx)) * scale).toFloat()
        out[7] = 0f

        out[8] = ((2.0 * (xz + wy)) * scale).toFloat()
        out[9] = ((2.0 * (yz - wx)) * scale).toFloat()
        out[10] = ((1.0 - 2.0 * (xx + yy)) * scale).toFloat()
        out[11] = 0f

        out[12] = pos.x.toFloat()
        out[13] = pos.y.toFloat()
        out[14] = pos.z.toFloat()
        out[15] = 1f
    }

    companion object {
        val IDENTITY = Quat(1.0, 0.0, 0.0, 0.0)
    }
}
