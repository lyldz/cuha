package com.lyldz.cuha.render

import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.TableGeometrySpec

data class TableMeshes(
    val felt: MeshData,
    val cushions: MeshData,
    val woodRails: MeshData,
    val pocketWells: MeshData,
    val metalCastings: MeshData,
    val diamonds: MeshData
) {
    fun allValid(): Boolean =
        felt.hasValidVertices() &&
            cushions.hasValidVertices() &&
            woodRails.hasValidVertices() &&
            pocketWells.hasValidVertices() &&
            metalCastings.hasValidVertices() &&
            diamonds.hasValidVertices()
}

object TableGeometry {

    fun build(spec: TableGeometrySpec): TableMeshes {
        val hl = spec.halfL.toFloat()
        val hw = spec.halfW.toFloat()
        val ohl = spec.outerHalfL.toFloat()
        val ohw = spec.outerHalfW.toFloat()
        val railH = PhysicsConstants.RAIL_WOOD_HEIGHT.toFloat()
        val cushH = PhysicsConstants.CUSHION_HEIGHT.toFloat()
        val cCut = PhysicsConstants.CORNER_CUT.toFloat()
        val sCut = PhysicsConstants.SIDE_CUT.toFloat()
        val rJ = PhysicsConstants.JAW_RADIUS.toFloat()

        // 1. Çuha zemini (bantların altına uzanır, ceplerde delikler siyah kuyu ile örtülür)
        val feltVerts = ArrayList<Float>(64)
        val feltIdx = ArrayList<Short>(24)
        MeshPrimitives.addQuad(
            feltVerts, feltIdx,
            -hl - 0.04f, 0f, -hw - 0.04f,
            +hl + 0.04f, 0f, -hw - 0.04f,
            +hl + 0.04f, 0f, +hw + 0.04f,
            -hl - 0.04f, 0f, +hw + 0.04f,
            0f, 1f, 0f,
            0f, 0f, 1f, 1f
        )

        // 2. 6 kauçuk bant (delik açıklıkları tam fizik geometrisine uyumlu)
        val cushVerts = ArrayList<Float>()
        val cushIdx = ArrayList<Short>()
        val cushDepth = 0.036f
        val cushBot = 0.012f
        // Üst bantlar
        addCushionStripZ(cushVerts, cushIdx, -hl + cCut, -sCut, -hw, -hw - cushDepth, cushBot, cushH)
        addCushionStripZ(cushVerts, cushIdx, +sCut, +hl - cCut, -hw, -hw - cushDepth, cushBot, cushH)
        // Alt bantlar
        addCushionStripZ(cushVerts, cushIdx, -hl + cCut, -sCut, +hw, +hw + cushDepth, cushBot, cushH)
        addCushionStripZ(cushVerts, cushIdx, +sCut, +hl - cCut, +hw, +hw + cushDepth, cushBot, cushH)
        // Sol ve sağ bantlar
        addCushionStripX(cushVerts, cushIdx, -hw + cCut, +hw - cCut, -hl, -hl - cushDepth, cushBot, cushH)
        addCushionStripX(cushVerts, cushIdx, -hw + cCut, +hw - cCut, +hl, +hl + cushDepth, cushBot, cushH)

        // 12 çene ucu yuvarlak kauçuk tamponu
        for (j in spec.jaws) {
            MeshPrimitives.addVerticalRing(
                cushVerts, cushIdx,
                j.x.toFloat(), j.z.toFloat(),
                innerRadius = 0.002f,
                outerRadius = rJ,
                yTop = cushH,
                yBottom = 0.008f,
                segments = 10
            )
        }

        // 3. Ahşap kasa küpeşteleri (delik ağızlarını açık bırakan 6 ahşap ray)
        val woodVerts = ArrayList<Float>()
        val woodIdx = ArrayList<Short>()
        val railInnerZ = hw + 0.028f
        val railInnerX = hl + 0.028f
        val sideOpening = 0.082f
        val cornerGap = 0.088f
        // Üst 2 ahşap ray
        MeshPrimitives.addBox(woodVerts, woodIdx, -hl + cornerGap, 0.0f, -ohw, -sideOpening, railH, -railInnerZ, 2f, 0.4f)
        MeshPrimitives.addBox(woodVerts, woodIdx, +sideOpening, 0.0f, -ohw, +hl - cornerGap, railH, -railInnerZ, 2f, 0.4f)
        // Alt 2 ahşap ray
        MeshPrimitives.addBox(woodVerts, woodIdx, -hl + cornerGap, 0.0f, railInnerZ, -sideOpening, railH, ohw, 2f, 0.4f)
        MeshPrimitives.addBox(woodVerts, woodIdx, +sideOpening, 0.0f, railInnerZ, +hl - cornerGap, railH, ohw, 2f, 0.4f)
        // Sol ve sağ ahşap raylar
        MeshPrimitives.addBox(woodVerts, woodIdx, -ohl, 0.0f, -hw + cornerGap, -railInnerX, railH, +hw - cornerGap, 0.4f, 2f)
        MeshPrimitives.addBox(woodVerts, woodIdx, railInnerX, 0.0f, -hw + cornerGap, ohl, railH, +hw - cornerGap, 0.4f, 2f)
        // Alt masa eteği (gövde)
        MeshPrimitives.addBox(woodVerts, woodIdx, -ohl, -0.09f, -ohw, ohl, -0.004f, ohw, 4f, 2f)

        // 4. 6 karanlık delik kuyusu (cep derinliği ve yan çeperleri)
        val pocketVerts = ArrayList<Float>()
        val pocketIdx = ArrayList<Short>()
        val metalVerts = ArrayList<Float>()
        val metalIdx = ArrayList<Short>()
        for (p in spec.pockets) {
            val px = p.x.toFloat()
            val pz = p.z.toFloat()
            val pr = p.visualRadius.toFloat()
            MeshPrimitives.addDisc(pocketVerts, pocketIdx, px, 0.0012f, pz, pr * 0.96f, 22)
            MeshPrimitives.addVerticalRing(
                pocketVerts, pocketIdx,
                px, pz,
                innerRadius = pr * 0.96f,
                outerRadius = pr * 1.18f,
                yTop = railH * 0.85f,
                yBottom = 0.001f,
                segments = 20
            )
            // Metal köşe/orta ağız çerçeve halkası
            MeshPrimitives.addVerticalRing(
                metalVerts, metalIdx,
                px, pz,
                innerRadius = pr * 1.05f,
                outerRadius = pr * 1.38f,
                yTop = railH + 0.002f,
                yBottom = railH * 0.65f,
                segments = 20
            )
        }

        // 5. 18 sedef elmas nişan noktası
        val diamVerts = ArrayList<Float>()
        val diamIdx = ArrayList<Short>()
        val dr = 0.0072f
        val dy = railH + 0.0015f
        for (d in spec.diamonds) {
            val cx = d.x.toFloat()
            val cz = d.y.toFloat()
            val base = (diamVerts.size / 8).toShort()
            diamVerts.add(cx); diamVerts.add(dy); diamVerts.add(cz - dr); diamVerts.add(0f); diamVerts.add(1f); diamVerts.add(0f); diamVerts.add(0.5f); diamVerts.add(0f)
            diamVerts.add(cx + dr * 0.7f); diamVerts.add(dy); diamVerts.add(cz); diamVerts.add(0f); diamVerts.add(1f); diamVerts.add(0f); diamVerts.add(1f); diamVerts.add(0.5f)
            diamVerts.add(cx); diamVerts.add(dy); diamVerts.add(cz + dr); diamVerts.add(0f); diamVerts.add(1f); diamVerts.add(0f); diamVerts.add(0.5f); diamVerts.add(1f)
            diamVerts.add(cx - dr * 0.7f); diamVerts.add(dy); diamVerts.add(cz); diamVerts.add(0f); diamVerts.add(1f); diamVerts.add(0f); diamVerts.add(0f); diamVerts.add(0.5f)
            diamIdx.add(base); diamIdx.add((base + 1).toShort()); diamIdx.add((base + 2).toShort())
            diamIdx.add(base); diamIdx.add((base + 2).toShort()); diamIdx.add((base + 3).toShort())
        }

        return TableMeshes(
            felt = MeshData(feltVerts.toFloatArray(), feltIdx.toShortArray()),
            cushions = MeshData(cushVerts.toFloatArray(), cushIdx.toShortArray()),
            woodRails = MeshData(woodVerts.toFloatArray(), woodIdx.toShortArray()),
            pocketWells = MeshData(pocketVerts.toFloatArray(), pocketIdx.toShortArray()),
            metalCastings = MeshData(metalVerts.toFloatArray(), metalIdx.toShortArray()),
            diamonds = MeshData(diamVerts.toFloatArray(), diamIdx.toShortArray())
        )
    }

    private fun addCushionStripZ(
        verts: MutableList<Float>,
        idx: MutableList<Short>,
        x0: Float,
        x1: Float,
        zNose: Float,
        zBack: Float,
        yBot: Float,
        yTop: Float
    ) {
        val minZ = minOf(zNose, zBack)
        val maxZ = maxOf(zNose, zBack)
        MeshPrimitives.addBox(verts, idx, x0, yBot, minZ, x1, yTop, maxZ, 1f, 1f)
    }

    private fun addCushionStripX(
        verts: MutableList<Float>,
        idx: MutableList<Short>,
        z0: Float,
        z1: Float,
        xNose: Float,
        xBack: Float,
        yBot: Float,
        yTop: Float
    ) {
        val minX = minOf(xNose, xBack)
        val maxX = maxOf(xNose, xBack)
        MeshPrimitives.addBox(verts, idx, minX, yBot, z0, maxX, yTop, z1, 1f, 1f)
    }
}
