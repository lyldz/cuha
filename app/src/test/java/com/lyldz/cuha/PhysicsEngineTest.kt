package com.lyldz.cuha

import com.lyldz.cuha.physics.BallState
import com.lyldz.cuha.physics.BallStatus
import com.lyldz.cuha.physics.CollisionEvent
import com.lyldz.cuha.physics.CollisionSolver
import com.lyldz.cuha.physics.CueStrikeModel
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.PhysicsProfile
import com.lyldz.cuha.physics.Quat
import com.lyldz.cuha.physics.ShotParams
import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.TableSize
import com.lyldz.cuha.physics.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot

class PhysicsEngineTest {

    private val spec = TableGeometrySpec(TableSize.SEVEN_FT)
    private val r = PhysicsConstants.BALL_RADIUS

    private fun simulateFor(
        initialBalls: List<BallState>,
        shot: ShotParams,
        profile: PhysicsProfile = PhysicsProfile.SIMULATION,
        maxSeconds: Double = 6.0
    ): Pair<List<BallState>, List<CollisionEvent>> {
        val list = initialBalls.toMutableList()
        val (struck, strikeEv) = CueStrikeModel.applyStrike(list[0], shot, profile)
        list[0] = struck
        var cur: List<BallState> = list
        val allEvents = ArrayList<CollisionEvent>().apply { add(strikeEv) }
        val dt = 1.0 / 120.0
        var t = 0.0
        while (t < maxSeconds) {
            val (next, evs) = CollisionSolver.step(cur, dt, spec, profile)
            cur = next
            allEvents.addAll(evs)
            t += dt
            if (CollisionSolver.isWorldAtRest(cur)) break
        }
        return cur to allEvents
    }

    @Test
    fun stunShotStopsCueBallNearImpact() {
        val initial = listOf(
            BallState(0, Vec3(-0.10, r, 0.0)),
            BallState(1, Vec3(0.0, r, 0.0))
        )
        val shot = ShotParams(0.0, 0.03, 0.0, -0.08, 3.2)
        val (struck, _) = CueStrikeModel.applyStrike(initial[0], shot, PhysicsProfile.SIMULATION)
        var cur = listOf(struck, initial[1])
        var impacted = false
        val dt = 1.0 / 240.0
        for (step in 0..120) {
            val (next, evs) = CollisionSolver.step(cur, dt, spec, PhysicsProfile.SIMULATION)
            cur = next
            if (evs.any { it is CollisionEvent.BallBall }) {
                impacted = true
                // Çarpışmadan hemen sonra beyaz top neredeyse durmuş, hedef top hızlanmış olmalı
                assertTrue("Cue ball should nearly stop on stun, vx=${cur[0].vel.x}", cur[0].vel.x < 0.30)
                assertTrue("Object ball should launch forward, vx=${cur[1].vel.x}", cur[1].vel.x > 2.5)
                break
            }
        }
        assertTrue("Ball-ball collision must occur", impacted)
    }

    @Test
    fun drawShotPullsCueBallBackward() {
        val initial = listOf(
            BallState(0, Vec3(-0.22, r, 0.0)),
            BallState(1, Vec3(0.0, r, 0.0))
        )
        val shot = ShotParams(0.0, 0.04, 0.0, -0.60, 4.2)
        val (endBalls, _) = simulateFor(initial, shot, maxSeconds = 4.0)
        assertTrue(
            "Draw shot should pull cue ball left of start (-0.22), got x=${endBalls[0].pos.x}",
            endBalls[0].pos.x < -0.26
        )
    }

    @Test
    fun followShotContinuesForward() {
        val initial = listOf(
            BallState(0, Vec3(-0.22, r, 0.0)),
            BallState(1, Vec3(0.0, r, 0.0))
        )
        val shot = ShotParams(0.0, 0.04, 0.0, +0.62, 4.0)
        val (endBalls, _) = simulateFor(initial, shot, maxSeconds = 5.0)
        assertTrue(
            "Follow shot should carry cue ball forward past impact (0.0), got x=${endBalls[0].pos.x}",
            endBalls[0].pos.x > 0.16
        )
    }

    @Test
    fun elevatedRightEnglishSwervesRight() {
        val initial = listOf(BallState(0, Vec3(-0.60, r, 0.0)))
        val shot = ShotParams(
            azimuthRad = 0.0,
            elevationRad = 40.0 * PI / 180.0,
            tipOffsetX = +0.58,
            tipOffsetY = 0.0,
            cueSpeedMps = 3.2
        )
        // Bant sekmesinden önce saf çuha üstünde sağa (+Z) kavis yaptığını doğrula
        val (midBalls, midEvents) = simulateFor(initial, shot, maxSeconds = 0.45)
        assertFalse("Should not hit cushion yet in 0.45s", midEvents.any { it is CollisionEvent.Cushion })
        assertTrue(
            "Elevated right English must swerve toward +Z (right) on cloth, got z=${midBalls[0].pos.z}",
            midBalls[0].pos.z > 0.03
        )
    }

    @Test
    fun cushionRightVsLeftEnglishReboundsOppositely() {
        // Orta deliğe (x=0) girmemesi için yan orta bant (x=0.45) hedeflenir
        val startX = 0.45
        val start = listOf(BallState(0, Vec3(startX, r, -spec.halfW + 0.18)))
        val rightShot = ShotParams(-PI / 2.0, 0.04, +0.55, 0.0, 3.6)
        val leftShot = ShotParams(-PI / 2.0, 0.04, -0.55, 0.0, 3.6)

        val (afterRight, rightEv) = simulateFor(start, rightShot, maxSeconds = 0.22)
        val (afterLeft, leftEv) = simulateFor(start, leftShot, maxSeconds = 0.22)

        assertTrue("Right shot must hit cushion", rightEv.any { it is CollisionEvent.Cushion })
        assertTrue("Left shot must hit cushion", leftEv.any { it is CollisionEvent.Cushion })
        assertTrue(
            "Right English off top rail rebounds +X from $startX, got x=${afterRight[0].pos.x}",
            afterRight[0].pos.x > startX + 0.06
        )
        assertTrue(
            "Left English off top rail rebounds -X from $startX, got x=${afterLeft[0].pos.x}",
            afterLeft[0].pos.x < startX - 0.06
        )
        assertEquals(afterRight[0].pos.x - startX, -(afterLeft[0].pos.x - startX), 0.02)
    }

    @Test
    fun miscueTriggersBeyondLimitInSimulationAndClampsInRelaxed() {
        val cue = BallState(0, Vec3(0.0, r, 0.0))
        val extremeShot = ShotParams(0.0, 0.04, 0.85, 0.70, 4.0)
        val (_, simEv) = CueStrikeModel.applyStrike(cue, extremeShot, PhysicsProfile.SIMULATION)
        val (_, relaxedEv) = CueStrikeModel.applyStrike(cue, extremeShot, PhysicsProfile.RELAXED)

        assertTrue(simEv.isMiscue)
        assertFalse(relaxedEv.isMiscue)
    }

    @Test
    fun fifteenBallBreakHasNoTunnelingNoNaNAndStopsWithin18Seconds() {
        val rack = CollisionSolver.rackEightBall(spec, seed = 42L)
        val breakShot = ShotParams(0.002, 0.04, 0.0, 0.12, 9.0)
        val (endBalls, events) = simulateFor(rack, breakShot, maxSeconds = 18.0)

        assertTrue("World must come to rest within 18 seconds", CollisionSolver.isWorldAtRest(endBalls))
        assertTrue("Break must trigger multiple ball-ball impacts", events.count { it is CollisionEvent.BallBall } >= 8)

        val active = endBalls.filter { it.status == BallStatus.ON_TABLE }
        for (b in endBalls) {
            assertTrue("Ball ${b.id} pos must be finite", b.pos.isFinite())
            assertTrue("Ball ${b.id} vel must be finite", b.vel.isFinite())
            assertTrue("Ball ${b.id} omega must be finite", b.omega.isFinite())
        }
        for (b in active) {
            assertTrue("Active ball ${b.id} inside X bounds", b.pos.x in (-spec.halfL - 0.01)..(spec.halfL + 0.01))
            assertTrue("Active ball ${b.id} inside Z bounds", b.pos.z in (-spec.halfW - 0.01)..(spec.halfW + 0.01))
        }
        for (i in active.indices) {
            for (j in i + 1 until active.size) {
                val dist = hypot(active[i].pos.x - active[j].pos.x, active[i].pos.z - active[j].pos.z)
                assertTrue("Balls ${active[i].id} and ${active[j].id} overlap: dist=$dist", dist >= 1.98 * r)
            }
        }
    }

    @Test
    fun railClearanceMinimumElevationIncreasesNearCushion() {
        val centerBall = Vec3(0.0, r, 0.0)
        val railBall = Vec3(-spec.halfL + r + 0.01, r, 0.0)
        val minCenter = spec.minCueElevationForBall(centerBall, 0.0)
        val minRail = spec.minCueElevationForBall(railBall, 0.0)
        assertTrue("Cue near rail needs higher min elevation ($minRail > $minCenter)", minRail > minCenter + 0.05)
    }

    @Test
    fun nonFiniteCueStrikeInputsAreSanitized() {
        val cue = BallState(0, Vec3(-0.2, r, 0.0))
        val badValues = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (profile in PhysicsProfile.entries) {
            for (bad in badValues) {
                val shots = listOf(
                    ShotParams(bad, 0.04, 0.1, -0.1, 4.0),
                    ShotParams(0.4, bad, 0.1, -0.1, 4.0),
                    ShotParams(0.4, 0.04, bad, -0.1, 4.0),
                    ShotParams(0.4, 0.04, 0.1, bad, 4.0),
                    ShotParams(0.4, 0.04, 0.1, -0.1, bad)
                )
                for (shot in shots) {
                    val (struck, event) = CueStrikeModel.applyStrike(cue, shot, profile)
                    assertEquals(cue.pos, struck.pos)
                    assertTrue("vel finite for $shot", struck.vel.isFinite())
                    assertTrue("omega finite for $shot", struck.omega.isFinite())
                    assertTrue("orientation finite for $shot", struck.orientation.isFinite())
                    assertTrue("event speed finite for $shot", event.speedMps.isFinite())
                    assertTrue("event speed non-negative", event.speedMps >= 0.0)
                }
            }
        }
    }

    @Test
    fun stepSanitizesNonFiniteOrientation() {
        val other = BallState(1, Vec3(0.5, r, 0.0))
        val badQuaternions = listOf(
            Quat(Double.NaN, 0.0, 0.0, 0.0),
            Quat(1.0, Double.POSITIVE_INFINITY, 0.0, 0.0),
            Quat(1.0, 0.0, Double.NEGATIVE_INFINITY, 0.0),
            Quat(1.0, 0.0, 0.0, Double.NaN)
        )
        for (bad in badQuaternions) {
            val cue = BallState(0, Vec3(0.0, r, 0.0), orientation = bad)
            val (next, _) = CollisionSolver.step(
                listOf(cue, other),
                1.0 / 360.0,
                spec,
                PhysicsProfile.SIMULATION
            )
            val fixed = next.first { it.id == 0 }
            assertEquals("Non-finite orientation must reset to identity", Quat.IDENTITY, fixed.orientation)
            assertTrue(fixed.pos.isFinite())
            assertTrue(fixed.vel.isFinite())
            assertTrue(fixed.omega.isFinite())
        }
    }
}
