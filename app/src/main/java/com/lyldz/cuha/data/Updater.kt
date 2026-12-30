package com.lyldz.cuha.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.lyldz.cuha.core.Version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tag: String,
    val apkUrl: String,
    val notes: String
)

object Updater {

    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/lyldz/cuha/releases/latest"

    suspend fun checkLatest(currentVersion: String): Result<ReleaseInfo?> =
        checkLatestInternal(currentVersion, onRequestStarted = null)

    internal suspend fun checkLatestInternal(
        currentVersion: String,
        onRequestStarted: (() -> Unit)?
    ): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Cuha-Android")
            }
            try {
                onRequestStarted?.invoke()
                if (conn.responseCode == 404) return@runCatching null
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.strictString("tag_name")?.trim() ?: return@runCatching null
                if (tag.isEmpty() || !Version.isNewer(tag, currentVersion)) return@runCatching null

                val assets = json.optJSONArray("assets") ?: return@runCatching null
                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.strictString("name") ?: continue
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        val url = asset.strictString("browser_download_url") ?: continue
                        if (url.startsWith("https://")) {
                            apkUrl = url
                            break
                        }
                    }
                }
                val validApkUrl = apkUrl ?: return@runCatching null
                ReleaseInfo(
                    tag = tag,
                    apkUrl = validApkUrl,
                    notes = json.strictString("body")?.take(500) ?: ""
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun JSONObject.strictString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return opt(key) as? String
    }

    suspend fun downloadAndInstallIntent(context: Context, release: ReleaseInfo): Result<Intent> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!release.apkUrl.startsWith("https://")) {
                    error("Güncelleme adresi https:// olmalı")
                }
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val safeTag = release.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val apkFile = File(updatesDir, "cuha-$safeTag.apk")
                // Geçici dosyalar aynı dosya sisteminde alt dizinde tutulur; yarım kalan
                // indirme hedef APK yoluyla çakışmaz ve tamamlanınca atomik taşınır.
                val tempDir = File(updatesDir, ".tmp").apply { mkdirs() }
                val tempFile = File.createTempFile("cuha-$safeTag-", ".apk.part", tempDir)
                var moved = false
                try {
                    val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "Cuha-Android")
                    }
                    try {
                        if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                        conn.inputStream.use { input ->
                            tempFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }

                    // Aynı tag için eşzamanlı yazımlardan korunmak üzere aynı dizinde atomik taşıma
                    try {
                        java.nio.file.Files.move(
                            tempFile.toPath(),
                            apkFile.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE
                        )
                    } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                        java.nio.file.Files.move(
                            tempFile.toPath(),
                            apkFile.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING
                        )
                    }
                    moved = true
                } catch (t: Throwable) {
                    tempFile.delete()
                    tempDir.delete()
                    throw t
                } finally {
                    if (!moved) {
                        tempFile.delete()
                    }
                    tempDir.delete()
                }
                val uri: Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
}
