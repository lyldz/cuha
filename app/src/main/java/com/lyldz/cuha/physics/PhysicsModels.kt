package com.lyldz.cuha.physics

enum class BallStatus {
    ON_TABLE,
    FALLING,
    POCKETED
}

data class BallState(
    val id: Int,
    val pos: Vec3,
    val vel: Vec3 = Vec3.ZERO,
    val omega: Vec3 = Vec3.ZERO,
    val orientation: Quat = Quat.IDENTITY,
    val status: BallStatus = BallStatus.ON_TABLE,
    val pocketIndex: Int = -1
) {
    val isCueBall: Boolean get() = id == 0
    val isEightBall: Boolean get() = id == 8
    val isSolid: Boolean get() = id in 1..7
    val isStripe: Boolean get() = id in 9..15
    val isActiveOnTable: Boolean get() = status == BallStatus.ON_TABLE
}

data class ShotParams(
    val azimuthRad: Double,
    val elevationRad: Double,
    val tipOffsetX: Double, // -1.0 (sol) .. +1.0 (sağ)
    val tipOffsetY: Double, // -1.0 (alt/draw) .. +1.0 (üst/follow)
    val cueSpeedMps: Double
)

enum class PhysicsProfile {
    SIMULATION,
    RELAXED
}

sealed interface CollisionEvent {
    data class CueStrike(val speedMps: Double, val isMiscue: Boolean) : CollisionEvent
    data class BallBall(val ballA: Int, val ballB: Int, val impactSpeed: Double) : CollisionEvent
    data class Cushion(val ballId: Int, val impactSpeed: Double) : CollisionEvent
    data class Jaw(val ballId: Int, val impactSpeed: Double) : CollisionEvent
    data class Pocketed(val ballId: Int, val pocketIndex: Int, val impactSpeed: Double) : CollisionEvent
}

data class WorldSnapshot(val balls: List<BallState>)
