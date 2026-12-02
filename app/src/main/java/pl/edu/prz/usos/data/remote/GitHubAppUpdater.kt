package pl.edu.prz.usos.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val body: String,
    val htmlUrl: String,
    val apkDownloadUrl: String,
    val apkName: String,
    val apkSizeBytes: Long
)

object GitHubAppUpdater {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/MATMANOFFICIAL/MATUsos/releases/latest"

    suspend fun fetchLatestRelease(): GitHubReleaseInfo = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MATUsos-Android")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API HTTP $code")
            }

            val json = JSONObject(raw)
            val tagName = json.optString("tag_name").trim()
            val title = json.optString("name").trim().ifBlank { tagName }
            val body = json.optString("body").trim()
            val htmlUrl = json.optString("html_url").trim()
            val assets = json.optJSONArray("assets")

            var apkUrl = ""
            var apkName = ""
            var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    val lower = name.lowercase()
                    if (lower.endsWith(".apk") && !lower.contains("wear")) {
                        apkName = name
                        apkUrl = asset.optString("browser_download_url").trim()
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            if (tagName.isBlank() || apkUrl.isBlank()) {
                throw IllegalStateException("Brak pliku APK w najnowszym wydaniu ($tagName)")
            }

            GitHubReleaseInfo(
                tagName = tagName,
                title = title,
                body = body,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkName = apkName,
                apkSizeBytes = apkSize
            )
        } finally {
            conn.disconnect()
        }
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { it.trim().toIntOrNull() }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        expectedSizeBytes: Long,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "MATUsos-update.apk")
        if (targetFile.exists()) targetFile.delete()

        var currentUrl = downloadUrl
        var conn: HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                conn?.disconnect()
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "MATUsos-Android")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Brak docelowego URL przekierowania")
                    if (++redirects > 6) {
                        throw IllegalStateException("Zbyt wiele przekierowań podczas pobierania APK")
                    }
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Błąd pobierania APK (HTTP $code)")
                }
                break
            }

            val totalBytes = conn!!.contentLengthLong.takeIf { it > 0L } ?: expectedSizeBytes
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)

            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
            onProgress(1f)
            targetFile
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Launches the system package installer, or opens the "Install unknown apps" permission screen
     * if permission is not yet granted. Returns true if installer was launched, false if permission screen opened.
     */
    fun installApkOrRequestPermission(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
