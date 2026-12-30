package com.lyldz.cuha

import com.lyldz.cuha.audio.HapticEngine
import com.lyldz.cuha.audio.SoundEngine
import com.lyldz.cuha.render.BilliardsWorldController
import com.lyldz.cuha.render.TurnPhase
import com.lyldz.cuha.rules.GameMode
import com.lyldz.cuha.rules.PracticePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ControllerPracticePresetTest {

    @Test
    fun loadPracticePresetFormatsStatusLocaleIndependentlyAndClearsHistory() {
        val context = RuntimeEnvironment.getApplication()
        val sound = SoundEngine(context)
        val haptic = HapticEngine(context)
        val controller = BilliardsWorldController(
            soundEngine = sound,
            hapticEngine = haptic,
            postToGlThread = { block -> block() },
            onHudUpdated = {}
        )
        val previousLocale = Locale.getDefault()
        try {
            controller.startNewGame(GameMode.PRACTICE)
            controller.firePlayerShot(0.35)
            assertTrue(controller.practiceManager.canUndo)
            assertTrue(controller.practiceManager.canReplay)

            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            controller.loadPracticePreset(PracticePreset.DRAW_TEST)

            assertEquals(
                "Fizik Dizilimi yüklendi — Hız önerisi: 3.8 m/s",
                controller.rulesState.statusMessage
            )
            assertFalse(controller.practiceManager.canUndo)
            assertFalse(controller.practiceManager.canReplay)
            assertEquals(TurnPhase.AIMING, controller.phase)
            assertEquals(0.0, controller.followThroughTimer, 0.0)
            assertEquals(listOf(0, 1, 9), controller.balls.map { it.id }.sorted())
        } finally {
            Locale.setDefault(previousLocale)
            controller.dispose()
            sound.release()
        }
    }
}
