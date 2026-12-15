package com.lyldz.cuha.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.lyldz.cuha.physics.BallStatus
import com.lyldz.cuha.physics.PhysicsConstants
import com.lyldz.cuha.physics.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class BilliardsRenderer(
    private val context: Context,
    val controller: BilliardsWorldController
) : GLSurfaceView.Renderer {

    val cameraRig = CameraRig(fovDeg = 24f)

    private lateinit var ballProg: ShaderProgram
    private lateinit var tableProg: ShaderProgram
    private lateinit var shadowProg: ShaderProgram
    private lateinit var overlayProg: ShaderProgram

    private lateinit var sphereMesh: GlMesh
    private lateinit var cueTipMesh: GlMesh
    private lateinit var cueFerruleMesh: GlMesh
    private lateinit var cueShaftMesh: GlMesh
    private lateinit var cueButtMesh: GlMesh

    private var tableMeshesGl: TableGlMeshes? = null
    private var textures: TextureBundle? = null

    // Shadow quad VAO/VBO
    private var shadowVao = 0
    private var shadowVbo = 0
    private var shadowIbo = 0

    // Dynamic overlay buffer
    private var overlayVao = 0
    private var overlayVbo = 0
    private var overlayBuffer: FloatBuffer = ByteBuffer.allocateDirect(512 * 3 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private var activeTheme = controller.settings.tableTheme
    private var activeSpec = controller.spec
    private var viewportW = 1920
    private var viewportH = 1080
    private var lastFrameNs = 0L

    private val modelMat = FloatArray(16)
    private val identityMat = FloatArray(16).apply {
        this[0] = 1f; this[5] = 1f; this[10] = 1f; this[15] = 1f
    }
    private val lampPositions = FloatArray(9)

    init {
        controller.onGeometryChanged = { newSpec ->
            activeSpec = newSpec
            if (tableMeshesGl != null) {
                rebuildTableMeshes()
                updateCamera()
            }
        }
        controller.onThemeChanged = { newTheme ->
            activeTheme = newTheme
            if (textures != null) {
                textures?.deleteAll()
                textures = ProceduralTextures.buildAll(activeTheme)
            }
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        tableMeshesGl = null
        textures = null
        GLES30.glClearColor(0.042f, 0.068f, 0.058f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)

        ballProg = ShaderProgram.fromAssets(context, "shaders/ball.vert", "shaders/ball.frag")
        tableProg = ShaderProgram.fromAssets(context, "shaders/table.vert", "shaders/table.frag")
        shadowProg = ShaderProgram.fromAssets(context, "shaders/shadow.vert", "shaders/shadow.frag")
        overlayProg = ShaderProgram.fromAssets(context, "shaders/overlay.vert", "shaders/overlay.frag")

        sphereMesh = GlMesh(MeshPrimitives.createUvSphere(rings = 24, sectors = 32))
        cueTipMesh = GlMesh(MeshPrimitives.createTaperedCylinderZ(0f, 0.008f, 0.0062f, 0.0064f))
        cueFerruleMesh = GlMesh(MeshPrimitives.createTaperedCylinderZ(0.008f, 0.028f, 0.0064f, 0.0067f))
        cueShaftMesh = GlMesh(MeshPrimitives.createTaperedCylinderZ(0.028f, 0.74f, 0.0067f, 0.0112f))
        cueButtMesh = GlMesh(MeshPrimitives.createTaperedCylinderZ(0.74f, 1.44f, 0.0112f, 0.0155f))

        initShadowQuad()
        initOverlayBuffer()

        activeTheme = controller.settings.tableTheme
        activeSpec = controller.spec
        textures = ProceduralTextures.buildAll(activeTheme)
        rebuildTableMeshes()
        lastFrameNs = SystemClock.elapsedRealtimeNanos()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        updateCamera()
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0).coerceIn(0.0, 0.05)
        lastFrameNs = nowNs

        controller.stepFrame(dt)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val tex = textures ?: return
        val tbl = tableMeshesGl ?: return

        updateLamps()

        // 1. MASA KATMANI
        drawTable(tbl, tex)

        // 2. ANALİTİK GÖLGELER (Toplar + Istaka)
        drawShadows()

        // 3. NİŞAN REHBERİ, ELDEKİ TOP HALKASI, DELİK SEÇİM HALKALARI
        drawOverlays()

        // 4. 3B TOPLAR (PBR Clearcoat + Kuaterniyon dönüşü)
        drawBalls(tex)

        // 5. 3B ISTAKA (Nişan veya animasyon sırasında)
        drawCueStick()
    }

    private fun updateCamera() {
        val leftRatio = if (controller.settings.leftHandedLayout) 0.105f else 0.095f
        val rightRatio = if (controller.settings.leftHandedLayout) 0.095f else 0.105f
        cameraRig.update(
            widthPx = viewportW,
            heightPx = viewportH,
            spec = activeSpec,
            leftWingRatio = leftRatio,
            rightWingRatio = rightRatio,
            verticalMarginRatio = 0.032f
        )
    }

    private fun updateLamps() {
        val lx = (activeSpec.halfL * 0.48).toFloat()
        lampPositions[0] = -lx; lampPositions[1] = 1.45f; lampPositions[2] = 0f
        lampPositions[3] = 0f; lampPositions[4] = 1.45f; lampPositions[5] = 0f
        lampPositions[6] = +lx; lampPositions[7] = 1.45f; lampPositions[8] = 0f
    }

    private fun drawTable(tbl: TableGlMeshes, tex: TextureBundle) {
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)

        tableProg.use()
        GLES30.glUniformMatrix4fv(tableProg.uniformLocation("uViewProj"), 1, false, cameraRig.viewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(tableProg.uniformLocation("uModel"), 1, false, identityMat, 0)
        GLES30.glUniform3fv(tableProg.uniformLocation("uCameraPos"), 1, cameraRig.cameraPos, 0)
        GLES30.glUniform3fv(tableProg.uniformLocation("uLampPositions"), 3, lampPositions, 0)

        val useTexLoc = tableProg.uniformLocation("uUseTex")
        val colLoc = tableProg.uniformLocation("uBaseColor")
        val roughLoc = tableProg.uniformLocation("uRoughness")
        val metalLoc = tableProg.uniformLocation("uMetallic")
        val samplerLoc = tableProg.uniformLocation("uSurfaceTex")

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(samplerLoc, 0)

        // Çuha
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.feltTexture)
        GLES30.glUniform1i(useTexLoc, 1)
        GLES30.glUniform3fv(colLoc, 1, activeTheme.feltRgb, 0)
        GLES30.glUniform1f(roughLoc, 0.88f)
        GLES30.glUniform1f(metalLoc, 0.0f)
        tbl.felt.draw()

        // Bantlar
        GLES30.glUniform1i(useTexLoc, 0)
        GLES30.glUniform3fv(colLoc, 1, activeTheme.cushionRgb, 0)
        GLES30.glUniform1f(roughLoc, 0.72f)
        GLES30.glUniform1f(metalLoc, 0.0f)
        tbl.cushions.draw()

        // Ahşap küpeşte
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.woodTexture)
        GLES30.glUniform1i(useTexLoc, 1)
        GLES30.glUniform3f(colLoc, 1.0f, 1.0f, 1.0f)
        GLES30.glUniform1f(roughLoc, 0.28f)
        GLES30.glUniform1f(metalLoc, 0.0f)
        tbl.woodRails.draw()

        // Metal köşe / orta çerçeveler
        GLES30.glUniform1i(useTexLoc, 0)
        GLES30.glUniform3fv(colLoc, 1, activeTheme.metalRgb, 0)
        GLES30.glUniform1f(roughLoc, 0.22f)
        GLES30.glUniform1f(metalLoc, 0.88f)
        tbl.metalCastings.draw()

        // 18 sedef elmas
        GLES30.glUniform3fv(colLoc, 1, activeTheme.diamondRgb, 0)
        GLES30.glUniform1f(roughLoc, 0.18f)
        GLES30.glUniform1f(metalLoc, 0.15f)
        tbl.diamonds.draw()

        // Delik kuyuları
        GLES30.glUniform3f(colLoc, 0.022f, 0.022f, 0.025f)
        GLES30.glUniform1f(roughLoc, 0.95f)
        GLES30.glUniform1f(metalLoc, 0.0f)
        tbl.pocketWells.draw()
    }

    private fun drawShadows() {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glBindVertexArray(shadowVao)

        shadowProg.use()
        val vpLoc = shadowProg.uniformLocation("uViewProj")
        val modelLoc = shadowProg.uniformLocation("uModel")
        val intLoc = shadowProg.uniformLocation("uIntensity")
        val rectLoc = shadowProg.uniformLocation("uIsRect")
        GLES30.glUniformMatrix4fv(vpLoc, 1, false, cameraRig.viewProjMatrix, 0)

        val r = PhysicsConstants.BALL_RADIUS.toFloat()
        GLES30.glUniform1i(rectLoc, 0)
        GLES30.glUniform1f(intLoc, 0.56f)

        for (b in controller.balls) {
            if (b.status != BallStatus.ON_TABLE) continue
            val sx = b.pos.x.toFloat() * 0.025f
            val sz = b.pos.z.toFloat() * 0.025f
            val rad = r * 1.38f
            modelMat.fill(0f)
            modelMat[0] = rad; modelMat[5] = 1f; modelMat[10] = rad; modelMat[15] = 1f
            modelMat[12] = b.pos.x.toFloat() + sx
            modelMat[13] = 0.0007f
            modelMat[14] = b.pos.z.toFloat() + sz
            GLES30.glUniformMatrix4fv(modelLoc, 1, false, modelMat, 0)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, 6, GLES30.GL_UNSIGNED_SHORT, 0)
        }

        // Istakanın çuhaya düşen dinamik gölgesi (eğim açısını net gösterir)
        if (shouldDrawCue()) {
            val cue = controller.balls.firstOrNull { it.isCueBall && it.isActiveOnTable }
            if (cue != null) {
                val az = controller.azimuthRad.toFloat()
                val elev = controller.elevationRad.toFloat()
                val backX = -cos(az)
                val backZ = -sin(az)
                val rightX = -sin(az)
                val rightZ = cos(az)
                val tipDist = r + controller.cuePullbackMeters.toFloat()
                val cueLen = 1.35f
                val midDist = tipDist + cueLen * 0.5f * cos(elev)
                // Eğim yükseldikçe gölge yana ve hafif geriye kayar
                val shadowLateral = sin(elev) * 0.14f
                val cx = cue.pos.x.toFloat() + backX * midDist + rightX * shadowLateral
                val cz = cue.pos.z.toFloat() + backZ * midDist + rightZ * shadowLateral
                val halfLen = cueLen * 0.5f * cos(elev)
                val halfWid = 0.022f + sin(elev) * 0.020f

                modelMat.fill(0f)
                modelMat[0] = backX * halfLen
                modelMat[2] = backZ * halfLen
                modelMat[5] = 1f
                modelMat[8] = rightX * halfWid
                modelMat[10] = rightZ * halfWid
                modelMat[12] = cx
                modelMat[13] = 0.0009f
                modelMat[14] = cz
                modelMat[15] = 1f

                GLES30.glUniform1i(rectLoc, 1)
                GLES30.glUniform1f(intLoc, (0.34f - elev * 0.16f).coerceIn(0.14f, 0.36f))
                GLES30.glUniformMatrix4fv(modelLoc, 1, false, modelMat, 0)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, 6, GLES30.GL_UNSIGNED_SHORT, 0)
            }
        }

        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawOverlays() {
        val cue = controller.balls.firstOrNull { it.isCueBall && it.isActiveOnTable } ?: return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        overlayProg.use()
        GLES30.glUniformMatrix4fv(overlayProg.uniformLocation("uViewProj"), 1, false, cameraRig.viewProjMatrix, 0)
        val colLoc = overlayProg.uniformLocation("uColor")
        GLES30.glLineWidth(3.2f)

        val yOverlay = 0.0022f

        // 1. Nişan rehberi
        val guide = controller.currentTrajectoryGuide()
        if (guide != null) {
            drawLineSegment(
                cue.pos.x.toFloat(), yOverlay, cue.pos.z.toFloat(),
                guide.cueLineEnd.x.toFloat(), yOverlay, guide.cueLineEnd.y.toFloat(),
                colLoc, 0.96f, 0.96f, 0.92f, 0.72f
            )
            guide.ghostCenter?.let { gc ->
                drawCircle(
                    gc.x.toFloat(), yOverlay, gc.y.toFloat(),
                    PhysicsConstants.BALL_RADIUS.toFloat(),
                    colLoc, 0.95f, 0.95f, 0.90f, 0.65f, 24
                )
                guide.objectLineEnd?.let { oe ->
                    drawLineSegment(
                        gc.x.toFloat(), yOverlay, gc.y.toFloat(),
                        oe.x.toFloat(), yOverlay, oe.y.toFloat(),
                        colLoc, 1.0f, 0.72f, 0.08f, 0.95f
                    )
                }
                guide.objectBounceEnd?.let { ob ->
                    val oe = guide.objectLineEnd
                    if (oe != null) {
                        drawLineSegment(
                            oe.x.toFloat(), yOverlay, oe.y.toFloat(),
                            ob.x.toFloat(), yOverlay, ob.y.toFloat(),
                            colLoc, 0.82f, 0.54f, 0.04f, 0.68f
                        )
                    }
                }
                guide.cueDeflectEnd?.let { ce ->
                    val mid = guide.cueDeflectBendMid
                    if (mid != null) {
                        drawLineSegment(
                            gc.x.toFloat(), yOverlay, gc.y.toFloat(),
                            mid.x.toFloat(), yOverlay, mid.y.toFloat(),
                            colLoc, 0.55f, 0.92f, 1.0f, 0.60f
                        )
                        drawLineSegment(
                            mid.x.toFloat(), yOverlay, mid.y.toFloat(),
                            ce.x.toFloat(), yOverlay, ce.y.toFloat(),
                            colLoc, 0.55f, 0.92f, 1.0f, 0.52f
                        )
                    } else {
                        drawLineSegment(
                            gc.x.toFloat(), yOverlay, gc.y.toFloat(),
                            ce.x.toFloat(), yOverlay, ce.y.toFloat(),
                            colLoc, 0.55f, 0.92f, 1.0f, 0.60f
                        )
                    }
                }
            }
        }

        // 2. Eldeki top halkası & başlangıç çizgisi
        if (controller.phase == TurnPhase.AIMING &&
            (controller.rulesState.ballInHand || controller.draggingBallId != null)
        ) {
            val targetPos = controller.dragCandidatePos ?: cue.pos
            val valid = controller.dragCandidateValid
            val ringCol = if (valid) floatArrayOf(0.28f, 0.95f, 0.58f, 0.85f) else floatArrayOf(1.0f, 0.32f, 0.32f, 0.9f)
            drawCircle(
                targetPos.x.toFloat(), yOverlay + 0.001f, targetPos.z.toFloat(),
                PhysicsConstants.BALL_RADIUS.toFloat() * 1.9f,
                colLoc, ringCol[0], ringCol[1], ringCol[2], ringCol[3], 28
            )
            if (controller.rulesState.ballInHandBehindHeadString) {
                val hx = activeSpec.headStringX.toFloat()
                val hw = activeSpec.halfW.toFloat()
                drawLineSegment(hx, yOverlay, -hw, hx, yOverlay, +hw, colLoc, 1.0f, 0.90f, 0.45f, 0.45f)
            }
        }

        // 3. 8-Top delik seçimi halkaları
        if (controller.phase == TurnPhase.AIMING && controller.rulesState.needsPocketCall) {
            for (p in activeSpec.pockets) {
                val selected = (p.index == controller.rulesState.calledPocketIndex)
                val rad = p.visualRadius.toFloat() * if (selected) 1.55f else 1.38f
                val rC = if (selected) 0.25f else 1.0f
                val gC = if (selected) 0.96f else 0.84f
                val bC = if (selected) 0.56f else 0.28f
                val aC = if (selected) 0.95f else 0.62f
                drawCircle(p.x.toFloat(), 0.044f, p.z.toFloat(), rad, colLoc, rC, gC, bC, aC, 28)
            }
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawBalls(tex: TextureBundle) {
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)

        ballProg.use()
        GLES30.glUniformMatrix4fv(ballProg.uniformLocation("uViewProj"), 1, false, cameraRig.viewProjMatrix, 0)
        GLES30.glUniform3fv(ballProg.uniformLocation("uCameraPos"), 1, cameraRig.cameraPos, 0)
        GLES30.glUniform3fv(ballProg.uniformLocation("uLampPositions"), 3, lampPositions, 0)
        GLES30.glUniform3fv(ballProg.uniformLocation("uFeltBounceColor"), 1, activeTheme.feltRgb, 0)

        val modelLoc = ballProg.uniformLocation("uModel")
        val alphaLoc = ballProg.uniformLocation("uAlpha")
        val texLoc = ballProg.uniformLocation("uBallTex")
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(texLoc, 0)

        val r = PhysicsConstants.BALL_RADIUS.toFloat()
        for (b in controller.balls) {
            if (b.status == BallStatus.POCKETED) continue
            val alpha = if (b.status == BallStatus.FALLING) {
                (1.0 + b.pos.y / (2.6 * PhysicsConstants.BALL_RADIUS)).toFloat().coerceIn(0.1f, 1f)
            } else 1f
            if (alpha < 0.99f) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            } else {
                GLES30.glDisable(GLES30.GL_BLEND)
            }
            b.orientation.toColumnMajorMat4(b.pos, r, modelMat)
            GLES30.glUniformMatrix4fv(modelLoc, 1, false, modelMat, 0)
            GLES30.glUniform1f(alphaLoc, alpha)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.ballTextures[b.id.coerceIn(0, 15)])
            sphereMesh.draw()
        }
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
    }

    private fun drawCueStick() {
        if (!shouldDrawCue()) return
        val cue = controller.balls.firstOrNull { it.isCueBall && it.isActiveOnTable } ?: return

        val az = controller.azimuthRad
        val elev = controller.elevationRad
        val r = PhysicsConstants.BALL_RADIUS

        val fwd = Vec3(cos(az), 0.0, sin(az))
        val right = Vec3(-sin(az), 0.0, cos(az))
        val up = Vec3.UP

        // Istakanın ekseni: uçtan dip kısma doğru (+Z lokal ekseni -> cueBack)
        val cueBack = (-fwd * cos(elev)) + (up * sin(elev))
        val cueRight = right
        val cueUp = cueRight.cross(cueBack).normalized()

        val a = controller.tipOffsetX * PhysicsConstants.MAX_TIP_OFFSET_RATIO * r
        val b = controller.tipOffsetY * PhysicsConstants.MAX_TIP_OFFSET_RATIO * r
        val contactSurface = cue.pos + cueRight * a + up * b - fwd * (r * 0.92)
        val tipStart = contactSurface + cueBack * controller.cuePullbackMeters

        // Kolon-majör dönüşüm matrisi (Lokal X = cueRight, Y = cueUp, Z = cueBack)
        modelMat[0] = cueRight.x.toFloat(); modelMat[1] = cueRight.y.toFloat(); modelMat[2] = cueRight.z.toFloat(); modelMat[3] = 0f
        modelMat[4] = cueUp.x.toFloat(); modelMat[5] = cueUp.y.toFloat(); modelMat[6] = cueUp.z.toFloat(); modelMat[7] = 0f
        modelMat[8] = cueBack.x.toFloat(); modelMat[9] = cueBack.y.toFloat(); modelMat[10] = cueBack.z.toFloat(); modelMat[11] = 0f
        modelMat[12] = tipStart.x.toFloat(); modelMat[13] = tipStart.y.toFloat(); modelMat[14] = tipStart.z.toFloat(); modelMat[15] = 1f

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        tableProg.use()
        GLES30.glUniformMatrix4fv(tableProg.uniformLocation("uViewProj"), 1, false, cameraRig.viewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(tableProg.uniformLocation("uModel"), 1, false, modelMat, 0)
        GLES30.glUniform3fv(tableProg.uniformLocation("uCameraPos"), 1, cameraRig.cameraPos, 0)
        GLES30.glUniform3fv(tableProg.uniformLocation("uLampPositions"), 3, lampPositions, 0)

        val useTexLoc = tableProg.uniformLocation("uUseTex")
        val colLoc = tableProg.uniformLocation("uBaseColor")
        val roughLoc = tableProg.uniformLocation("uRoughness")
        val metalLoc = tableProg.uniformLocation("uMetallic")
        GLES30.glUniform1i(useTexLoc, 0)
        GLES30.glUniform1f(metalLoc, 0.0f)

        // Mavi tebeşirli uç
        GLES30.glUniform3f(colLoc, 0.14f, 0.48f, 0.85f)
        GLES30.glUniform1f(roughLoc, 0.80f)
        cueTipMesh.draw()

        // Fildişi yüzük (ferrule)
        GLES30.glUniform3f(colLoc, 0.94f, 0.92f, 0.86f)
        GLES30.glUniform1f(roughLoc, 0.30f)
        cueFerruleMesh.draw()

        // Akçaağaç şaft
        GLES30.glUniform3f(colLoc, 0.83f, 0.67f, 0.44f)
        GLES30.glUniform1f(roughLoc, 0.32f)
        cueShaftMesh.draw()

        // Koyu abanoz gövde (butt)
        GLES30.glUniform3f(colLoc, 0.16f, 0.08f, 0.06f)
        GLES30.glUniform1f(roughLoc, 0.22f)
        cueButtMesh.draw()
    }

    private fun shouldDrawCue(): Boolean {
        if (controller.phase == TurnPhase.AIMING || controller.phase == TurnPhase.AI_ANIMATING) return true
        return controller.phase == TurnPhase.SIMULATING && controller.followThroughTimer > 0.0
    }

    private fun rebuildTableMeshes() {
        tableMeshesGl?.deleteAll()
        val data = TableGeometry.build(activeSpec)
        tableMeshesGl = TableGlMeshes(
            felt = GlMesh(data.felt),
            cushions = GlMesh(data.cushions),
            woodRails = GlMesh(data.woodRails),
            pocketWells = GlMesh(data.pocketWells),
            metalCastings = GlMesh(data.metalCastings),
            diamonds = GlMesh(data.diamonds)
        )
    }

    private fun initShadowQuad() {
        val (verts, idx) = MeshPrimitives.createShadowQuad()
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        shadowVao = vaos[0]
        shadowVbo = bufs[0]
        shadowIbo = bufs[1]

        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(verts); position(0)
        }
        val ib: ShortBuffer = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(idx); position(0)
        }

        GLES30.glBindVertexArray(shadowVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, shadowVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, shadowIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, ib, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 5 * 4, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 5 * 4, 3 * 4)
        GLES30.glBindVertexArray(0)
    }

    private fun initOverlayBuffer() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        overlayVao = vaos[0]
        overlayVbo = vbos[0]

        GLES30.glBindVertexArray(overlayVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, overlayVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 512 * 3 * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 3 * 4, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun drawLineSegment(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        colLoc: Int, r: Float, g: Float, b: Float, a: Float
    ) {
        overlayBuffer.clear()
        overlayBuffer.put(x0).put(y0).put(z0)
        overlayBuffer.put(x1).put(y1).put(z1)
        overlayBuffer.position(0)

        GLES30.glUniform4f(colLoc, r, g, b, a)
        GLES30.glBindVertexArray(overlayVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, overlayVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, 6 * 4, overlayBuffer)
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, 2)
        GLES30.glBindVertexArray(0)
    }

    private fun drawCircle(
        cx: Float, y: Float, cz: Float, radius: Float,
        colLoc: Int, r: Float, g: Float, b: Float, a: Float, segments: Int
    ) {
        val segs = segments.coerceIn(8, 64)
        overlayBuffer.clear()
        for (i in 0 until segs) {
            val ang = (i.toDouble() / segs * 2.0 * PI).toFloat()
            overlayBuffer.put(cx + cos(ang) * radius).put(y).put(cz + sin(ang) * radius)
        }
        overlayBuffer.position(0)

        GLES30.glUniform4f(colLoc, r, g, b, a)
        GLES30.glBindVertexArray(overlayVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, overlayVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, segs * 3 * 4, overlayBuffer)
        GLES30.glDrawArrays(GLES30.GL_LINE_LOOP, 0, segs)
        GLES30.glBindVertexArray(0)
    }

    private class TableGlMeshes(
        val felt: GlMesh,
        val cushions: GlMesh,
        val woodRails: GlMesh,
        val pocketWells: GlMesh,
        val metalCastings: GlMesh,
        val diamonds: GlMesh
    ) {
        fun deleteAll() {
            felt.delete()
            cushions.delete()
            woodRails.delete()
            pocketWells.delete()
            metalCastings.delete()
            diamonds.delete()
        }
    }
}
