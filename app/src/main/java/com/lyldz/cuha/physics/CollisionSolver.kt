package com.lyldz.cuha.physics

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

object CollisionSolver {

    fun step(
        balls: List<BallState>,
        dt: Double,
        spec: TableGeometrySpec,
        profile: PhysicsProfile
    ): Pair<List<BallState>, List<CollisionEvent>> {
        if (dt <= 0.0) return balls to emptyList()

        val work = balls.toMutableList()
        val events = ArrayList<CollisionEvent>()

        val maxSpeed = work.maxOfOrNull { if (it.isActiveOnTable) it.vel.len() else 0.0 } ?: 0.0
        val maxSafeDt = if (maxSpeed > 0.1) (0.22 * PhysicsConstants.BALL_RADIUS) / maxSpeed else PhysicsConstants.SUBSTEP_DT
        val targetStepDt = min(PhysicsConstants.SUBSTEP_DT, max(1.0 / 2400.0, maxSafeDt))
        val subSteps = ceil(dt / targetStepDt).toInt().coerceIn(1, 48)
        val subDt = dt / subSteps

        for (stepIdx in 0 until subSteps) {
            for (i in work.indices) {
                work[i] = ClothIntegrator.stepBall(work[i], subDt, spec)
            }

            // Delik düşüş kontrolü
            for (i in work.indices) {
                val b = work[i]
                if (!b.isActiveOnTable) continue
                val pocket = findCapturingPocket(b, spec)
                if (pocket != null) {
                    val impact = b.vel.len()
                    work[i] = b.copy(
                        status = BallStatus.FALLING,
                        pocketIndex = pocket.index,
                        vel = Vec3(b.vel.x * 0.45, -0.35, b.vel.z * 0.45)
                    )
                    events.add(CollisionEvent.Pocketed(b.id, pocket.index, impact))
                }
            }

            // Top-top çarpışmaları (15 toplu üçgende zincirleme aktarım için 4 geçit)
            for (pass in 0 until 4) {
                resolveBallBallCollisions(work, profile, events, emitEvents = (pass == 0))
            }

            // Bant ve delik çenesi (jaw) çarpışmaları
            resolveRailAndJawCollisions(work, spec, events)

            // Güvenlik sınırı: taşma koruması
            clampRunawayBalls(work, spec, events)
        }

        return work to events
    }

    private fun findCapturingPocket(ball: BallState, spec: TableGeometrySpec): PocketSpec? {
        for (p in spec.pockets) {
            val dx = ball.pos.x - p.x
            val dz = ball.pos.z - p.z
            if (dx * dx + dz * dz <= p.dropRadius * p.dropRadius) {
                return p
            }
        }
        return null
    }

    private fun resolveBallBallCollisions(
        work: MutableList<BallState>,
        profile: PhysicsProfile,
        events: MutableList<CollisionEvent>,
        emitEvents: Boolean
    ) {
        val r = PhysicsConstants.BALL_RADIUS
        val minDist = 2.0 * r
        val minDistSq = minDist * minDist
        val muBB = if (profile == PhysicsProfile.SIMULATION) {
            PhysicsConstants.MU_BALL_BALL_SIM
        } else {
            PhysicsConstants.MU_BALL_BALL_RELAXED
        }
        val m = PhysicsConstants.BALL_MASS
        val invI = 1.0 / PhysicsConstants.BALL_INERTIA

        for (i in 0 until work.size) {
            var a = work[i]
            if (!a.isActiveOnTable) continue
            for (j in i + 1 until work.size) {
                val b = work[j]
                if (!b.isActiveOnTable) continue

                val dx = b.pos.x - a.pos.x
                val dz = b.pos.z - a.pos.z
                val distSq = dx * dx + dz * dz
                if (distSq >= minDistSq) continue

                val dist = sqrt(distSq)
                val nx: Double
                val nz: Double
                if (dist > 1e-9) {
                    nx = dx / dist
                    nz = dz / dist
                } else {
                    nx = 1.0
                    nz = 0.0
                }

                // Konum ayırma (yapışma/iç içe geçme önlemi)
                val overlap = minDist - dist
                val sep = 0.505 * overlap
                var ax = a.pos.x - nx * sep
                var az = a.pos.z - nz * sep
                var bx = b.pos.x + nx * sep
                var bz = b.pos.z + nz * sep

                val rvx = b.vel.x - a.vel.x
                val rvz = b.vel.z - a.vel.z
                val velAlongNormal = rvx * nx + rvz * nz

                var va = a.vel
                var vb = b.vel
                var wa = a.omega
                var wb = b.omega

                if (velAlongNormal < 0.0) {
                    val impact = -velAlongNormal
                    val jn = -(1.0 + PhysicsConstants.E_BALL_BALL) * velAlongNormal * 0.5 * m
                    val dvN = jn / m
                    va = Vec3(va.x - dvN * nx, 0.0, va.z - dvN * nz)
                    vb = Vec3(vb.x + dvN * nx, 0.0, vb.z + dvN * nz)

                    // Temas yüzeyi sürtünmesi (Cut & Spin Throw)
                    val nVec = Vec3(nx, 0.0, nz)
                    val rA = nVec * r
                    val rB = -nVec * r
                    val vContactA = va + wa.cross(rA)
                    val vContactB = vb + wb.cross(rB)
                    val vRel = vContactB - vContactA
                    val vRelN = vRel.dot(nVec)
                    val vTang = vRel - nVec * vRelN
                    val tangSpeed = vTang.len()

                    if (tangSpeed > 1e-6 && muBB > 0.0) {
                        val tDir = vTang / tangSpeed
                        // Küre temas noktası efektif kütlesi: 2*(1/m + r^2/I) = 7/m
                        val jtMax = muBB * jn
                        val jt = min(jtMax, tangSpeed * m / 7.0)
                        val jVec = tDir * jt
                        va = Vec3(va.x + jVec.x / m, 0.0, va.z + jVec.z / m)
                        vb = Vec3(vb.x - jVec.x / m, 0.0, vb.z - jVec.z / m)
                        wa = wa + rA.cross(jVec) * invI
                        wb = wb - rB.cross(jVec) * invI
                    }

                    if (emitEvents && impact > 0.015) {
                        events.add(CollisionEvent.BallBall(a.id, b.id, impact))
                    }
                }

                a = a.copy(pos = Vec3(ax, r, az), vel = va, omega = wa)
                work[i] = a
                work[j] = b.copy(pos = Vec3(bx, r, bz), vel = vb, omega = wb)
            }
        }
    }

    private fun resolveRailAndJawCollisions(
        work: MutableList<BallState>,
        spec: TableGeometrySpec,
        events: MutableList<CollisionEvent>
    ) {
        val r = PhysicsConstants.BALL_RADIUS
        for (i in work.indices) {
            var b = work[i]
            if (!b.isActiveOnTable) continue

            // Önce düz bant ve boğaz duvarları
            for (seg in spec.segments) {
                val abx = seg.bx - seg.ax
                val abz = seg.bz - seg.az
                val abLenSq = abx * abx + abz * abz
                if (abLenSq < 1e-12) continue

                val t = (((b.pos.x - seg.ax) * abx + (b.pos.z - seg.az) * abz) / abLenSq).coerceIn(0.0, 1.0)
                val cx = seg.ax + t * abx
                val cz = seg.az + t * abz

                val dx = b.pos.x - cx
                val dz = b.pos.z - cz
                val distSq = dx * dx + dz * dz
                if (distSq >= r * r) continue

                // Düz segment iç kısmındayken dışarıdan yaklaşımı düzelt
                val dist = sqrt(distSq)
                val nx: Double
                val nz: Double
                if (t in 1e-4..0.9999) {
                    val side = dx * seg.nx + dz * seg.nz
                    if (side < -r * 0.5) continue
                    nx = seg.nx
                    nz = seg.nz
                } else if (dist > 1e-9) {
                    nx = dx / dist
                    nz = dz / dist
                } else {
                    nx = seg.nx
                    nz = seg.nz
                }

                val penetration = r - dist
                val newPos = Vec3(b.pos.x + nx * penetration, r, b.pos.z + nz * penetration)
                val vn = b.vel.x * nx + b.vel.z * nz
                b = if (vn < 0.0) {
                    val impact = -vn
                    val bounced = applyCushionImpulse(b, newPos, nx, nz, isJaw = seg.isJawThroat)
                    if (impact > 0.02) {
                        events.add(CollisionEvent.Cushion(b.id, impact))
                    }
                    bounced
                } else {
                    b.copy(pos = newPos)
                }
            }

            // 12 silindirik delik çenesi (jaw)
            for (jaw in spec.jaws) {
                val dx = b.pos.x - jaw.x
                val dz = b.pos.z - jaw.z
                val minD = r + jaw.radius
                val distSq = dx * dx + dz * dz
                if (distSq >= minD * minD) continue

                val dist = sqrt(distSq)
                val nx = if (dist > 1e-9) dx / dist else 1.0
                val nz = if (dist > 1e-9) dz / dist else 0.0
                val penetration = minD - dist
                val newPos = Vec3(b.pos.x + nx * penetration, r, b.pos.z + nz * penetration)
                val vn = b.vel.x * nx + b.vel.z * nz
                b = if (vn < 0.0) {
                    val impact = -vn
                    val bounced = applyCushionImpulse(b, newPos, nx, nz, isJaw = true)
                    if (impact > 0.02) {
                        events.add(CollisionEvent.Jaw(b.id, impact))
                    }
                    bounced
                } else {
                    b.copy(pos = newPos)
                }
            }

            work[i] = b
        }
    }

    /**
     * Bant / çene sekmesinde normal elastikiyet + falsoya duyarlı teğetsel sürtünme uygular.
     * Sağ falso (ωy > 0) +X duvarına dik vurduğunda (normal = -1,0,0), temas noktası (+R,0,0):
     * ω × r_c = (0, ωy, 0) × (R, 0, 0) = (0, 0, -R*ωy) -> bant tepkisi topu +Z (SAĞA) iter!
     */
    private fun applyCushionImpulse(
        ball: BallState,
        newPos: Vec3,
        nx: Double,
        nz: Double,
        isJaw: Boolean
    ): BallState {
        val r = PhysicsConstants.BALL_RADIUS
        val m = PhysicsConstants.BALL_MASS
        val invI = 1.0 / PhysicsConstants.BALL_INERTIA
        val vn = ball.vel.x * nx + ball.vel.z * nz
        val impact = -vn

        val e = if (isJaw) {
            0.74
        } else {
            (PhysicsConstants.E_CUSHION_BASE - 0.008 * min(impact, 6.0)).coerceIn(0.74, 0.86)
        }
        val jn = (1.0 + e) * impact * m

        // Normal yönünde hız yenilemesi
        var vx = ball.vel.x + (1.0 + e) * impact * nx
        var vz = ball.vel.z + (1.0 + e) * impact * nz

        // Bant temas yüksekliği (y = CUSHION_HEIGHT - R) ve temas vektörü (-R*nx, +hOffset, -R*nz)
        val hOffset = PhysicsConstants.CUSHION_HEIGHT - r
        val rContact = Vec3(-nx * r, hOffset, -nz * r)
        val vContact = ball.vel + ball.omega.cross(rContact)
        // Yatay teğet bileşen
        val vcN = vContact.x * nx + vContact.z * nz
        val vtX = vContact.x - vcN * nx
        val vtZ = vContact.z - vcN * nz
        val vtSpeed = sqrt(vtX * vtX + vtZ * vtZ)

        var omega = ball.omega
        if (vtSpeed > 1e-6) {
            val tx = vtX / vtSpeed
            val tz = vtZ / vtSpeed
            val jtMax = PhysicsConstants.MU_CUSHION * jn
            val jt = min(jtMax, vtSpeed * m / 3.5)
            val jTang = Vec3(-tx * jt, 0.0, -tz * jt)
            vx += jTang.x / m
            vz += jTang.z / m
            omega = omega + rContact.cross(jTang) * invI
        }

        // Bant çarpmasında aşırı dikey sekmeyi sıfırda tut (2D+spin masa düzlemi)
        return ball.copy(
            pos = newPos,
            vel = Vec3(vx, 0.0, vz),
            omega = omega
        )
    }

    private fun clampRunawayBalls(
        work: MutableList<BallState>,
        spec: TableGeometrySpec,
        events: MutableList<CollisionEvent>
    ) {
        val r = PhysicsConstants.BALL_RADIUS
        val maxBoundX = spec.halfL + 0.08
        val maxBoundZ = spec.halfW + 0.08
        for (i in work.indices) {
            val b = work[i]
            if (!b.isActiveOnTable) continue
            if (!b.pos.isFinite() || !b.vel.isFinite() || !b.omega.isFinite() || !b.orientation.isFinite()) {
                work[i] = b.copy(
                    pos = Vec3(0.0, r, 0.0),
                    vel = Vec3.ZERO,
                    omega = Vec3.ZERO,
                    orientation = Quat.IDENTITY
                )
                continue
            }
            if (abs(b.pos.x) > maxBoundX || abs(b.pos.z) > maxBoundZ) {
                var nearest = spec.pockets[0]
                var bestD = Double.MAX_VALUE
                for (p in spec.pockets) {
                    val d = (b.pos.x - p.x) * (b.pos.x - p.x) + (b.pos.z - p.z) * (b.pos.z - p.z)
                    if (d < bestD) {
                        bestD = d
                        nearest = p
                    }
                }
                if (bestD < 0.14 * 0.14) {
                    work[i] = b.copy(
                        status = BallStatus.FALLING,
                        pocketIndex = nearest.index,
                        pos = Vec3(nearest.x, r * 0.8, nearest.z),
                        vel = Vec3(0.0, -0.4, 0.0)
                    )
                    events.add(CollisionEvent.Pocketed(b.id, nearest.index, b.vel.len()))
                } else {
                    val cx = b.pos.x.coerceIn(-spec.halfL + r, spec.halfL - r)
                    val cz = b.pos.z.coerceIn(-spec.halfW + r, spec.halfW - r)
                    work[i] = b.copy(pos = Vec3(cx, r, cz), vel = Vec3(-b.vel.x * 0.5, 0.0, -b.vel.z * 0.5))
                }
            }
        }
    }

    fun isWorldAtRest(balls: List<BallState>): Boolean {
        for (b in balls) {
            if (b.status == BallStatus.FALLING) return false
            if (b.status == BallStatus.ON_TABLE && (b.vel.lenSq() > 0.0 || b.omega.lenSq() > 0.0)) {
                return false
            }
        }
        return true
    }

    fun rackEightBall(spec: TableGeometrySpec, seed: Long = 42L): List<BallState> {
        val rng = Random(seed)
        val r = PhysicsConstants.BALL_RADIUS
        val spacing = 2.0 * r + PhysicsConstants.RACK_MICRO_GAP
        val rowDx = spacing * sqrt(3.0) * 0.5

        val solids = (1..7).toMutableList().apply { shuffle(rng) }
        val stripes = (9..15).toMutableList().apply { shuffle(rng) }

        val cornerLeftSolid = rng.nextBoolean()
        val rearCornerA = if (cornerLeftSolid) solids.removeAt(0) else stripes.removeAt(0)
        val rearCornerB = if (cornerLeftSolid) stripes.removeAt(0) else solids.removeAt(0)

        val remaining = (solids + stripes).toMutableList().apply { shuffle(rng) }
        val slotIds = IntArray(15)
        var remIdx = 0
        for (idx in 0 until 15) {
            slotIds[idx] = when (idx) {
                4 -> 8            // 3. sıra ortası: 8-Top
                10 -> rearCornerA // 5. sıra sol köşe
                14 -> rearCornerB // 5. sıra sağ köşe
                else -> remaining[remIdx++]
            }
        }

        val result = ArrayList<BallState>(16)
        result.add(
            BallState(
                id = 0,
                pos = Vec3(spec.headStringX, r, 0.0)
            )
        )

        var k = 0
        for (row in 0 until 5) {
            val x = spec.footSpotX + row * rowDx
            val zStart = -0.5 * row * spacing
            for (col in 0..row) {
                val z = zStart + col * spacing
                result.add(
                    BallState(
                        id = slotIds[k++],
                        pos = Vec3(x, r, z)
                    )
                )
            }
        }
        return result
    }
}
