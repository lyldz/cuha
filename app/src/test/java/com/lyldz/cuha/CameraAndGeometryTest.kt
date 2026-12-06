package com.lyldz.cuha

import com.lyldz.cuha.physics.TableGeometrySpec
import com.lyldz.cuha.physics.TableSize
import com.lyldz.cuha.physics.Vec3
import com.lyldz.cuha.render.CameraRig
import com.lyldz.cuha.render.MeshPrimitives
import com.lyldz.cuha.render.TableGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraAndGeometryTest {

    @Test
    fun allFourTableCornersProjectInsideNdcAcrossAspectRatios() {
        val aspects = listOf(2400 to 1080, 2340 to 1080, 1920 to 1080)
        for (size in TableSize.entries) {
            val spec = TableGeometrySpec(size)
            val rig = CameraRig(24f)
            for ((w, h) in aspects) {
                rig.update(w, h, spec, leftWingRatio = 0.095f, rightWingRatio = 0.105f)
                val corners = listOf(
                    Vec3(-spec.outerHalfL, 0.04, -spec.outerHalfW),
                    Vec3(+spec.outerHalfL, 0.04, -spec.outerHalfW),
                    Vec3(+spec.outerHalfL, 0.04, +spec.outerHalfW),
                    Vec3(-spec.outerHalfL, 0.04, +spec.outerHalfW)
                )
                for (c in corners) {
                    val ndc = rig.worldToNdc(c)
                    assertTrue("Corner $c out of X NDC (${ndc.x}) for ${w}x$h $size", ndc.x in -0.96..0.96)
                    assertTrue("Corner $c out of Y NDC (${ndc.y}) for ${w}x$h $size", ndc.y in -0.96..0.96)
                }
            }
        }
    }

    @Test
    fun screenToTablePlaneRoundTripIsSubMillimeter() {
        val spec = TableGeometrySpec(TableSize.SEVEN_FT)
        val rig = CameraRig(24f)
        rig.update(2400, 1080, spec)

        val testPoints = listOf(
            Vec3(0.0, 0.0, 0.0),
            Vec3(-0.65, 0.0, 0.32),
            Vec3(0.81, 0.0, -0.41)
        )
        for (p in testPoints) {
            val screen = rig.worldToScreen(p)
            val back = rig.screenToTablePlane(screen.x.toFloat(), screen.y.toFloat(), 0.0)
            assertEquals(p.x, back.x, 0.001)
            assertEquals(p.z, back.z, 0.001)
        }
    }

    @Test
    fun tableAndPrimitiveMeshesAreValidWithoutNaNs() {
        val sphere = MeshPrimitives.createUvSphere()
        val cue = MeshPrimitives.createTaperedCylinderZ(0f, 1.4f, 0.006f, 0.015f)
        assertTrue(sphere.hasValidVertices())
        assertTrue(cue.hasValidVertices())

        for (size in TableSize.entries) {
            val spec = TableGeometrySpec(size)
            val meshes = TableGeometry.build(spec)
            assertTrue("Table meshes invalid for $size", meshes.allValid())
            assertEquals(18, spec.diamonds.size)
            assertEquals(6, spec.pockets.size)
            assertEquals(12, spec.jaws.size)
        }
    }
}
