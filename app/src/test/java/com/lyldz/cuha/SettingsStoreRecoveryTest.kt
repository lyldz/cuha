package com.lyldz.cuha

import android.content.Context
import android.content.ContextWrapper
import com.lyldz.cuha.data.CuhaSettings
import com.lyldz.cuha.data.SettingsStore
import com.lyldz.cuha.render.TableTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreRecoveryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class IsolatedContext(base: Context, private val filesRoot: File) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File {
            filesRoot.mkdirs()
            return filesRoot
        }
    }

    private fun newStoreWithPayload(payload: ByteArray): SettingsStore {
        resetDataStoreSingleton()
        val root = tempFolder.newFolder()
        val datastoreDir = File(root, "datastore").apply { mkdirs() }
        File(datastoreDir, "cuha_settings.preferences_pb").writeBytes(payload)
        val base = RuntimeEnvironment.getApplication()
        return SettingsStore(IsolatedContext(base, root))
    }

    private fun resetDataStoreSingleton() {
        try {
            val kt = Class.forName("com.lyldz.cuha.data.SettingsStoreKt")
            val delegateField = kt.getDeclaredField("cuhaDataStore\$delegate")
            delegateField.isAccessible = true
            val delegate = delegateField.get(null)
            val instanceField = delegate.javaClass.getDeclaredField("INSTANCE")
            instanceField.isAccessible = true
            instanceField.set(delegate, null)
        } catch (_: Throwable) {
            // Test izolasyonu için delegate sıfırlama en iyi çabadır.
        }
    }

    @Test
    fun corruptDataStoreRecoversToDefaultsAndAllowsWrites() = runBlocking {
        val store = newStoreWithPayload(hexToBytes("deadbeef"))
        val initial = withTimeout(15000) { store.settings.first() }
        assertEquals(CuhaSettings(), initial)

        store.update { it.copy(soundEnabled = false, tableTheme = TableTheme.TOURNAMENT_BLUE) }
        val updated = withTimeout(15000) { store.settings.first() }
        assertEquals(
            CuhaSettings(soundEnabled = false, tableTheme = TableTheme.TOURNAMENT_BLUE),
            updated
        )
    }

    @Test
    fun typeMismatchedPreferencesKeepDefaultsAndOtherFieldsRecover() = runBlocking {
        val store = newStoreWithPayload(stringPrefEntry("call_pocket", "oops"))
        val initial = withTimeout(15000) { store.settings.first() }
        assertEquals(CuhaSettings(), initial)

        store.update { it.copy(soundEnabled = false) }
        val updated = withTimeout(15000) { store.settings.first() }
        assertEquals(CuhaSettings(soundEnabled = false), updated)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun varint(value: Int): ByteArray {
        val out = ArrayList<Byte>()
        var v = value
        while (v >= 0x80) {
            out.add(((v and 0x7f) or 0x80).toByte())
            v = v ushr 7
        }
        out.add((v and 0x7f).toByte())
        return out.toByteArray()
    }

    private fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArray(parts.sumOf { it.size })
        var offset = 0
        for (part in parts) {
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }

    private fun fieldBytes(fieldNumber: Int, data: ByteArray): ByteArray =
        concat(varint((fieldNumber shl 3) or 2), varint(data.size), data)

    private fun stringPrefEntry(key: String, value: String): ByteArray {
        val keyField = fieldBytes(1, key.toByteArray(Charsets.UTF_8))
        val valueMessage = fieldBytes(5, value.toByteArray(Charsets.UTF_8))
        val entry = concat(keyField, fieldBytes(2, valueMessage))
        return fieldBytes(1, entry)
    }
}
