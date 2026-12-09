package com.rasid.balances.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.rasid.balances.BuildConfig
import com.rasid.balances.util.BackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int?,
    val apkUrl: String,
    val apkFileName: String,
    val sizeBytes: Long,
    val sha256: String?,
    val changelog: String,
    val mandatory: Boolean = false,
    val publishedAt: String = "",
    val htmlUrl: String = "",
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val latestVersionName: String?) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class ApkVerificationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val signatureMatchesCurrent: Boolean = true,
)

/**
 * Self-hosted Android APK updater backed by GitHub Releases (or raw `update.json` fallback)
 * for `Abdrabboa/CustomerBalances` with SHA-256 verification and FileProvider installation.
 */
object AppUpdater {

    private const val CONNECT_TIMEOUT_MS = 7_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val DOWNLOAD_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 6

    private val buildNumberTagRegex = Regex("\\+(\\d+)$")
    private val bodyVersionCodeRegex = Regex("(?im)\\bversionCode\\s*[:=]\\s*(\\d+)")
    private val shaHexRegex = Regex("^(?:sha256:)?([a-fA-F0-9]{64})$")

    fun latestReleaseApiUrl(
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
    ): String = "https://api.github.com/repos/$owner/$repo/releases/latest"

    fun rawUpdateJsonUrl(
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
    ): String = "https://raw.githubusercontent.com/$owner/$repo/main/update.json"

    fun normalizeVersionString(raw: String): String {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val beforePlus = cleaned.substringBefore('+')
        return beforePlus.substringBefore('-').trim()
    }

    fun extractBuildNumber(raw: String): Int? {
        return buildNumberTagRegex.find(raw.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun extractVersionCodeFromBody(body: String): Int? {
        return bodyVersionCodeRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun extractSha256Hex(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return shaHexRegex.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.lowercase()
    }

    /**
     * Compares numeric version segments cleanly (e.g. "1.10.0" > "1.2.0", "1.1" == "1.1.0").
     */
    fun compareVersions(remoteVersion: String, localVersion: String): Int {
        val remoteParts = normalizeVersionString(remoteVersion)
            .split('.')
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val localParts = normalizeVersionString(localVersion)
            .split('.')
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    fun isUpdateNewer(
        remoteVersionName: String,
        remoteVersionCode: Int?,
        localVersionName: String,
        localVersionCode: Int,
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > 0) {
            return remoteVersionCode > localVersionCode
        }
        return compareVersions(remoteVersionName, localVersionName) > 0
    }

    fun isSafeHttpsUrl(url: String): Boolean {
        val u = runCatching { URL(url.trim()) }.getOrNull() ?: return false
        return u.protocol.equals("https", ignoreCase = true) && u.host.isNotBlank()
    }

    fun parseGitHubReleaseJson(jsonText: String): AppUpdateInfo? {
        val obj = runCatching { BackupManager.parseJsonObject(jsonText) }.getOrNull() ?: return null
        if (obj.optBool("draft") || obj.optBool("prerelease")) {
            return null
        }

        val tagName = obj.optNonNullString("tag_name")
        if (tagName.isEmpty()) return null

        val assets = (obj["assets"] as? List<*>) ?: return null
        var bestApkUrl = ""
        var bestApkName = ""
        var bestApkSize = 0L
        var bestApkSha: String? = null
        var fallbackApk: Triple<String, String, Long>? = null
        var fallbackSha: String? = null

        for (rawAsset in assets) {
            @Suppress("UNCHECKED_CAST")
            val asset = rawAsset as? Map<String, Any?> ?: continue
            val name = asset.optNonNullString("name")
            val url = asset.optNonNullString("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true) || !isSafeHttpsUrl(url)) continue
            val size = (asset["size"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            val digest = extractSha256Hex(asset.optNonNullString("digest"))

            if (name.contains("release", ignoreCase = true) || !name.contains("debug", ignoreCase = true)) {
                bestApkUrl = url
                bestApkName = name
                bestApkSize = size
                bestApkSha = digest
                break
            } else if (fallbackApk == null) {
                fallbackApk = Triple(url, name, size)
                fallbackSha = digest
            }
        }

        if (bestApkUrl.isEmpty() && fallbackApk != null) {
            bestApkUrl = fallbackApk.first
            bestApkName = fallbackApk.second
            bestApkSize = fallbackApk.third
            bestApkSha = fallbackSha
        }
        if (bestApkUrl.isEmpty()) return null

        val rawBody = obj.optNonNullString("body")
        val versionCode = extractBuildNumber(tagName) ?: extractVersionCodeFromBody(rawBody)
        val versionName = normalizeVersionString(tagName).ifEmpty {
            normalizeVersionString(obj.optNonNullString("name"))
        }
        if (versionName.isEmpty()) return null

        val cleanedChangelog = rawBody
            .replace(bodyVersionCodeRegex, "")
            .trim()
            .ifEmpty { "تحسينات عامة وإصلاحات للأداء والاستقرار." }

        return AppUpdateInfo(
            versionName = versionName,
            versionCode = versionCode,
            apkUrl = bestApkUrl,
            apkFileName = bestApkName,
            sizeBytes = bestApkSize,
            sha256 = bestApkSha,
            changelog = cleanedChangelog,
            mandatory = rawBody.contains("[mandatory]", ignoreCase = true),
            publishedAt = obj.optNonNullString("published_at"),
            htmlUrl = obj.optNonNullString("html_url"),
        )
    }

    fun parseCustomUpdateJson(jsonText: String): AppUpdateInfo? {
        val obj = runCatching { BackupManager.parseJsonObject(jsonText) }.getOrNull() ?: return null
        val versionName = normalizeVersionString(obj.optNonNullString("versionName"))
        val apkUrl = obj.optNonNullString("apkUrl")
        if (versionName.isEmpty() || !isSafeHttpsUrl(apkUrl)) return null

        val vCodeRaw = (obj["versionCode"] as? Number)?.toInt() ?: -1
        val versionCode = if (vCodeRaw > 0) vCodeRaw else null
        val sha256 = extractSha256Hex(obj.optNonNullString("sha256"))
        val changelog = obj.optNonNullString("changelog")
            .ifEmpty { "تحسينات عامة وإصلاحات للأداء والاستقرار." }

        return AppUpdateInfo(
            versionName = versionName,
            versionCode = versionCode,
            apkUrl = apkUrl,
            apkFileName = apkUrl.substringAfterLast('/').ifBlank { "Hawel-$versionName.apk" },
            sizeBytes = ((obj["sizeBytes"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            sha256 = sha256,
            changelog = changelog,
            mandatory = obj.optBool("mandatory"),
            publishedAt = obj.optNonNullString("publishedAt"),
            htmlUrl = obj.optNonNullString("releaseUrl"),
        )
    }

    suspend fun checkForUpdates(
        localVersionName: String = BuildConfig.VERSION_NAME,
        localVersionCode: Int = BuildConfig.VERSION_CODE,
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val apiResp = fetchHttpsText(
            url = latestReleaseApiUrl(owner, repo),
            acceptHeader = "application/vnd.github+json",
        )

        val remoteInfo: AppUpdateInfo? = when (apiResp.httpCode) {
            200 -> parseGitHubReleaseJson(apiResp.body.orEmpty())
            403, 404, 429 -> {
                // Fallback to static update.json on main branch when no release or API quota hit
                val rawResp = fetchHttpsText(rawUpdateJsonUrl(owner, repo), acceptHeader = "application/json")
                if (rawResp.httpCode == 200) {
                    parseCustomUpdateJson(rawResp.body.orEmpty())
                } else if (apiResp.httpCode == 404 && rawResp.httpCode == 404) {
                    return@withContext UpdateCheckResult.UpToDate(latestVersionName = null)
                } else {
                    null
                }
            }
            else -> {
                val rawResp = fetchHttpsText(rawUpdateJsonUrl(owner, repo), acceptHeader = "application/json")
                if (rawResp.httpCode == 200) parseCustomUpdateJson(rawResp.body.orEmpty()) else null
            }
        }

        if (remoteInfo == null) {
            return@withContext if (apiResp.httpCode == 200) {
                // Latest release has no APK asset yet
                UpdateCheckResult.UpToDate(latestVersionName = null)
            } else {
                UpdateCheckResult.Error(
                    apiResp.errorMessage ?: "تعذر الاتصال بخدمة التحديثات (رمز ${apiResp.httpCode})",
                )
            }
        }

        if (isUpdateNewer(remoteInfo.versionName, remoteInfo.versionCode, localVersionName, localVersionCode)) {
            UpdateCheckResult.UpdateAvailable(remoteInfo)
        } else {
            UpdateCheckResult.UpToDate(remoteInfo.versionName)
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit,
        isCancelled: () -> Boolean,
    ): Result<Pair<File, ApkVerificationResult>> = withContext(Dispatchers.IO) {
        runCatching {
            require(isSafeHttpsUrl(info.apkUrl)) { "رابط التنزيل غير آمن أو غير صالح" }

            val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile) runCatching { old.delete() }
            }

            val safeVersion = info.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val partFile = File(updatesDir, "hawel_$safeVersion.apk.part")
            val finalFile = File(updatesDir, "hawel_$safeVersion.apk")

            val conn = openRedirectedConnection(info.apkUrl, DOWNLOAD_TIMEOUT_MS)
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("تعذر تنزيل التحديث (HTTP $code)")
                }
                val totalBytes = conn.contentLengthLong.let { if (it > 0L) it else info.sizeBytes }
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        var lastPct = -1
                        while (true) {
                            if (isCancelled()) {
                                throw java.util.concurrent.CancellationException("تم إلغاء التنزيل")
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else -1
                            if (pct != lastPct || downloaded == totalBytes) {
                                lastPct = pct
                                onProgress(downloaded, totalBytes, pct)
                            }
                        }
                        out.flush()
                    }
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedSha = extractSha256Hex(info.sha256)
                if (expectedSha != null && !expectedSha.equals(actualSha, ignoreCase = true)) {
                    partFile.delete()
                    throw SecurityException("فشل التحقق من سلامة ملف التحديث (SHA-256 غير متطابق)")
                }

                if (finalFile.exists()) finalFile.delete()
                check(partFile.renameTo(finalFile)) { "تعذر حفظ ملف التحديث" }

                val verification = verifyDownloadedApk(context, finalFile)
                if (!verification.isValid) {
                    finalFile.delete()
                    throw SecurityException(verification.errorMessage ?: "ملف التحديث تالف أو لا يطابق التطبيق")
                }

                finalFile to verification
            } finally {
                conn.disconnect()
            }
        }
    }

    fun verifyDownloadedApk(context: Context, apkFile: File): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() < 1024L) {
            return ApkVerificationResult(false, "ملف التحديث غير مكتمل")
        }
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return ApkVerificationResult(false, "تعذر قراءة حزمة التحديث (.apk)")

        if (archiveInfo.packageName != context.packageName) {
            return ApkVerificationResult(
                false,
                "حزمة ملف التحديث (${archiveInfo.packageName}) لا تطابق التطبيق الحالي",
            )
        }

        val currentInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, flags)
            }
        }.getOrNull()

        if (currentInfo != null &&
            PackageInfoCompat.getLongVersionCode(archiveInfo) < PackageInfoCompat.getLongVersionCode(currentInfo)
        ) {
            return ApkVerificationResult(false, "إصدار ملف التحديث أقدم من المثبت حالياً")
        }

        val signatureMatches = checkSignaturesMatch(archiveInfo, currentInfo)
        return ApkVerificationResult(
            isValid = true,
            signatureMatchesCurrent = signatureMatches,
        )
    }

    private fun checkSignaturesMatch(
        archiveInfo: android.content.pm.PackageInfo,
        currentInfo: android.content.pm.PackageInfo?,
    ): Boolean {
        if (currentInfo == null) return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val archiveSigners = archiveInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentHashCode() }
                val currentSigners = currentInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentHashCode() }
                if (archiveSigners.isNullOrEmpty() || currentSigners.isNullOrEmpty()) true
                else archiveSigners.any { it in currentSigners }
            } else {
                @Suppress("DEPRECATION")
                val archSigs = archiveInfo.signatures?.map { it.toByteArray().contentHashCode() }
                @Suppress("DEPRECATION")
                val curSigs = currentInfo.signatures?.map { it.toByteArray().contentHashCode() }
                if (archSigs.isNullOrEmpty() || curSigs.isNullOrEmpty()) true
                else archSigs.any { it in curSigs }
            }
        } catch (_: Throwable) {
            true
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private data class HttpTextResponse(
        val httpCode: Int,
        val body: String? = null,
        val errorMessage: String? = null,
    )

    private fun fetchHttpsText(url: String, acceptHeader: String): HttpTextResponse {
        return try {
            val conn = openRedirectedConnection(url, READ_TIMEOUT_MS, acceptHeader)
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                HttpTextResponse(httpCode = code, body = text)
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            HttpTextResponse(
                httpCode = -1,
                errorMessage = "تعذر الاتصال بخادم التحديثات: ${t.localizedMessage ?: "تحقق من الإنترنت"}",
            )
        }
    }

    private fun openRedirectedConnection(
        initialUrl: String,
        readTimeoutMs: Int,
        acceptHeader: String = "*/*",
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0 until MAX_REDIRECTS) {
            require(isSafeHttpsUrl(currentUrl)) { "تم رفض تحويل إلى رابط غير آمن" }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                this.readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "HawelBalances-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", acceptHeader)
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) {
                    throw IllegalStateException("رابط إعادة توجيه فارغ أثناء الاتصال")
                }
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("تجاوز عدد إعادة التوجيهات المسموح")
    }

    private fun Map<String, Any?>.optNonNullString(key: String): String {
        return (this[key] as? String)?.trim().orEmpty()
    }

    private fun Map<String, Any?>.optBool(key: String): Boolean {
        return (this[key] as? Boolean) ?: false
    }
}
