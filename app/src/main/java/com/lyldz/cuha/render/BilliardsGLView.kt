package com.lyldz.cuha.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent

class BilliardsGLView(
    context: Context,
    val controller: BilliardsWorldController
) : GLSurfaceView(context) {

    private val renderer: BilliardsRenderer

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        renderer = BilliardsRenderer(context, controller)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val sx = event.x
        val sy = event.y
        val dpPx = resources.displayMetrics.density
        // ~32 dp eşdeğeri delik dokunma yarıçapı (dünya ölçeğine dönüşür)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                queueEvent {
                    val p = renderer.cameraRig.screenToTablePlane(sx, sy, 0.0)
                    val pEdge = renderer.cameraRig.screenToTablePlane(sx + 32f * dpPx, sy, 0.0)
                    val tapWorldR = kotlin.math.hypot(pEdge.x - p.x, pEdge.z - p.z)
                    controller.onTableTouchDown(p.x, p.z, tapWorldR)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                queueEvent {
                    val p = renderer.cameraRig.screenToTablePlane(sx, sy, 0.0)
                    controller.onTableTouchMove(p.x, p.z)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                queueEvent {
                    controller.onTableTouchUp()
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    performClick()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }
}
