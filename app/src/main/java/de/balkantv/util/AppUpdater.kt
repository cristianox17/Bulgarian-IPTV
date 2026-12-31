package de.balkantv.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import de.balkantv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val apkDownloadUrl: String,
        val releaseNotes: String?
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks GitHub Releases for a newer Balkan TV APK and launches the system
 * package installer to update the app in-place (preserving favorites & settings).
 */
object AppUpdater {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/cristianox17/Bulgarian-IPTV/releases/latest"

    private fun tagPinnedApkUrl(tagName: String): String =
        "https://raw.githubusercontent.com/cristianox17/Bulgarian-IPTV/$tagName/releases/Balkan-TV.apk"

    suspend fun checkForUpdate(
        client: OkHttpClient = NetworkUtils.httpClient,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "BalkanTV/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        "Update-Prüfung fehlgeschlagen (HTTP ${response.code})."
                    )
                }

                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tagName = json.optString("tag_name", "").trim()
                val latestClean = tagName.removePrefix("v").removePrefix("V").trim()
                if (latestClean.isBlank()) {
                    return@withContext UpdateCheckResult.Error(
                        "Keine gültige Versionsnummer im Release gefunden."
                    )
                }

                if (!isNewerVersion(latestClean, currentVersion)) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }

                // Always use the immutable tag-pinned URL so GitHub's 5-minute CDN cache on 'main'
                // can never serve an older APK and cause an endless update loop.
                var apkUrl = tagPinnedApkUrl(tagName)
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            val url = asset.optString("browser_download_url", "")
                            if (url.isNotBlank()) {
                                apkUrl = url
                                break
                            }
                        }
                    }
                }

                UpdateCheckResult.UpdateAvailable(
                    latestVersion = latestClean,
                    apkDownloadUrl = apkUrl,
                    releaseNotes = json.optString("body", "").takeIf { it.isNotBlank() }
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(
                "Update-Prüfung nicht möglich: ${e.localizedMessage ?: "Netzwerkfehler"}"
            )
        }
    }

    @Suppress("DEPRECATION")
    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        client: OkHttpClient = NetworkUtils.httpClient,
        onProgress: (percent: Int) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                withContext(Dispatchers.Main) {
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(permIntent)
                }
                return@withContext Result.failure(
                    IllegalStateException("Bitte erlaube einmalig „Unbekannte Apps installieren“ für Balkan TV und drücke dann erneut auf Update.")
                )
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "Balkan-TV.apk")
            if (apkFile.exists()) apkFile.delete()

            val request = Request.Builder()
                .url(apkUrl)
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "BalkanTV/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download fehlgeschlagen (HTTP ${response.code}).")
                    )
                }
                val body = response.body ?: return@withContext Result.failure(
                    IllegalStateException("Leere Antwort beim APK-Download.")
                )
                val totalBytes = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                onProgress(pct)
                            }
                        }
                        output.flush()
                    }
                }
            }

            // Guard against installing an identical/older cached APK
            val archiveInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            if (archiveInfo != null) {
                val downloadedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    archiveInfo.longVersionCode
                } else {
                    archiveInfo.versionCode.toLong()
                }
                if (downloadedCode <= BuildConfig.VERSION_CODE.toLong()) {
                    apkFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException("Heruntergeladene Datei ist noch nicht aktualisiert (Build $downloadedCode). Bitte in 1 Minute erneut versuchen.")
                    )
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )

            withContext(Dispatchers.Main) {
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Deletes any leftover update APK files from the app's cache directory
     * so Fire TV storage is freed immediately after an update is installed.
     */
    suspend fun cleanupOldUpdates(context: Context) = withContext(Dispatchers.IO) {
        cleanupUpdatesDirectory(File(context.cacheDir, "updates"))
    }

    internal fun cleanupUpdatesDirectory(updatesDir: File): Boolean {
        if (!updatesDir.exists()) return true
        return updatesDir.deleteRecursively()
    }

    internal fun isNewerVersion(candidate: String, current: String): Boolean {
        val candParts = candidate.split(".").map { it.toIntOrNull() ?: 0 }
        val currParts = current.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(candParts.size, currParts.size)
        for (i in 0 until maxLen) {
            val c = candParts.getOrElse(i) { 0 }
            val cur = currParts.getOrElse(i) { 0 }
            if (c != cur) return c > cur
        }
        return false
    }
}
