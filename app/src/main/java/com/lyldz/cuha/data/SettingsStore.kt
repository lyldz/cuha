package com.lyldz.cuha.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lyldz.cuha.physics.AimGuideLevel
import com.lyldz.cuha.physics.PhysicsProfile
import com.lyldz.cuha.physics.TableSize
import com.lyldz.cuha.render.TableTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cuhaDataStore by preferencesDataStore(name = "cuha_settings")

enum class StrokeMode {
    DYNAMIC_PUSH,
    CLASSIC_PULLBACK
}

enum class PushSensitivity(val gain: Float) {
    LOW(0.75f),
    MEDIUM(1.0f),
    HIGH(1.30f)
}

data class CuhaSettings(
    val tableTheme: TableTheme = TableTheme.CLASSIC_EMERALD,
    val tableSize: TableSize = TableSize.SEVEN_FT,
    val physicsProfile: PhysicsProfile = PhysicsProfile.SIMULATION,
    val strokeMode: StrokeMode = StrokeMode.DYNAMIC_PUSH,
    val pushSensitivity: PushSensitivity = PushSensitivity.MEDIUM,
    val aimGuideLevel: AimGuideLevel = AimGuideLevel.CLASSIC,
    val callPocketEnabled: Boolean = true,
    val leftHandedLayout: Boolean = false,
    val showTelemetry: Boolean = true,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true
) {
    fun sanitized(): CuhaSettings = copy()
}

class SettingsStore(private val context: Context) {

    val settings: Flow<CuhaSettings> = context.cuhaDataStore.data.map { prefs ->
        CuhaSettings(
            tableTheme = enumOrDefault(prefs[KEY_THEME], TableTheme.CLASSIC_EMERALD),
            tableSize = enumOrDefault(prefs[KEY_SIZE], TableSize.SEVEN_FT),
            physicsProfile = enumOrDefault(prefs[KEY_PHYSICS], PhysicsProfile.SIMULATION),
            strokeMode = enumOrDefault(prefs[KEY_STROKE], StrokeMode.DYNAMIC_PUSH),
            pushSensitivity = enumOrDefault(prefs[KEY_SENS], PushSensitivity.MEDIUM),
            aimGuideLevel = enumOrDefault(prefs[KEY_GUIDE], AimGuideLevel.CLASSIC),
            callPocketEnabled = prefs[KEY_CALL_POCKET] ?: true,
            leftHandedLayout = prefs[KEY_LEFT_HANDED] ?: false,
            showTelemetry = prefs[KEY_TELEMETRY] ?: true,
            soundEnabled = prefs[KEY_SOUND] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS] ?: true
        ).sanitized()
    }

    suspend fun update(transform: (CuhaSettings) -> CuhaSettings) {
        context.cuhaDataStore.edit { prefs ->
            val current = CuhaSettings(
                tableTheme = enumOrDefault(prefs[KEY_THEME], TableTheme.CLASSIC_EMERALD),
                tableSize = enumOrDefault(prefs[KEY_SIZE], TableSize.SEVEN_FT),
                physicsProfile = enumOrDefault(prefs[KEY_PHYSICS], PhysicsProfile.SIMULATION),
                strokeMode = enumOrDefault(prefs[KEY_STROKE], StrokeMode.DYNAMIC_PUSH),
                pushSensitivity = enumOrDefault(prefs[KEY_SENS], PushSensitivity.MEDIUM),
                aimGuideLevel = enumOrDefault(prefs[KEY_GUIDE], AimGuideLevel.CLASSIC),
                callPocketEnabled = prefs[KEY_CALL_POCKET] ?: true,
                leftHandedLayout = prefs[KEY_LEFT_HANDED] ?: false,
                showTelemetry = prefs[KEY_TELEMETRY] ?: true,
                soundEnabled = prefs[KEY_SOUND] ?: true,
                hapticsEnabled = prefs[KEY_HAPTICS] ?: true
            )
            val next = transform(current).sanitized()
            prefs[KEY_THEME] = next.tableTheme.name
            prefs[KEY_SIZE] = next.tableSize.name
            prefs[KEY_PHYSICS] = next.physicsProfile.name
            prefs[KEY_STROKE] = next.strokeMode.name
            prefs[KEY_SENS] = next.pushSensitivity.name
            prefs[KEY_GUIDE] = next.aimGuideLevel.name
            prefs[KEY_CALL_POCKET] = next.callPocketEnabled
            prefs[KEY_LEFT_HANDED] = next.leftHandedLayout
            prefs[KEY_TELEMETRY] = next.showTelemetry
            prefs[KEY_SOUND] = next.soundEnabled
            prefs[KEY_HAPTICS] = next.hapticsEnabled
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("table_theme")
        private val KEY_SIZE = stringPreferencesKey("table_size")
        private val KEY_PHYSICS = stringPreferencesKey("physics_profile")
        private val KEY_STROKE = stringPreferencesKey("stroke_mode")
        private val KEY_SENS = stringPreferencesKey("push_sensitivity")
        private val KEY_GUIDE = stringPreferencesKey("aim_guide")
        private val KEY_CALL_POCKET = booleanPreferencesKey("call_pocket")
        private val KEY_LEFT_HANDED = booleanPreferencesKey("left_handed")
        private val KEY_TELEMETRY = booleanPreferencesKey("show_telemetry")
        private val KEY_SOUND = booleanPreferencesKey("sound_enabled")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
    }
}
