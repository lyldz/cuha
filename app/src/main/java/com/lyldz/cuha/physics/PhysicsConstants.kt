package com.lyldz.cuha.physics

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class TableSize(val length: Double, val width: Double, val key: String) {
    SEVEN_FT(1.9812, 0.9906, "7ft"),
    EIGHT_FT(2.2352, 1.1176, "8ft"),
    NINE_FT(2.5400, 1.2700, "9ft")
}

object PhysicsConstants {
    const val BALL_RADIUS = 0.028575
    const val BALL_DIAMETER = BALL_RADIUS * 2.0
    const val BALL_MASS = 0.170
    const val CUE_EFFECTIVE_MASS = 0.540
    const val BALL_INERTIA = 0.4 * BALL_MASS * BALL_RADIUS * BALL_RADIUS
    const val GRAVITY = 9.81

    // Çuha ve darbe fizik katsayıları (Alciatore / Mathavan uyumlu)
    const val MU_SLIDE = 0.20
    const val MU_ROLL = 0.014
    const val MU_SPIN = 0.044
    const val E_TIP = 0.78
    const val E_BALL_BALL = 0.94
    const val MU_BALL_BALL_SIM = 0.05
    const val MU_BALL_BALL_RELAXED = 0.012
    const val E_CUSHION_BASE = 0.83
    const val MU_CUSHION = 0.16
    const val CUSHION_HEIGHT = 1.27 * BALL_RADIUS

    const val SQUIRT_SIM = 0.045
    const val SQUIRT_RELAXED = 0.008

    const val MIN_CUE_SPEED = 0.35
    const val MAX_CUE_SPEED = 9.20
    const val MAX_ELEVATION_RAD = 60.0 * PI / 180.0
    const val MISCUE_RADIUS_RATIO = 0.55
    const val MAX_TIP_OFFSET_RATIO = 0.68

    const val STOP_LINEAR_SPEED = 0.004
    const val STOP_ANGULAR_SPEED = 0.15
    const val SUBSTEP_DT = 1.0 / 360.0
    const val RACK_MICRO_GAP = 0.00015

    const val JAW_RADIUS = 0.015
    const val CORNER_CUT = 0.091
    const val SIDE_CUT = 0.081
    const val RAIL_WOOD_WIDTH = 0.112
    const val RAIL_WOOD_HEIGHT = 0.041
}

data class Segment2D(
    val ax: Double,
    val az: Double,
    val bx: Double,
    val bz: Double,
    val nx: Double,
    val nz: Double,
    val isJawThroat: Boolean = false
)

data class JawKnuckle(
    val x: Double,
    val z: Double,
    val radius: Double
)

data class PocketSpec(
    val index: Int,
    val x: Double,
    val z: Double,
    val dropRadius: Double,
    val visualRadius: Double,
    val isCorner: Boolean
)

class TableGeometrySpec(val tableSize: TableSize) {
    val halfL: Double = tableSize.length * 0.5
    val halfW: Double = tableSize.width * 0.5
    val outerHalfL: Double = halfL + PhysicsConstants.RAIL_WOOD_WIDTH
    val outerHalfW: Double = halfW + PhysicsConstants.RAIL_WOOD_WIDTH
    val headStringX: Double = -halfL * 0.5
    val footSpotX: Double = halfL * 0.5

    val pockets: List<PocketSpec>
    val jaws: List<JawKnuckle>
    val segments: List<Segment2D>
    val diamonds: List<Vec2>

    init {
        val cCut = PhysicsConstants.CORNER_CUT
        val sCut = PhysicsConstants.SIDE_CUT
        val rJ = PhysicsConstants.JAW_RADIUS

        pockets = listOf(
            // 0: Sol Üst, 1: Orta Üst, 2: Sağ Üst, 3: Sağ Alt, 4: Orta Alt, 5: Sol Alt
            PocketSpec(0, -halfL - 0.008, -halfW - 0.008, 0.058, 0.057, true),
            PocketSpec(1, 0.0, -halfW - 0.024, 0.052, 0.054, false),
            PocketSpec(2, +halfL + 0.008, -halfW - 0.008, 0.058, 0.057, true),
            PocketSpec(3, +halfL + 0.008, +halfW + 0.008, 0.058, 0.057, true),
            PocketSpec(4, 0.0, +halfW + 0.024, 0.052, 0.054, false),
            PocketSpec(5, -halfL - 0.008, +halfW + 0.008, 0.058, 0.057, true)
        )

        jaws = listOf(
            // Üst-sol köşe
            JawKnuckle(-halfL + cCut, -halfW - rJ, rJ),
            JawKnuckle(-halfL - rJ, -halfW + cCut, rJ),
            // Üst-orta cep
            JawKnuckle(-sCut, -halfW - rJ, rJ),
            JawKnuckle(+sCut, -halfW - rJ, rJ),
            // Üst-sağ köşe
            JawKnuckle(+halfL - cCut, -halfW - rJ, rJ),
            JawKnuckle(+halfL + rJ, -halfW + cCut, rJ),
            // Alt-sağ köşe
            JawKnuckle(+halfL + rJ, +halfW - cCut, rJ),
            JawKnuckle(+halfL - cCut, +halfW + rJ, rJ),
            // Alt-orta cep
            JawKnuckle(+sCut, +halfW + rJ, rJ),
            JawKnuckle(-sCut, +halfW + rJ, rJ),
            // Alt-sol köşe
            JawKnuckle(-halfL + cCut, +halfW + rJ, rJ),
            JawKnuckle(-halfL - rJ, +halfW - cCut, rJ)
        )

        segments = listOf(
            // 6 Ana düz bant
            Segment2D(-halfL + cCut, -halfW, -sCut, -halfW, 0.0, 1.0),
            Segment2D(+sCut, -halfW, +halfL - cCut, -halfW, 0.0, 1.0),
            Segment2D(+halfL - cCut, +halfW, +sCut, +halfW, 0.0, -1.0),
            Segment2D(-sCut, +halfW, -halfL + cCut, +halfW, 0.0, -1.0),
            Segment2D(-halfL, +halfW - cCut, -halfL, -halfW + cCut, 1.0, 0.0),
            Segment2D(+halfL, -halfW + cCut, +halfL, +halfW - cCut, -1.0, 0.0),

            // 12 Delik boğaz duvarı (boşluk bırakmadan cep ağzına yönlendirir)
            normalizedSeg(-halfL + cCut, -halfW, -halfL + 0.016, -halfW - 0.044, isThroat = true, inwardRef = Vec2(-halfL - 0.01, -halfW - 0.01)),
            normalizedSeg(-halfL, -halfW + cCut, -halfL - 0.044, -halfW + 0.016, isThroat = true, inwardRef = Vec2(-halfL - 0.01, -halfW - 0.01)),

            normalizedSeg(-sCut, -halfW, -0.056, -halfW - 0.048, isThroat = true, inwardRef = Vec2(0.0, -halfW - 0.025)),
            normalizedSeg(+sCut, -halfW, +0.056, -halfW - 0.048, isThroat = true, inwardRef = Vec2(0.0, -halfW - 0.025)),

            normalizedSeg(+halfL - cCut, -halfW, +halfL - 0.016, -halfW - 0.044, isThroat = true, inwardRef = Vec2(+halfL + 0.01, -halfW - 0.01)),
            normalizedSeg(+halfL, -halfW + cCut, +halfL + 0.044, -halfW + 0.016, isThroat = true, inwardRef = Vec2(+halfL + 0.01, -halfW - 0.01)),

            normalizedSeg(+halfL, +halfW - cCut, +halfL + 0.044, +halfW - 0.016, isThroat = true, inwardRef = Vec2(+halfL + 0.01, +halfW + 0.01)),
            normalizedSeg(+halfL - cCut, +halfW, +halfL - 0.016, +halfW + 0.044, isThroat = true, inwardRef = Vec2(+halfL + 0.01, +halfW + 0.01)),

            normalizedSeg(+sCut, +halfW, +0.056, +halfW + 0.048, isThroat = true, inwardRef = Vec2(0.0, +halfW + 0.025)),
            normalizedSeg(-sCut, +halfW, -0.056, +halfW + 0.048, isThroat = true, inwardRef = Vec2(0.0, +halfW + 0.025)),

            normalizedSeg(-halfL + cCut, +halfW, -halfL + 0.016, +halfW + 0.044, isThroat = true, inwardRef = Vec2(-halfL - 0.01, +halfW + 0.01)),
            normalizedSeg(-halfL, +halfW - cCut, -halfL - 0.044, +halfW - 0.016, isThroat = true, inwardRef = Vec2(-halfL - 0.01, +halfW + 0.01))
        )

        // 18 sedef elmas noktası (WPA standardı: 4 bölme × 2 uzun kenar = 12 nokta + 3 × 2 kısa kenar = 6 nokta)
        val diamondList = ArrayList<Vec2>(18)
        val railDiamondZ = halfW + PhysicsConstants.RAIL_WOOD_WIDTH * 0.50
        val railDiamondX = halfL + PhysicsConstants.RAIL_WOOD_WIDTH * 0.50
        for (i in 1..3) {
            val xLeft = -halfL + (i / 4.0) * halfL
            val xRight = +(i / 4.0) * halfL
            diamondList.add(Vec2(xLeft, -railDiamondZ))
            diamondList.add(Vec2(xRight, -railDiamondZ))
            diamondList.add(Vec2(xLeft, +railDiamondZ))
            diamondList.add(Vec2(xRight, +railDiamondZ))
        }
        for (i in 1..3) {
            val zPos = -halfW + (i / 4.0) * tableSize.width
            diamondList.add(Vec2(-railDiamondX, zPos))
            diamondList.add(Vec2(+railDiamondX, zPos))
        }
        diamonds = diamondList
    }

    fun minCueElevationForBall(ballPos: Vec3, azimuthRad: Double): Double {
        // Istaka arkası: -fwd yönünde bant yüksekliğini aşmak için minimum dikey eğim
        val backX = -cos(azimuthRad)
        val backZ = -sin(azimuthRad)
        var minElev = 0.035 // ~2° doğal masaüstü tutuş açısı
        val r = PhysicsConstants.BALL_RADIUS
        val railTopClearance = PhysicsConstants.RAIL_WOOD_HEIGHT - r + 0.008
        if (railTopClearance <= 0.0) return minElev

        val steps = 16
        val checkDist = 0.40
        for (i in 1..steps) {
            val d = checkDist * (i / steps.toDouble())
            val px = ballPos.x + backX * d
            val pz = ballPos.z + backZ * d
            val overRail = (px < -halfL - 0.004 || px > halfL + 0.004 ||
                pz < -halfW - 0.004 || pz > halfW + 0.004)
            if (overRail) {
                val needed = atan2(railTopClearance, max(d, 0.045))
                minElev = max(minElev, needed.coerceAtMost(0.50))
                break
            }
        }
        return minElev
    }

    private fun normalizedSeg(
        ax: Double,
        az: Double,
        bx: Double,
        bz: Double,
        isThroat: Boolean,
        inwardRef: Vec2
    ): Segment2D {
        val dx = bx - ax
        val dz = bz - az
        val len = kotlin.math.hypot(dx, dz).coerceAtLeast(1e-9)
        var nx = -dz / len
        var nz = dx / len
        val midX = 0.5 * (ax + bx)
        val midZ = 0.5 * (az + bz)
        if ((inwardRef.x - midX) * nx + (inwardRef.y - midZ) * nz < 0.0) {
            nx = -nx
            nz = -nz
        }
        return Segment2D(ax, az, bx, bz, nx, nz, isThroat)
    }
}
