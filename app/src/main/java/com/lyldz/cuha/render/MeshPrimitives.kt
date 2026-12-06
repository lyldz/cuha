package com.lyldz.cuha.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MeshData(
    val vertices: FloatArray, // stride = 8 floats: x,y,z, nx,ny,nz, u,v
    val indices: ShortArray
) {
    fun hasValidVertices(): Boolean {
        if (vertices.isEmpty() || indices.isEmpty() || vertices.size % 8 != 0) return false
        for (v in vertices) {
            if (!v.isFinite()) return false
        }
        val vertCount = vertices.size / 8
        for (idx in indices) {
            val u = idx.toInt() and 0xFFFF
            if (u >= vertCount) return false
        }
        return true
    }
}

object MeshPrimitives {

    fun createUvSphere(rings: Int = 24, sectors: Int = 32): MeshData {
        val verts = ArrayList<Float>((rings + 1) * (sectors + 1) * 8)
        val idx = ArrayList<Short>(rings * sectors * 6)

        for (r in 0..rings) {
            val v = r.toDouble() / rings
            val phi = v * PI
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)
            for (s in 0..sectors) {
                val u = s.toDouble() / sectors
                val theta = u * 2.0 * PI
                val x = (cos(theta) * sinPhi).toFloat()
                val y = cosPhi.toFloat()
                val z = (sin(theta) * sinPhi).toFloat()

                verts.add(x); verts.add(y); verts.add(z)
                verts.add(x); verts.add(y); verts.add(z)
                verts.add(u.toFloat()); verts.add(v.toFloat())
            }
        }

        val stride = sectors + 1
        for (r in 0 until rings) {
            for (s in 0 until sectors) {
                val i0 = (r * stride + s).toShort()
                val i1 = ((r + 1) * stride + s).toShort()
                val i2 = ((r + 1) * stride + (s + 1)).toShort()
                val i3 = (r * stride + (s + 1)).toShort()

                // Dışa bakan CCW üçgen sırası
                idx.add(i0); idx.add(i2); idx.add(i1)
                idx.add(i0); idx.add(i3); idx.add(i2)
            }
        }
        return MeshData(verts.toFloatArray(), idx.toShortArray())
    }

    /**
     * Z ekseni boyunca [zStart .. zEnd] arasında konik silindir (ıstaka segmentleri için).
     */
    fun createTaperedCylinderZ(
        zStart: Float,
        zEnd: Float,
        radiusStart: Float,
        radiusEnd: Float,
        radialSegments: Int = 14
    ): MeshData {
        val verts = ArrayList<Float>((radialSegments + 1) * 2 * 8)
        val idx = ArrayList<Short>(radialSegments * 6)
        val dz = zEnd - zStart
        val dr = radiusStart - radiusEnd
        val slopeLen = sqrt(dz * dz + dr * dr).coerceAtLeast(1e-6f)
        val nTiltZ = dr / slopeLen
        val nTiltR = dz / slopeLen

        for (ring in 0..1) {
            val z = if (ring == 0) zStart else zEnd
            val rad = if (ring == 0) radiusStart else radiusEnd
            val v = ring.toFloat()
            for (s in 0..radialSegments) {
                val u = s.toFloat() / radialSegments
                val ang = (u * 2.0 * PI).toFloat()
                val c = cos(ang)
                val sn = sin(ang)
                verts.add(c * rad); verts.add(sn * rad); verts.add(z)
                verts.add(c * nTiltR); verts.add(sn * nTiltR); verts.add(nTiltZ)
                verts.add(u); verts.add(v)
            }
        }

        val stride = radialSegments + 1
        for (s in 0 until radialSegments) {
            val a = s.toShort()
            val b = (stride + s).toShort()
            val c = (stride + s + 1).toShort()
            val d = (s + 1).toShort()
            idx.add(a); idx.add(b); idx.add(c)
            idx.add(a); idx.add(c); idx.add(d)
        }
        return MeshData(verts.toFloatArray(), idx.toShortArray())
    }

    fun addBox(
        verts: MutableList<Float>,
        idx: MutableList<Short>,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float,
        uvScaleX: Float = 1f, uvScaleZ: Float = 1f
    ) {
        // Üst, Alt, Sol, Sağ, Ön, Arka yüzler
        addQuad(
            verts, idx,
            minX, maxY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, minX, maxY, maxZ,
            0f, 1f, 0f,
            0f, 0f, uvScaleX, uvScaleZ
        )
        addQuad(
            verts, idx,
            minX, minY, maxZ, maxX, minY, maxZ, maxX, minY, minZ, minX, minY, minZ,
            0f, -1f, 0f,
            0f, 0f, uvScaleX, uvScaleZ
        )
        addQuad(
            verts, idx,
            minX, minY, minZ, minX, maxY, minZ, minX, maxY, maxZ, minX, minY, maxZ,
            -1f, 0f, 0f,
            0f, 0f, uvScaleZ, 1f
        )
        addQuad(
            verts, idx,
            maxX, minY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ, maxX, minY, minZ,
            1f, 0f, 0f,
            0f, 0f, uvScaleZ, 1f
        )
        addQuad(
            verts, idx,
            minX, minY, maxZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, minY, maxZ,
            0f, 0f, 1f,
            0f, 0f, uvScaleX, 1f
        )
        addQuad(
            verts, idx,
            maxX, minY, minZ, maxX, maxY, minZ, minX, maxY, minZ, minX, minY, minZ,
            0f, 0f, -1f,
            0f, 0f, uvScaleX, 1f
        )
    }

    fun addQuad(
        verts: MutableList<Float>,
        idx: MutableList<Short>,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f
    ) {
        val base = (verts.size / 8).toShort()
        verts.add(x0); verts.add(y0); verts.add(z0); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(u0); verts.add(v0)
        verts.add(x1); verts.add(y1); verts.add(z1); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(u1); verts.add(v0)
        verts.add(x2); verts.add(y2); verts.add(z2); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(u1); verts.add(v1)
        verts.add(x3); verts.add(y3); verts.add(z3); verts.add(nx); verts.add(ny); verts.add(nz); verts.add(u0); verts.add(v1)

        idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
        idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
    }

    fun addVerticalRing(
        verts: MutableList<Float>,
        idx: MutableList<Short>,
        cx: Float,
        cz: Float,
        innerRadius: Float,
        outerRadius: Float,
        yTop: Float,
        yBottom: Float,
        segments: Int = 20
    ) {
        val base = (verts.size / 8)
        for (i in 0..segments) {
            val t = i.toFloat() / segments
            val ang = (t * 2.0 * PI).toFloat()
            val cs = cos(ang)
            val sn = sin(ang)
            // İç üst (0), iç alt (1), dış üst (2)
            verts.add(cx + cs * innerRadius); verts.add(yTop); verts.add(cz + sn * innerRadius)
            verts.add(-cs); verts.add(0.25f); verts.add(-sn); verts.add(t); verts.add(0f)

            verts.add(cx + cs * innerRadius); verts.add(yBottom); verts.add(cz + sn * innerRadius)
            verts.add(-cs); verts.add(0.25f); verts.add(-sn); verts.add(t); verts.add(1f)

            verts.add(cx + cs * outerRadius); verts.add(yTop); verts.add(cz + sn * outerRadius)
            verts.add(0f); verts.add(1f); verts.add(0f); verts.add(t); verts.add(0.5f)
        }
        for (i in 0 until segments) {
            val cur = base + i * 3
            val nxt = base + (i + 1) * 3
            // İç duvar
            idx.add(cur.toShort()); idx.add((cur + 1).toShort()); idx.add((nxt + 1).toShort())
            idx.add(cur.toShort()); idx.add((nxt + 1).toShort()); idx.add(nxt.toShort())
            // Üst dudak
            idx.add(cur.toShort()); idx.add((cur + 2).toShort()); idx.add((nxt + 2).toShort())
            idx.add(cur.toShort()); idx.add((nxt + 2).toShort()); idx.add(nxt.toShort())
        }
    }

    fun addDisc(
        verts: MutableList<Float>,
        idx: MutableList<Short>,
        cx: Float,
        y: Float,
        cz: Float,
        radius: Float,
        segments: Int = 18
    ) {
        val centerIdx = (verts.size / 8).toShort()
        verts.add(cx); verts.add(y); verts.add(cz)
        verts.add(0f); verts.add(1f); verts.add(0f)
        verts.add(0.5f); verts.add(0.5f)
        for (i in 0..segments) {
            val ang = (i.toDouble() / segments * 2.0 * PI).toFloat()
            val cs = cos(ang)
            val sn = sin(ang)
            verts.add(cx + cs * radius); verts.add(y); verts.add(cz + sn * radius)
            verts.add(0f); verts.add(1f); verts.add(0f)
            verts.add(0.5f + cs * 0.5f); verts.add(0.5f + sn * 0.5f)
        }
        for (i in 0 until segments) {
            idx.add(centerIdx)
            idx.add((centerIdx + 1 + i).toShort())
            idx.add((centerIdx + 2 + i).toShort())
        }
    }

    /**
     * Shadow quad: stride 5 floats (x, y, z, localU, localV)
     */
    fun createShadowQuad(): Pair<FloatArray, ShortArray> {
        val verts = floatArrayOf(
            -1f, 0f, -1f, -1f, -1f,
            1f, 0f, -1f, 1f, -1f,
            1f, 0f, 1f, 1f, 1f,
            -1f, 0f, 1f, -1f, 1f
        )
        val idx = shortArrayOf(0, 1, 2, 0, 2, 3)
        return verts to idx
    }
}
