package com.lyldz.cuha.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.random.Random

class TextureBundle(
    val ballTextures: IntArray, // 16 textures (0..15)
    val feltTexture: Int,
    val woodTexture: Int
) {
    fun deleteAll() {
        GLES30.glDeleteTextures(ballTextures.size, ballTextures, 0)
        GLES30.glDeleteTextures(2, intArrayOf(feltTexture, woodTexture), 0)
    }
}

object ProceduralTextures {

    private val BALL_COLORS = intArrayOf(
        Color.rgb(246, 241, 224), // 0: Beyaz (Fildişi)
        Color.rgb(255, 200, 24),  // 1: Sarı
        Color.rgb(35, 105, 220),  // 2: Mavi
        Color.rgb(230, 45, 42),   // 3: Kırmızı
        Color.rgb(128, 54, 172),  // 4: Mor
        Color.rgb(255, 118, 20),  // 5: Turuncu
        Color.rgb(24, 145, 70),   // 6: Koyu Yeşil
        Color.rgb(160, 34, 42),   // 7: Bordo
        Color.rgb(20, 22, 26),    // 8: Siyah
        Color.rgb(255, 200, 24),  // 9: Sarı Çizgili
        Color.rgb(35, 105, 220),  // 10: Mavi Çizgili
        Color.rgb(230, 45, 42),   // 11: Kırmızı Çizgili
        Color.rgb(128, 54, 172),  // 12: Mor Çizgili
        Color.rgb(255, 118, 20),  // 13: Turuncu Çizgili
        Color.rgb(24, 145, 70),   // 14: Yeşil Çizgili
        Color.rgb(160, 34, 42)    // 15: Bordo Çizgili
    )

    fun buildAll(theme: TableTheme): TextureBundle {
        val ballTex = IntArray(16) { id ->
            val bmp = createBallBitmap(id)
            uploadBitmap(bmp, repeat = false).also { bmp.recycle() }
        }
        val feltBmp = createFeltBitmap()
        val feltTex = uploadBitmap(feltBmp, repeat = true).also { feltBmp.recycle() }

        val woodBmp = createWoodBitmap(theme)
        val woodTex = uploadBitmap(woodBmp, repeat = true).also { woodBmp.recycle() }

        return TextureBundle(ballTex, feltTex, woodTex)
    }

    private fun createBallBitmap(id: Int): Bitmap {
        val w = 512
        val h = 256
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ivory = Color.rgb(246, 241, 224)

        if (id == 0) {
            // Pro-Cup beyaz top: 6 kırmızı dönüş referans noktası
            canvas.drawColor(ivory)
            paint.color = Color.rgb(206, 36, 36)
            val rDot = 13f
            // Ekvatorda 4 nokta + kutuplara yakın 2 nokta
            canvas.drawCircle(w * 0.0f, h * 0.5f, rDot, paint)
            canvas.drawCircle(w * 0.25f, h * 0.5f, rDot, paint)
            canvas.drawCircle(w * 0.50f, h * 0.5f, rDot, paint)
            canvas.drawCircle(w * 0.75f, h * 0.5f, rDot, paint)
            canvas.drawCircle(w * 1.00f, h * 0.5f, rDot, paint)
            // Kuzey ve güney kutup halkaları
            paint.style = Paint.Style.FILL
            canvas.drawRect(0f, 0f, w.toFloat(), 16f, paint)
            canvas.drawRect(0f, h - 16f, w.toFloat(), h.toFloat(), paint)
            return bmp
        }

        val color = BALL_COLORS[id]
        if (id <= 8) {
            canvas.drawColor(color)
        } else {
            canvas.drawColor(ivory)
            paint.color = color
            canvas.drawRect(0f, h * 0.25f, w.toFloat(), h * 0.75f, paint)
        }

        // Karşılıklı 2 beyaz numara rozeti (u = 0.25 ve u = 0.75)
        val badgeRadius = 50f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.rgb(18, 20, 24)
            textSize = 58f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textOffsetY = -(textPaint.descent() + textPaint.ascent()) * 0.5f
        val centersX = floatArrayOf(w * 0.25f, w * 0.75f)
        for (cx in centersX) {
            paint.color = ivory
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx, h * 0.5f, badgeRadius, paint)
            paint.color = Color.rgb(18, 20, 24)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            canvas.drawCircle(cx, h * 0.5f, badgeRadius, paint)
            canvas.drawText(id.toString(), cx, h * 0.5f + textOffsetY, textPaint)
        }

        return bmp
    }

    private fun createFeltBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(1337)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val weave = if ((x + y) % 2 == 0) 4 else -4
                val grain = rng.nextInt(-7, 8)
                val lum = (242 + weave + grain).coerceIn(210, 255)
                pixels[y * size + x] = Color.rgb(lum, lum, lum)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun createWoodBitmap(theme: TableTheme): Bitmap {
        val w = 256
        val h = 128
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        val c1 = theme.woodDarkRgb
        val c2 = theme.woodLightRgb
        for (y in 0 until h) {
            val streak = kotlin.math.sin(y * 0.26 + kotlin.math.sin(y * 0.08) * 1.4) * 0.5 + 0.5
            for (x in 0 until w) {
                val fine = kotlin.math.sin(x * 0.04 + y * 0.45) * 0.14
                val t = (streak + fine).toFloat().coerceIn(0f, 1f)
                val r = ((c1[0] * (1f - t) + c2[0] * t) * 255f).toInt().coerceIn(0, 255)
                val g = ((c1[1] * (1f - t) + c2[1] * t) * 255f).toInt().coerceIn(0, 255)
                val b = ((c1[2] * (1f - t) + c2[2] * t) * 255f).toInt().coerceIn(0, 255)
                pixels[y * w + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun uploadBitmap(bmp: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }
}
