package com.lyldz.cuha.rules

import com.lyldz.cuha.physics.BallState
import com.lyldz.cuha.physics.BallStatus
import com.lyldz.cuha.physics.CollisionEvent
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.Vec3
import kotlin.math.min
import kotlin.math.sqrt

data class EightBallState(
    val currentPlayer: Int = 1,
    val player1Group: BallGroup = BallGroup.OPEN,
    val player2Group: BallGroup = BallGroup.OPEN,
    val isBreakShot: Boolean = true,
    val ballInHand: Boolean = false,
    val ballInHandBehindHeadString: Boolean = false,
    val calledPocketIndex: Int = -1,
    val needsPocketCall: Boolean = false,
    val winner: Int = 0, // 0 = devam ediyor, 1 veya 2 = kazanan
    val statusMessage: String = "Açılış vuruşu — Oyuncu 1"
) {
    fun currentGroup(): BallGroup = if (currentPlayer == 1) player1Group else player2Group
}

data class TurnEvaluation(
    val nextState: EightBallState,
    val updatedBalls: List<BallState>,
    val wasFoul: Boolean
)

object EightBallRules {

    fun isPlayerOnEightBall(balls: List<BallState>, group: BallGroup): Boolean {
        if (group == BallGroup.OPEN) return false
        return balls.none { b ->
            b.status != BallStatus.POCKETED &&
                ((group == BallGroup.SOLIDS && b.isSolid) ||
                    (group == BallGroup.STRIPES && b.isStripe))
        }
    }

    fun legalTargetIds(balls: List<BallState>, group: BallGroup): Set<Int> {
        if (isPlayerOnEightBall(balls, group)) return setOf(8)
        return when (group) {
            BallGroup.OPEN -> balls.filter { it.status != BallStatus.POCKETED && !it.isCueBall && !it.isEightBall }
                .map { it.id }.toSet()
            BallGroup.SOLIDS -> balls.filter { it.status != BallStatus.POCKETED && it.isSolid }.map { it.id }.toSet()
            BallGroup.STRIPES -> balls.filter { it.status != BallStatus.POCKETED && it.isStripe }.map { it.id }.toSet()
        }
    }

    fun evaluateTurn(
        state: EightBallState,
        beforeBalls: List<BallState>,
        afterBalls: List<BallState>,
        events: List<CollisionEvent>,
        spec: TableGeometrySpec,
        callPocketEnabled: Boolean,
        isAiMatch: Boolean
    ): TurnEvaluation {
        val shooter = state.currentPlayer
        val other = if (shooter == 1) 2 else 1
        val shooterLabel = playerLabel(shooter, isAiMatch)
        val otherLabel = playerLabel(other, isAiMatch)

        val shooterGroup = state.currentGroup()
        val wasOnEight = isPlayerOnEightBall(beforeBalls, shooterGroup)

        // İlk beyaz top teması & temas sonrası bant kontrolü
        var firstContactId: Int? = null
        var firstCueContactEventIdx = -1
        events.forEachIndexed { idx, ev ->
            if (firstContactId == null && ev is CollisionEvent.BallBall) {
                if (ev.ballA == 0) {
                    firstContactId = ev.ballB
                    firstCueContactEventIdx = idx
                } else if (ev.ballB == 0) {
                    firstContactId = ev.ballA
                    firstCueContactEventIdx = idx
                }
            }
        }

        val pocketEvents = events.filterIsInstance<CollisionEvent.Pocketed>()
        val scratch = pocketEvents.any { it.ballId == 0 } ||
            afterBalls.firstOrNull { it.isCueBall }?.status == BallStatus.POCKETED

        val pocketedObjects = pocketEvents.filter { it.ballId != 0 }
        val pocketedEightEvent = pocketedObjects.firstOrNull { it.ballId == 8 }
        val pocketedEight = pocketedEightEvent != null ||
            (beforeBalls.firstOrNull { it.isEightBall }?.status != BallStatus.POCKETED &&
                afterBalls.firstOrNull { it.isEightBall }?.status == BallStatus.POCKETED)

        val ballsAfterRespawn = afterBalls.toMutableList()

        // AÇILIŞ VURUŞU KURALLARI
        if (state.isBreakShot) {
            val railBalls = HashSet<Int>()
            for (ev in events) {
                when (ev) {
                    is CollisionEvent.Cushion -> if (ev.ballId != 0) railBalls.add(ev.ballId)
                    is CollisionEvent.Jaw -> if (ev.ballId != 0) railBalls.add(ev.ballId)
                    else -> Unit
                }
            }
            val legalBreakCount = pocketedObjects.isNotEmpty() || railBalls.size >= 4

            if (pocketedEight && scratch) {
                return TurnEvaluation(
                    nextState = state.copy(
                        winner = other,
                        isBreakShot = false,
                        statusMessage = "Açılışta faul + 8-Top düştü! Kazanan: $otherLabel"
                    ),
                    updatedBalls = ballsAfterRespawn,
                    wasFoul = true
                )
            }

            if (pocketedEight && !scratch) {
                // Yasal açılışta 8-Top düştü: foot spot üzerine geri koy
                respotBall(ballsAfterRespawn, 8, spec.footSpotX, 0.0, spec)
            }

            if (scratch) {
                respotCueBall(ballsAfterRespawn, spec, behindHeadString = true)
                return TurnEvaluation(
                    nextState = state.copy(
                        currentPlayer = other,
                        isBreakShot = false,
                        ballInHand = true,
                        ballInHandBehindHeadString = true,
                        calledPocketIndex = -1,
                        needsPocketCall = false,
                        statusMessage = "Faul (Açılışta beyaz top düştü) — $otherLabel başlangıç alanından yerleştirir"
                    ),
                    updatedBalls = ballsAfterRespawn,
                    wasFoul = true
                )
            }

            if (!legalBreakCount || firstContactId == null) {
                return TurnEvaluation(
                    nextState = state.copy(
                        currentPlayer = other,
                        isBreakShot = false,
                        ballInHand = true,
                        ballInHandBehindHeadString = true,
                        calledPocketIndex = -1,
                        needsPocketCall = false,
                        statusMessage = "Yetersiz açılış — $otherLabel eldeki topla başlar"
                    ),
                    updatedBalls = ballsAfterRespawn,
                    wasFoul = true
                )
            }

            val nonEightPocketed = pocketedObjects.any { it.ballId != 8 }
            val nextPlayer = if (nonEightPocketed) shooter else other
            val nextLabel = playerLabel(nextPlayer, isAiMatch)
            return TurnEvaluation(
                nextState = state.copy(
                    currentPlayer = nextPlayer,
                    isBreakShot = false,
                    ballInHand = false,
                    ballInHandBehindHeadString = false,
                    calledPocketIndex = -1,
                    needsPocketCall = false,
                    statusMessage = if (nonEightPocketed) {
                        "Açılış başarılı! Sıra $shooterLabel (Açık Masa)"
                    } else {
                        "Açılış tamam — Sıra $nextLabel (Açık Masa)"
                    }
                ),
                updatedBalls = ballsAfterRespawn,
                wasFoul = false
            )
        }

        // NORMAL TUR KURALLARI
        var foulReason: String? = null
        if (scratch) {
            foulReason = "Beyaz top deliğe düştü"
        } else if (firstContactId == null) {
            foulReason = "Hiçbir topa temas edilmedi"
        } else {
            val hitId = firstContactId!!
            val validFirstHit = when {
                wasOnEight -> hitId == 8
                shooterGroup == BallGroup.OPEN -> hitId != 8
                shooterGroup == BallGroup.SOLIDS -> hitId in 1..7
                else -> hitId in 9..15
            }
            if (!validFirstHit) {
                foulReason = "İlk temas hatalı topla yapıldı"
            } else if (pocketedObjects.isEmpty()) {
                val railAfterContact = events.drop(firstCueContactEventIdx + 1).any {
                    it is CollisionEvent.Cushion || it is CollisionEvent.Jaw
                }
                if (!railAfterContact) {
                    foulReason = "Temas sonrası bant vuruşu olmadı"
                }
            }
        }

        // 8-Top düşüş kontrolü
        if (pocketedEight) {
            val eightPocket = pocketedEightEvent?.pocketIndex ?: -1
            val wrongPocket = callPocketEnabled &&
                (state.calledPocketIndex < 0 || eightPocket != state.calledPocketIndex)
            val loss = !wasOnEight || foulReason != null || wrongPocket
            return if (loss) {
                val reason = when {
                    !wasOnEight -> "8-Top erken düştü"
                    foulReason != null -> "8-Top düşerken faul ($foulReason)"
                    else -> "8-Top seçilen deliğe girmedi"
                }
                TurnEvaluation(
                    nextState = state.copy(
                        winner = other,
                        ballInHand = false,
                        calledPocketIndex = -1,
                        needsPocketCall = false,
                        statusMessage = "$reason! Kazanan: $otherLabel"
                    ),
                    updatedBalls = ballsAfterRespawn,
                    wasFoul = true
                )
            } else {
                TurnEvaluation(
                    nextState = state.copy(
                        winner = shooter,
                        ballInHand = false,
                        calledPocketIndex = -1,
                        needsPocketCall = false,
                        statusMessage = "Tebrikler! Kazanan: $shooterLabel"
                    ),
                    updatedBalls = ballsAfterRespawn,
                    wasFoul = false
                )
            }
        }

        // Faul varsa: sıra karşıya geçer ve tam masa eldeki top verilir
        if (foulReason != null) {
            if (scratch) {
                respotCueBall(ballsAfterRespawn, spec)
            }
            val nextGroup = if (other == 1) state.player1Group else state.player2Group
            val nextNeedsCall = callPocketEnabled && isPlayerOnEightBall(ballsAfterRespawn, nextGroup)
            return TurnEvaluation(
                nextState = state.copy(
                    currentPlayer = other,
                    ballInHand = true,
                    ballInHandBehindHeadString = false,
                    calledPocketIndex = -1,
                    needsPocketCall = nextNeedsCall,
                    statusMessage = "Faul ($foulReason) — $otherLabel eldeki topu yerleştirir"
                ),
                updatedBalls = ballsAfterRespawn,
                wasFoul = true
            )
        }

        // Yasal vuruş: grup ataması veya sıra kontrolü
        var p1Group = state.player1Group
        var p2Group = state.player2Group
        val nonEightEvents = pocketedObjects.filter { it.ballId != 8 }

        if (shooterGroup == BallGroup.OPEN && nonEightEvents.isNotEmpty()) {
            val firstId = nonEightEvents.first().ballId
            val assigned = if (firstId in 1..7) BallGroup.SOLIDS else BallGroup.STRIPES
            val opposing = if (assigned == BallGroup.SOLIDS) BallGroup.STRIPES else BallGroup.SOLIDS
            if (shooter == 1) {
                p1Group = assigned
                p2Group = opposing
            } else {
                p2Group = assigned
                p1Group = opposing
            }
        }

        val updatedShooterGroup = if (shooter == 1) p1Group else p2Group
        val pottedOwnBall = nonEightEvents.any { ev ->
            when (updatedShooterGroup) {
                BallGroup.SOLIDS -> ev.ballId in 1..7
                BallGroup.STRIPES -> ev.ballId in 9..15
                BallGroup.OPEN -> true
            }
        }

        val nextPlayer = if (pottedOwnBall) shooter else other
        val nextGroup = if (nextPlayer == 1) p1Group else p2Group
        val nextOnEight = isPlayerOnEightBall(ballsAfterRespawn, nextGroup)
        val nextNeedsCall = callPocketEnabled && nextOnEight
        val nextLabel = playerLabel(nextPlayer, isAiMatch)

        val groupNote = if (shooterGroup == BallGroup.OPEN && updatedShooterGroup != BallGroup.OPEN) {
            val gName = if (updatedShooterGroup == BallGroup.SOLIDS) "Düzler" else "Çizgililer"
            "$shooterLabel $gName grubunu aldı"
        } else if (nextNeedsCall) {
            "$nextLabel 8-Top için delik seçer"
        } else {
            "Sıra: $nextLabel"
        }

        return TurnEvaluation(
            nextState = state.copy(
                currentPlayer = nextPlayer,
                player1Group = p1Group,
                player2Group = p2Group,
                ballInHand = false,
                ballInHandBehindHeadString = false,
                calledPocketIndex = -1,
                needsPocketCall = nextNeedsCall,
                statusMessage = groupNote
            ),
            updatedBalls = ballsAfterRespawn,
            wasFoul = false
        )
    }

    fun isValidBallPosition(
        candidate: Vec3,
        balls: List<BallState>,
        movingBallId: Int,
        spec: TableGeometrySpec,
        behindHeadString: Boolean
    ): Boolean {
        if (!candidate.x.isFinite() || !candidate.y.isFinite() || !candidate.z.isFinite()) return false
        val r = PhysicsConstants.BALL_RADIUS
        if (candidate.x < -spec.halfL + r + 0.002 || candidate.x > spec.halfL - r - 0.002) return false
        if (candidate.z < -spec.halfW + r + 0.002 || candidate.z > spec.halfW - r - 0.002) return false
        if (behindHeadString && candidate.x > spec.headStringX) return false

        // Cep ağzı / düşüş bölgesi: top merkezi cep yakalama dairesine girmemeli
        for (p in spec.pockets) {
            val dx = candidate.x - p.x
            val dz = candidate.z - p.z
            val rejectRadius = p.dropRadius + 0.002
            if (dx * dx + dz * dz <= rejectRadius * rejectRadius) return false
        }

        val minDist = 2.0 * r + 0.001
        val minDistSq = minDist * minDist
        for (b in balls) {
            if (b.id == movingBallId || b.status != BallStatus.ON_TABLE) continue
            val dx = candidate.x - b.pos.x
            val dz = candidate.z - b.pos.z
            if (dx * dx + dz * dz < minDistSq) return false
        }
        return true
    }

    fun findFreeSpotNear(
        preferredX: Double,
        preferredZ: Double,
        balls: List<BallState>,
        movingBallId: Int,
        spec: TableGeometrySpec,
        behindHeadString: Boolean
    ): Vec3 {
        val r = PhysicsConstants.BALL_RADIUS
        val base = Vec3(preferredX, r, preferredZ)
        if (isValidBallPosition(base, balls, movingBallId, spec, behindHeadString)) return base

        val step = r * 0.85
        for (ring in 1..20) {
            for (angleIdx in 0 until 12) {
                val ang = angleIdx * (Math.PI / 6.0)
                val cand = Vec3(
                    preferredX + kotlin.math.cos(ang) * ring * step,
                    r,
                    preferredZ + kotlin.math.sin(ang) * ring * step
                )
                if (isValidBallPosition(cand, balls, movingBallId, spec, behindHeadString)) {
                    return cand
                }
            }
        }

        // Halka araması yetmezse tüm geçerli alanı (ve gerekirse mutfak bölgesini) tara;
        // fallback da sınır, cep ve behindHeadString kurallarına uymalı.
        val minX = -spec.halfL + r + 0.002
        val maxX = min(
            spec.halfL - r - 0.002,
            if (behindHeadString) spec.headStringX else spec.halfL - r - 0.002
        )
        val minZ = -spec.halfW + r + 0.002
        val maxZ = spec.halfW - r - 0.002
        if (minX <= maxX && minZ <= maxZ) {
            val nx = ((maxX - minX) / step).toInt()
            val nz = ((maxZ - minZ) / step).toInt()
            for (iz in 0..nz) {
                val z = minZ + iz * step
                for (ix in 0..nx) {
                    val x = minX + ix * step
                    val cand = Vec3(x, r, z)
                    if (isValidBallPosition(cand, balls, movingBallId, spec, behindHeadString)) {
                        return cand
                    }
                }
            }
        }
        val fallbackX = (if (behindHeadString) spec.headStringX else 0.0)
            .coerceIn(minX, maxX)
        val fallbackZ = 0.0.coerceIn(minZ, maxZ)
        return Vec3(fallbackX, r, fallbackZ)
    }

    private fun respotCueBall(
        balls: MutableList<BallState>,
        spec: TableGeometrySpec,
        behindHeadString: Boolean = false
    ) {
        respotBall(balls, 0, spec.headStringX, 0.0, spec, behindHeadString)
    }

    private fun respotBall(
        balls: MutableList<BallState>,
        ballId: Int,
        targetX: Double,
        targetZ: Double,
        spec: TableGeometrySpec,
        behindHeadString: Boolean = false
    ) {
        val idx = balls.indexOfFirst { it.id == ballId }
        if (idx < 0) return
        val spot = findFreeSpotNear(targetX, targetZ, balls, ballId, spec, behindHeadString = behindHeadString)
        balls[idx] = balls[idx].copy(
            pos = spot,
            vel = Vec3.ZERO,
            omega = Vec3.ZERO,
            status = BallStatus.ON_TABLE,
            pocketIndex = -1
        )
    }

    private fun playerLabel(player: Int, isAiMatch: Boolean): String = when {
        player == 1 -> "Oyuncu 1"
        isAiMatch -> "Yapay Zeka"
        else -> "Oyuncu 2"
    }
}
