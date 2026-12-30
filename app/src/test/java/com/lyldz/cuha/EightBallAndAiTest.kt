package com.lyldz.cuha

import com.lyldz.cuha.physics.BallState
import com.lyldz.cuha.physics.BallStatus
import com.lyldz.cuha.physics.CollisionEvent
import com.lyldz.cuha.physics.CollisionSolver
import com.lyldz.cuha.physics.CueStrikeModel
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.PhysicsProfile
import com.lyldz.cuha.physics.ShotParams
import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.TableSize
import com.lyldz.cuha.physics.Vec3
import com.lyldz.cuha.rules.AiDifficulty
import com.lyldz.cuha.rules.AiOpponent
import com.lyldz.cuha.rules.BallGroup
import com.lyldz.cuha.rules.EightBallRules
import com.lyldz.cuha.rules.EightBallState
import com.lyldz.cuha.rules.PracticeManager
import com.lyldz.cuha.rules.PracticePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EightBallAndAiTest {

    private val spec = TableGeometrySpec(TableSize.SEVEN_FT)
    private val r = PhysicsConstants.BALL_RADIUS

    @Test
    fun legalBreakKeepsOpenTableAndScratchGrantsHeadStringBallInHand() {
        val before = CollisionSolver.rackEightBall(spec, 10L)
        val breakState = EightBallState(currentPlayer = 1, isBreakShot = true)

        val legalEvents = listOf(
            CollisionEvent.BallBall(0, 1, 5.0),
            CollisionEvent.Cushion(1, 3.0),
            CollisionEvent.Cushion(2, 2.5),
            CollisionEvent.Cushion(3, 2.0),
            CollisionEvent.Cushion(9, 2.2),
            CollisionEvent.Pocketed(4, 2, 1.5)
        )
        val afterLegal = before.map { if (it.id == 4) it.copy(status = BallStatus.POCKETED) else it }
        val legalRes = EightBallRules.evaluateTurn(breakState, before, afterLegal, legalEvents, spec, true, false)

        assertFalse(legalRes.wasFoul)
        assertEquals(BallGroup.OPEN, legalRes.nextState.player1Group)
        assertEquals(1, legalRes.nextState.currentPlayer)

        val scratchEvents = legalEvents + CollisionEvent.Pocketed(0, 0, 2.0)
        val afterScratch = afterLegal.map { if (it.id == 0) it.copy(status = BallStatus.POCKETED) else it }
        val scratchRes = EightBallRules.evaluateTurn(breakState, before, afterScratch, scratchEvents, spec, true, false)

        assertTrue(scratchRes.wasFoul)
        assertTrue(scratchRes.nextState.ballInHand)
        assertTrue(scratchRes.nextState.ballInHandBehindHeadString)
        assertEquals(2, scratchRes.nextState.currentPlayer)
    }

    @Test
    fun pocketingSolidAssignsGroupsAndWrongHitTriggersFoul() {
        val before = CollisionSolver.rackEightBall(spec, 12L)
        val openState = EightBallState(currentPlayer = 1, isBreakShot = false)

        val events = listOf(
            CollisionEvent.BallBall(0, 3, 2.5),
            CollisionEvent.Pocketed(3, 1, 1.2)
        )
        val after = before.map { if (it.id == 3) it.copy(status = BallStatus.POCKETED) else it }
        val assigned = EightBallRules.evaluateTurn(openState, before, after, events, spec, true, false)

        assertFalse(assigned.wasFoul)
        assertEquals(BallGroup.SOLIDS, assigned.nextState.player1Group)
        assertEquals(BallGroup.STRIPES, assigned.nextState.player2Group)
        assertEquals(1, assigned.nextState.currentPlayer)

        // Şimdi Oyuncu 1 yanlışlıkla çizgili (11) topa ilk teması yaparsa faul olur
        val wrongEvents = listOf(
            CollisionEvent.BallBall(0, 11, 2.0),
            CollisionEvent.Cushion(11, 1.0)
        )
        val foulEval = EightBallRules.evaluateTurn(assigned.nextState, after, after, wrongEvents, spec, true, false)
        assertTrue(foulEval.wasFoul)
        assertTrue(foulEval.nextState.ballInHand)
        assertFalse(foulEval.nextState.ballInHandBehindHeadString)
        assertEquals(2, foulEval.nextState.currentPlayer)
    }

    @Test
    fun eightBallWinAndWrongPocketLoss() {
        val clearedSolids = listOf(
            BallState(0, Vec3(0.0, r, 0.0)),
            BallState(8, Vec3(0.4, r, 0.0)),
            BallState(10, Vec3(-0.3, r, 0.2))
        )
        val onEightState = EightBallState(
            currentPlayer = 1,
            player1Group = BallGroup.SOLIDS,
            player2Group = BallGroup.STRIPES,
            isBreakShot = false,
            calledPocketIndex = 2,
            needsPocketCall = true
        )
        val winEvents = listOf(
            CollisionEvent.BallBall(0, 8, 3.0),
            CollisionEvent.Pocketed(8, 2, 2.2)
        )
        val afterWin = clearedSolids.map { if (it.id == 8) it.copy(status = BallStatus.POCKETED) else it }
        val winRes = EightBallRules.evaluateTurn(onEightState, clearedSolids, afterWin, winEvents, spec, true, false)
        assertEquals(1, winRes.nextState.winner)

        val wrongEvents = listOf(
            CollisionEvent.BallBall(0, 8, 3.0),
            CollisionEvent.Pocketed(8, 3, 2.2)
        )
        val lossRes = EightBallRules.evaluateTurn(onEightState, clearedSolids, afterWin, wrongEvents, spec, true, false)
        assertEquals(2, lossRes.nextState.winner)
    }

    @Test
    fun practiceUndoAndDeterministicReplayMatchExactly() {
        val manager = PracticeManager()
        val (balls0, shot) = manager.buildPreset(PracticePreset.DRAW_TEST, spec)
        manager.recordShot(balls0, shot)

        fun runSim(start: List<BallState>): List<BallState> {
            val list = start.toMutableList()
            list[0] = CueStrikeModel.applyStrike(list[0], shot, PhysicsProfile.SIMULATION).first
            var cur: List<BallState> = list
            for (i in 0 until 360) {
                cur = CollisionSolver.step(cur, 1.0 / 120.0, spec, PhysicsProfile.SIMULATION).first
                if (CollisionSolver.isWorldAtRest(cur)) break
            }
            return cur
        }

        val firstRun = runSim(balls0)
        val (replaySnap, _) = manager.getLastReplay()!!
        val replayRun = runSim(replaySnap.balls)

        assertEquals(firstRun.size, replayRun.size)
        for (i in firstRun.indices) {
            assertEquals(firstRun[i].pos.x, replayRun[i].pos.x, 1e-9)
            assertEquals(firstRun[i].pos.z, replayRun[i].pos.z, 1e-9)
        }

        val undone = manager.undo()
        assertNotNull(undone)
        assertEquals(balls0[0].pos.x, undone!![0].pos.x, 1e-9)
    }

    @Test
    fun aiOpponentProducesValidFiniteShotsQuickly() {
        val rack = CollisionSolver.rackEightBall(spec, 99L)
        val state = EightBallState(currentPlayer = 2, isBreakShot = false, player1Group = BallGroup.SOLIDS, player2Group = BallGroup.STRIPES)
        for (diff in AiDifficulty.entries) {
            val t0 = System.nanoTime()
            val decision = AiOpponent.chooseShot(rack, state, spec, diff, Random(7))
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            assertTrue("AI took too long: $elapsedMs ms", elapsedMs < 250.0)
            assertTrue(decision.shot.azimuthRad.isFinite())
            assertTrue(decision.shot.cueSpeedMps in PhysicsConstants.MIN_CUE_SPEED..PhysicsConstants.MAX_CUE_SPEED)
        }
    }

    @Test
    fun validBallPositionRejectsPocketDropZonesAndNonFiniteCoordinates() {
        val balls = listOf(
            BallState(0, Vec3(-0.3, r, 0.0)),
            BallState(1, Vec3(0.3, r, 0.1))
        )
        for (size in TableSize.entries) {
            val table = TableGeometrySpec(size)
            for (p in table.pockets.filter { it.isCorner }) {
                val signX = if (p.x < 0) -1.0 else 1.0
                val signZ = if (p.z < 0) -1.0 else 1.0
                val corner = Vec3(
                    signX * (table.halfL - r - 0.002),
                    r,
                    signZ * (table.halfW - r - 0.002)
                )
                assertFalse(
                    "Corner pocket ${p.index} drop zone must be rejected for $size",
                    EightBallRules.isValidBallPosition(corner, balls, 0, table, behindHeadString = false)
                )
            }
            assertTrue(EightBallRules.isValidBallPosition(Vec3(0.0, r, 0.0), balls, 0, table, false))
            for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                assertFalse(EightBallRules.isValidBallPosition(Vec3(bad, r, 0.0), balls, 0, table, false))
                assertFalse(EightBallRules.isValidBallPosition(Vec3(0.0, r, bad), balls, 0, table, false))
            }
        }
    }

    @Test
    fun breakScratchRespotStaysBehindHeadStringWhenHeadSpotOccupied() {
        for (size in TableSize.entries) {
            val table = TableGeometrySpec(size)
            val before = listOf(
                BallState(0, Vec3(table.headStringX, r, 0.0)),
                BallState(1, Vec3(table.footSpotX, r, 0.0)),
                BallState(2, Vec3(-0.1, r, 0.1)),
                BallState(8, Vec3(0.5, r, 0.2))
            )
            val after = before.map { b ->
                when (b.id) {
                    0 -> b.copy(status = BallStatus.POCKETED, pocketIndex = 0)
                    2 -> b.copy(pos = Vec3(table.headStringX, r, 0.0))
                    else -> b
                }
            }
            val events = listOf(
                CollisionEvent.BallBall(0, 1, 5.0),
                CollisionEvent.Cushion(1, 2.0),
                CollisionEvent.Cushion(2, 2.0),
                CollisionEvent.Cushion(8, 2.0),
                CollisionEvent.Cushion(1, 1.0),
                CollisionEvent.Pocketed(0, 0, 2.0)
            )
            val res = EightBallRules.evaluateTurn(
                EightBallState(currentPlayer = 1, isBreakShot = true),
                before,
                after,
                events,
                table,
                callPocketEnabled = true,
                isAiMatch = false
            )
            val cue = res.updatedBalls.first { it.id == 0 }
            assertEquals(BallStatus.ON_TABLE, cue.status)
            assertTrue(res.nextState.ballInHandBehindHeadString)
            assertTrue(
                "Respot cue must stay behind head string for $size: cue.x=${cue.pos.x}, head=${table.headStringX}",
                cue.pos.x <= table.headStringX + 1e-9
            )
            assertTrue(
                EightBallRules.isValidBallPosition(cue.pos, res.updatedBalls, 0, table, behindHeadString = true)
            )
        }
    }
}
