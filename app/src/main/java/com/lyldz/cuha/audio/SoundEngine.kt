package com.lyldz.cuha.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.lyldz.cuha.physics.CollisionEvent
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SoundEngine(context: Context) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(10)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private var ballBallId = 0
    private var cueStrikeId = 0
    private var cushionId = 0
    private var pocketId = 0
    private var miscueId = 0
    private var lastBallBallPlayMs = 0L

    init {
        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        ballBallId = loadSynth(dir, "ball_ball.wav", synthBallBall())
        cueStrikeId = loadSynth(dir, "cue_strike.wav", synthCueStrike())
        cushionId = loadSynth(dir, "cushion.wav", synthCushion())
        pocketId = loadSynth(dir, "pocket.wav", synthPocketDrop())
        miscueId = loadSynth(dir, "miscue.wav", synthMiscue())
    }

    fun playEvent(event: CollisionEvent, enabled: Boolean) {
        if (!enabled) return
        when (event) {
            is CollisionEvent.CueStrike -> {
                if (event.isMiscue) {
                    playId(miscueId, 0.85f, 1.0f)
                } else {
                    val vol = (event.speedMps / 7.5).toFloat().coerceIn(0.18f, 1.0f)
                    val rate = (0.94f + vol * 0.14f).coerceIn(0.9f, 1.15f)
                    playId(cueStrikeId, vol, rate)
                }
            }
            is CollisionEvent.BallBall -> {
                val now = android.os.SystemClock.uptimeMillis()
                // Açılışta ses havuzunu boğmadan gerçekçi çoklu tıkırtı
                if (now - lastBallBallPlayMs < 14L && event.impactSpeed < 1.8) return
                lastBallBallPlayMs = now
                val vol = (event.impactSpeed / 5.5).toFloat().coerceIn(0.10f, 1.0f)
                val pitchJitter = 0.96f + ((event.ballA * 7 + event.ballB) % 9) * 0.01f
                playId(ballBallId, vol, pitchJitter)
            }
            is CollisionEvent.Cushion, is CollisionEvent.Jaw -> {
                val spd = if (event is CollisionEvent.Cushion) event.impactSpeed else (event as CollisionEvent.Jaw).impactSpeed
                val vol = (spd / 5.0).toFloat().coerceIn(0.12f, 0.90f)
                playId(cushionId, vol, 0.95f + vol * 0.10f)
            }
            is CollisionEvent.Pocketed -> {
                playId(pocketId, 0.78f, 0.98f)
            }
        }
    }

    private fun playId(soundId: Int, volume: Float, rate: Float) {
        if (soundId != 0) {
            soundPool.play(soundId, volume, volume, 1, 0, rate)
        }
    }

    fun release() {
        soundPool.release()
    }

    private fun loadSynth(dir: File, name: String, pcm: ShortArray): Int {
        val file = File(dir, name)
        writeWav(file, SAMPLE_RATE, pcm)
        return soundPool.load(file.absolutePath, 1)
    }

    private fun synthBallBall(): ShortArray {
        val count = (SAMPLE_RATE * 0.032).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 175.0)
            val s = sin(2.0 * PI * 2750.0 * t) * 0.55 +
                sin(2.0 * PI * 5180.0 * t) * 0.30 +
                sin(2.0 * PI * 8600.0 * t) * 0.15
            (s * env * 28000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCueStrike(): ShortArray {
        val count = (SAMPLE_RATE * 0.048).toInt()
        val rng = Random(7)
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val envLow = exp(-t * 85.0)
            val envTap = exp(-t * 210.0)
            val thump = sin(2.0 * PI * 210.0 * t) * envLow * 0.65
            val tap = (sin(2.0 * PI * 1450.0 * t) + (rng.nextDouble() - 0.5) * 0.35) * envTap * 0.35
            ((thump + tap) * 26000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCushion(): ShortArray {
        val count = (SAMPLE_RATE * 0.075).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 58.0)
            val s = sin(2.0 * PI * 115.0 * t) * 0.72 + sin(2.0 * PI * 235.0 * t) * 0.28
            (s * env * 25000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthPocketDrop(): ShortArray {
        val count = (SAMPLE_RATE * 0.18).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val hit1 = exp(-t * 42.0) * sin(2.0 * PI * 310.0 * t) * 0.6
            val t2 = (t - 0.055).coerceAtLeast(0.0)
            val hit2 = if (t > 0.055) exp(-t2 * 38.0) * sin(2.0 * PI * 245.0 * t2) * 0.55 else 0.0
            ((hit1 + hit2) * 24000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthMiscue(): ShortArray {
        val count = (SAMPLE_RATE * 0.055).toInt()
        val rng = Random(99)
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 88.0)
            val scrape = ((rng.nextDouble() - 0.5) * 1.1 + sin(2.0 * PI * 1180.0 * t) * 0.5) * env
            (scrape * 20000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun writeWav(file: File, sampleRate: Int, samples: ShortArray) {
        val dataSize = samples.size * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1.toShort()) // PCM
        buf.putShort(1.toShort()) // Mono
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2.toShort())
        buf.putShort(16.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        for (s in samples) buf.putShort(s)
        FileOutputStream(file).use { it.write(buf.array()) }
    }

    companion object {
        private const val SAMPLE_RATE = 44100
    }
}
