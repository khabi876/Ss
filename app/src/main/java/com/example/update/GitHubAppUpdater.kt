package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class GitHubReleaseInfo(
    val repoSlug: String,
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val apkFileName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String?) : UpdateCheckResult
    data object RepoNotConfigured : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

class GitHubAppUpdater(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getConfiguredRepo(): String {
        val saved = prefs.getString(KEY_REPO_SLUG, null)
            ?.let(UpdateVersionComparator::normalizeRepoSlug)
        if (!saved.isNullOrBlank()) return saved
        return UpdateVersionComparator.normalizeRepoSlug(BuildConfig.GITHUB_UPDATE_REPO).orEmpty()
    }

    fun saveConfiguredRepo(rawInput: String): String? {
        val normalized = UpdateVersionComparator.normalizeRepoSlug(rawInput) ?: return null
        prefs.edit().putString(KEY_REPO_SLUG, normalized).apply()
        return normalized
    }

    fun clearSavedRepo() {
        prefs.edit().remove(KEY_REPO_SLUG).apply()
    }

    suspend fun checkForUpdate(repoInput: String? = null): UpdateCheckResult = withContext(Dispatchers.IO) {
        val repoSlug = UpdateVersionComparator.normalizeRepoSlug(repoInput)
            ?: getConfiguredRepo().takeIf { it.isNotBlank() }
            ?: return@withContext UpdateCheckResult.RepoNotConfigured

        try {
            val latestJson = fetchReleaseJson("https://api.github.com/repos/$repoSlug/releases/latest")
                ?: fetchFirstReleaseFromList("https://api.github.com/repos/$repoSlug/releases?per_page=1")
                ?: return@withContext UpdateCheckResult.UpToDate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestTag = null
                )

            val tagName = latestJson.optString("tag_name").trim()
            if (tagName.isEmpty()) {
                return@withContext UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, null)
            }

            val releaseName = latestJson.optString("name").trim().ifEmpty { tagName }
            val releaseBody = latestJson.optString("body").trim()
            val htmlUrl = latestJson.optString("html_url").trim()

            val assets = latestJson.optJSONArray("assets") ?: JSONArray()
            var apkAsset: JSONObject? = null
            for (i in 0 until assets.length()) {
                val candidate = assets.optJSONObject(i) ?: continue
                val assetName = candidate.optString("name").trim()
                val downloadUrl = candidate.optString("browser_download_url").trim()
                if (assetName.endsWith(".apk", ignoreCase = true) &&
                    UpdateVersionComparator.isAllowedGitHubDownloadUrl(downloadUrl)
                ) {
                    apkAsset = candidate
                    break
                }
            }

            if (apkAsset == null) {
                return@withContext UpdateCheckResult.UpToDate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestTag = tagName
                )
            }

            val isNewer = UpdateVersionComparator.isRemoteVersionNewer(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
                remoteTagName = tagName,
                remoteBody = releaseBody
            )

            if (!isNewer) {
                return@withContext UpdateCheckResult.UpToDate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestTag = tagName
                )
            }

            UpdateCheckResult.UpdateAvailable(
                GitHubReleaseInfo(
                    repoSlug = repoSlug,
                    tagName = tagName,
                    title = releaseName,
                    releaseNotes = releaseBody.ifBlank { "New Android APK update available on GitHub." },
                    apkFileName = apkAsset.optString("name").trim(),
                    apkDownloadUrl = apkAsset.optString("browser_download_url").trim(),
                    apkSizeBytes = apkAsset.optLong("size", 0L),
                    htmlUrl = htmlUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateCheckResult.Error(
                e.message?.takeIf { it.isNotBlank() } ?: "Unable to check GitHub for updates."
            )
        }
    }

    private fun fetchReleaseJson(endpoint: String): JSONObject? {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API returned status $code.")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFirstReleaseFromList(endpoint: String): JSONObject? {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            if (arr.length() == 0) null else arr.optJSONObject(0)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        expectedSizeBytes: Long,
        onProgress: (Float, Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            require(UpdateVersionComparator.isAllowedGitHubDownloadUrl(downloadUrl)) {
                "Blocked APK download URL: only official GitHub HTTPS release links are permitted."
            }

            val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
            val partFile = File(updatesDir, "Saqib-Public-High-School-update.apk.part")
            val finalFile = File(updatesDir, "Saqib-Public-High-School-update.apk")
            if (partFile.exists()) partFile.delete()

            val conn = openValidatedGitHubConnection(downloadUrl)
            try {
                val status = conn.responseCode
                if (status !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $status.")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSizeBytes.coerceAtLeast(0L)
                var downloadedBytes = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var lastUiEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiEmit >= 80L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                lastUiEmit = now
                                val fraction = if (totalBytes > 0L) {
                                    (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0.5f
                                }
                                onProgress(fraction, downloadedBytes, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                // Verify APK/ZIP magic header (PK\x03\x04)
                val header = ByteArray(4)
                val headerCount = partFile.inputStream().use { it.read(header) }
                require(
                    headerCount == 4 &&
                        header[0] == 0x50.toByte() &&
                        header[1] == 0x4B.toByte() &&
                        header[2] == 0x03.toByte() &&
                        header[3] == 0x04.toByte()
                ) {
                    partFile.delete()
                    "Downloaded file is not a valid Android APK package."
                }

                // Verify APK package ID matches installed app
                val archivePkgName = getArchivePackageName(partFile.absolutePath)
                require(archivePkgName == context.packageName) {
                    partFile.delete()
                    "Downloaded APK package ($archivePkgName) does not match this app."
                }

                if (finalFile.exists()) finalFile.delete()
                require(partFile.renameTo(finalFile)) {
                    "Failed to finalize downloaded APK file."
                }
                onProgress(1f, downloadedBytes, totalBytes.coerceAtLeast(downloadedBytes))
                Result.success(finalFile)
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun openValidatedGitHubConnection(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            require(UpdateVersionComparator.isAllowedGitHubDownloadUrl(currentUrl)) {
                "Blocked untrusted redirect host during APK download."
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")?.trim().orEmpty()
                conn.disconnect()
                require(location.isNotEmpty()) { "Empty redirect location while downloading APK." }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK.")
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageName(apkPath: String): String? {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            context.packageManager.getPackageArchiveInfo(apkPath, 0)
        }
        return info?.packageName
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun createUnknownSourcesSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun launchInAppInstall(apkFile: File): Result<Unit> {
        return try {
            require(apkFile.exists() && apkFile.length() > 0L) {
                "Update APK file not found on device."
            }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val PREFS_NAME = "saqib_update_prefs"
        private const val KEY_REPO_SLUG = "github_repo_slug"
        private const val USER_AGENT = "SaqibPublicHighSchool-Android"
    }
}
