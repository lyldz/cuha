package com.lyldz.cuha.render

import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.Vec2
import com.lyldz.cuha.physics.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

class CameraRig(
    val fovDeg: Float = 24f
) {
    val viewMatrix = FloatArray(16)
    val projMatrix = FloatArray(16)
    val viewProjMatrix = FloatArray(16)
    val invViewProjMatrix = FloatArray(16)
    val cameraPos = FloatArray(3)

    private var viewportWidth = 1920f
    private var viewportHeight = 1080f

    fun update(
        widthPx: Int,
        heightPx: Int,
        spec: TableGeometrySpec,
        leftWingRatio: Float = 0.095f,
        rightWingRatio: Float = 0.095f,
        verticalMarginRatio: Float = 0.035f
    ) {
        val w = max(1, widthPx).toFloat()
        val h = max(1, heightPx).toFloat()
        viewportWidth = w
        viewportHeight = h

        val aspect = w / h
        val fovRad = (fovDeg * PI / 180.0).toFloat()
        val tanHalfFovY = tan(fovRad * 0.5f)
        val tanHalfFovX = tanHalfFovY * aspect

        // Kanatların arasında kalan kullanılabilir yatay genişlik oranı
        val usableWidthFraction = max(0.45f, 1.0f - leftWingRatio - rightWingRatio - 0.02f)
        val usableHeightFraction = max(0.60f, 1.0f - 2.0f * verticalMarginRatio)

        // Masanın dış ahşap çerçevesi: [-outerHalfL, +outerHalfL] × [-outerHalfW, +outerHalfW]
        val outerHalfL = spec.outerHalfL.toFloat()
        val outerHalfW = spec.outerHalfW.toFloat()

        // Masa sol ve sağ kanatların tam ortasına yerleşecek şekilde X merkezi kaydırması
        val wingDeltaNdc = (rightWingRatio - leftWingRatio) // + ise sağ kanat daha geniş -> masa hafif sola kaymalı
        val minYForWidth = (outerHalfL / (tanHalfFovX * usableWidthFraction))
        val minYForHeight = (outerHalfW / (tanHalfFovY * usableHeightFraction))
        // Perspektif eğimi ve top yüksekliği payı için küçük bir güvenlik marjı bırak.
        val camY = (max(minYForWidth, minYForHeight) + 0.08f) * 0.97f

        // Hafif 3B açı eğimi (1.8° kadar) + yukarıdan net görüş
        val camZ = 0.06f
        val lookOffsetX = camY * tanHalfFovX * (wingDeltaNdc * 0.5f)

        cameraPos[0] = lookOffsetX
        cameraPos[1] = camY
        cameraPos[2] = camZ

        setLookAtM(
            viewMatrix,
            eyeX = cameraPos[0], eyeY = cameraPos[1], eyeZ = cameraPos[2],
            centerX = lookOffsetX, centerY = 0f, centerZ = 0f,
            upX = 0f, upY = 0f, upZ = -1f
        )

        setPerspectiveM(
            projMatrix,
            fovDeg = fovDeg,
            aspect = aspect,
            near = 0.2f,
            far = camY + 4.0f
        )

        multiplyMM(viewProjMatrix, projMatrix, viewMatrix)
        invertM(invViewProjMatrix, viewProjMatrix)
    }

    fun worldToNdc(world: Vec3): Vec2 {
        val v = floatArrayOf(world.x.toFloat(), world.y.toFloat(), world.z.toFloat(), 1f)
        val out = FloatArray(4)
        multiplyMV(out, viewProjMatrix, v)
        val invW = if (abs(out[3]) > 1e-6f) 1f / out[3] else 1f
        return Vec2((out[0] * invW).toDouble(), (out[1] * invW).toDouble())
    }

    fun worldToScreen(world: Vec3): Vec2 {
        val ndc = worldToNdc(world)
        val sx = ((ndc.x + 1.0) * 0.5) * viewportWidth
        val sy = ((1.0 - ndc.y) * 0.5) * viewportHeight
        return Vec2(sx, sy)
    }

    fun screenToTablePlane(screenX: Float, screenY: Float, planeY: Double = 0.0): Vec3 {
        val ndcX = (2f * screenX / viewportWidth) - 1f
        val ndcY = 1f - (2f * screenY / viewportHeight)

        val nearClip = floatArrayOf(ndcX, ndcY, -1f, 1f)
        val farClip = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        multiplyMV(nearWorld, invViewProjMatrix, nearClip)
        multiplyMV(farWorld, invViewProjMatrix, farClip)

        val nw = if (abs(nearWorld[3]) > 1e-6f) 1f / nearWorld[3] else 1f
        val fw = if (abs(farWorld[3]) > 1e-6f) 1f / farWorld[3] else 1f

        val ox = (nearWorld[0] * nw).toDouble()
        val oy = (nearWorld[1] * nw).toDouble()
        val oz = (nearWorld[2] * nw).toDouble()
        val fx = (farWorld[0] * fw).toDouble()
        val fy = (farWorld[1] * fw).toDouble()
        val fz = (farWorld[2] * fw).toDouble()

        val dy = fy - oy
        val t = if (abs(dy) > 1e-7) (planeY - oy) / dy else 0.0
        return Vec3(ox + (fx - ox) * t, planeY, oz + (fz - oz) * t)
    }

    companion object {
        fun setPerspectiveM(m: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
            val f = 1f / tan((fovDeg * PI / 360.0).toFloat())
            val rangeRecip = 1f / (near - far)
            m.fill(0f)
            m[0] = f / aspect
            m[5] = f
            m[10] = (far + near) * rangeRecip
            m[11] = -1f
            m[14] = 2f * far * near * rangeRecip
        }

        fun setLookAtM(
            m: FloatArray,
            eyeX: Float, eyeY: Float, eyeZ: Float,
            centerX: Float, centerY: Float, centerZ: Float,
            upX: Float, upY: Float, upZ: Float
        ) {
            var fx = centerX - eyeX
            var fy = centerY - eyeY
            var fz = centerZ - eyeZ
            val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
            fx /= fLen; fy /= fLen; fz /= fLen

            // s = f × up
            var sx = fy * upZ - fz * upY
            var sy = fz * upX - fx * upZ
            var sz = fx * upY - fy * upX
            val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
            sx /= sLen; sy /= sLen; sz /= sLen

            // u = s × f
            val ux = sy * fz - sz * fy
            val uy = sz * fx - sx * fz
            val uz = sx * fy - sy * fx

            m[0] = sx; m[4] = sy; m[8] = sz; m[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
            m[1] = ux; m[5] = uy; m[9] = uz; m[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
            m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
            m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
        }

        fun multiplyMM(out: FloatArray, a: FloatArray, b: FloatArray) {
            for (c in 0 until 4) {
                val b0 = b[c * 4]
                val b1 = b[c * 4 + 1]
                val b2 = b[c * 4 + 2]
                val b3 = b[c * 4 + 3]
                for (r in 0 until 4) {
                    out[c * 4 + r] = a[r] * b0 + a[4 + r] * b1 + a[8 + r] * b2 + a[12 + r] * b3
                }
            }
        }

        fun multiplyMV(out: FloatArray, m: FloatArray, v: FloatArray) {
            for (r in 0 until 4) {
                out[r] = m[r] * v[0] + m[4 + r] * v[1] + m[8 + r] * v[2] + m[12 + r] * v[3]
            }
        }

        fun invertM(mInv: FloatArray, m: FloatArray): Boolean {
            val inv = FloatArray(16)
            inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] +
                m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
            inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] -
                m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
            inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] +
                m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
            inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] -
                m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]

            inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] -
                m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
            inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] +
                m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
            inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] -
                m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
            inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] +
                m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]

            inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] +
                m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
            inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] -
                m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
            inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] +
                m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
            inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] -
                m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]

            inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] -
                m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
            inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] +
                m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
            inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] -
                m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
            inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] +
                m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

            var det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
            if (abs(det) < 1e-12f) return false
            det = 1f / det
            for (i in 0 until 16) {
                mInv[i] = inv[i] * det
            }
            return true
        }
    }
}
