package com.lyldz.cuha.rules

import com.lyldz.cuha.physics.BallState
import com.lyldz.cuha.physics.CollisionSolver
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.ShotParams
import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.Vec3
import com.lyldz.cuha.physics.WorldSnapshot

enum class PracticePreset {
    FULL_BREAK,
    DRAW_TEST,
    FOLLOW_TEST,
    MASSE_CURVE,
    CUSHION_ENGLISH
}

class PracticeManager {
    private val undoStack = ArrayDeque<WorldSnapshot>()
    private var lastReplay: Pair<WorldSnapshot, ShotParams>? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canReplay: Boolean get() = lastReplay != null

    fun clear() {
        undoStack.clear()
        lastReplay = null
    }

    fun recordShot(beforeBalls: List<BallState>, shot: ShotParams) {
        val snap = WorldSnapshot(beforeBalls.map { it.copy() })
        if (undoStack.size >= 30) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snap)
        lastReplay = snap to shot
    }

    fun undo(): List<BallState>? = if (undoStack.isEmpty()) null else undoStack.removeLast().balls

    fun getLastReplay(): Pair<WorldSnapshot, ShotParams>? = lastReplay

    fun buildPreset(preset: PracticePreset, spec: TableGeometrySpec): Pair<List<BallState>, ShotParams> {
        val r = PhysicsConstants.BALL_RADIUS
        return when (preset) {
            PracticePreset.FULL_BREAK -> {
                val balls = CollisionSolver.rackEightBall(spec, seed = 42L)
                balls to ShotParams(
                    azimuthRad = 0.0,
                    elevationRad = 0.04,
                    tipOffsetX = 0.0,
                    tipOffsetY = 0.15,
                    cueSpeedMps = 7.6
                )
            }
            PracticePreset.DRAW_TEST -> {
                val balls = listOf(
                    BallState(0, Vec3(-0.26, r, 0.0)),
                    BallState(1, Vec3(+0.18, r, 0.0)),
                    BallState(9, Vec3(-0.62, r, 0.24))
                )
                balls to ShotParams(
                    azimuthRad = 0.0,
                    elevationRad = 0.04,
                    tipOffsetX = 0.0,
                    tipOffsetY = -0.62,
                    cueSpeedMps = 3.8
                )
            }
            PracticePreset.FOLLOW_TEST -> {
                val balls = listOf(
                    BallState(0, Vec3(-0.38, r, 0.0)),
                    BallState(2, Vec3(+0.05, r, 0.0)),
                    BallState(8, Vec3(+0.58, r, -0.22))
                )
                balls to ShotParams(
                    azimuthRad = 0.0,
                    elevationRad = 0.04,
                    tipOffsetX = 0.0,
                    tipOffsetY = +0.62,
                    cueSpeedMps = 3.6
                )
            }
            PracticePreset.MASSE_CURVE -> {
                val balls = listOf(
                    BallState(0, Vec3(-0.48, r, 0.0)),
                    BallState(8, Vec3(-0.18, r, 0.0)), // Yol üstünde engel top
                    BallState(3, Vec3(+0.38, r, 0.16))  // Eğim + sağ falso ile kavisli hedef
                )
                balls to ShotParams(
                    azimuthRad = -0.18,
                    elevationRad = 42.0 * Math.PI / 180.0,
                    tipOffsetX = +0.60,
                    tipOffsetY = -0.20,
                    cueSpeedMps = 3.4
                )
            }
            PracticePreset.CUSHION_ENGLISH -> {
                val balls = listOf(
                    BallState(0, Vec3(0.0, r, 0.18)),
                    BallState(4, Vec3(0.45, r, -0.18))
                )
                balls to ShotParams(
                    azimuthRad = -Math.PI / 2.0,
                    elevationRad = 0.05,
                    tipOffsetX = +0.64,
                    tipOffsetY = 0.0,
                    cueSpeedMps = 4.2
                )
            }
        }
    }
}
