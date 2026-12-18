package com.example.callcrm.update

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val remoteVersionCode: Int?,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val publishedAt: String
)

sealed class AppUpdateState {
    data object Idle : AppUpdateState()
    data object Checking : AppUpdateState()
    data class UpToDate(val currentVersion: String) : AppUpdateState()
    data class UpdateAvailable(val release: GitHubReleaseInfo) : AppUpdateState()
    data class Downloading(val release: GitHubReleaseInfo, val progress: Float) : AppUpdateState()
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFilePath: String) : AppUpdateState()
    data class NeedsInstallPermission(val release: GitHubReleaseInfo, val apkFilePath: String) : AppUpdateState()
    data class SignatureMismatch(
        val release: GitHubReleaseInfo,
        val apkFilePath: String,
        val savedDownloadsName: String?
    ) : AppUpdateState()
    data class Error(val message: String) : AppUpdateState()
}

sealed class ApkCompatibility {
    data object Compatible : ApkCompatibility()
    data class SignatureMismatch(val installedSha256: String, val incomingSha256: String) : ApkCompatibility()
    data class VersionDowngrade(val incomingCode: Long, val installedCode: Long) : ApkCompatibility()
    data class PackageMismatch(val incomingPackage: String) : ApkCompatibility()
    data object Corrupted : ApkCompatibility()
}

object AppUpdateManager {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun sanitizeRepo(rawRepo: String): String {
        val trimmed = rawRepo.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        return trimmed.ifBlank { "vnavidula-ops/RanlankaCRM" }
    }

    fun extractVersionCodeFromNotes(text: String): Int? {
        val regex = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun parseVersionSegments(rawVersion: String): List<Int> {
        val cleaned = rawVersion.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".")
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }

    fun compareVersionStrings(remote: String, current: String): Int {
        val rParts = parseVersionSegments(remote)
        val cParts = parseVersionSegments(current)
        if (rParts.isEmpty() || cParts.isEmpty()) return 0
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    fun isUpdateAvailable(
        release: GitHubReleaseInfo,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Boolean {
        if (release.apkDownloadUrl.isBlank()) return false
        val remoteCode = release.remoteVersionCode
        if (remoteCode != null && currentVersionCode > 0) {
            if (remoteCode > currentVersionCode) return true
            if (remoteCode < currentVersionCode) return false
        }
        val cmp = compareVersionStrings(release.tagName, currentVersionName)
        return cmp > 0
    }

    fun parseReleaseJson(json: JSONObject): GitHubReleaseInfo? {
        val tagName = json.optString("tag_name", "").trim()
        val assets = json.optJSONArray("assets") ?: JSONArray()
        var apkUrl = ""
        var apkName = ""
        var apkSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val url = asset.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                apkUrl = url
                apkName = name
                apkSize = asset.optLong("size", 0L)
                break
            }
        }
        if (apkUrl.isBlank()) return null

        val body = json.optString("body", "").trim()
        val title = json.optString("name", "").trim().ifBlank { tagName }
        val publishedAt = json.optString("published_at", "").trim()
        val code = extractVersionCodeFromNotes(body) ?: extractVersionCodeFromNotes(title)

        return GitHubReleaseInfo(
            tagName = tagName.ifBlank { title },
            title = title,
            releaseNotes = cleanReleaseNotes(body),
            remoteVersionCode = code,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            publishedAt = publishedAt
        )
    }

    private fun cleanReleaseNotes(body: String): String {
        return body.lines()
            .filterNot { it.trim().startsWith("versionCode", ignoreCase = true) }
            .joinToString("\n")
            .trim()
    }

    suspend fun fetchLatestRelease(repoPath: String): Result<GitHubReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = sanitizeRepo(repoPath)
            val latestReq = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CallCRM-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(latestReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    if (raw.isNotBlank()) {
                        return@runCatching parseReleaseJson(JSONObject(raw))
                    }
                }
                if (resp.code == 404) {
                    // Check releases list in case only pre-releases or tagged releases exist
                    val listReq = Request.Builder()
                        .url("https://api.github.com/repos/$cleanRepo/releases?per_page=5")
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "CallCRM-Android/${BuildConfig.VERSION_NAME}")
                        .build()
                    client.newCall(listReq).execute().use { listResp ->
                        if (listResp.isSuccessful) {
                            val arrRaw = listResp.body?.string().orEmpty()
                            val arr = runCatching { JSONArray(arrRaw) }.getOrNull() ?: JSONArray()
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                if (obj.optBoolean("draft", false)) continue
                                val parsed = parseReleaseJson(obj)
                                if (parsed != null) return@runCatching parsed
                            }
                            return@runCatching null
                        }
                        if (listResp.code == 404) {
                            throw IllegalStateException("GitHub repository not found or private ($cleanRepo)")
                        }
                        throw IllegalStateException("GitHub returned HTTP ${listResp.code}")
                    }
                }
                if (resp.code == 403 || resp.code == 429) {
                    throw IllegalStateException("GitHub API rate limit reached. Try again in a few minutes.")
                }
                throw IllegalStateException("Unable to check updates (HTTP ${resp.code})")
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updateDir.listFiles()?.forEach { oldFile ->
                if (oldFile.name.endsWith(".apk", ignoreCase = true)) {
                    oldFile.delete()
                }
            }
            val safeName = release.apkFileName.ifBlank { "CallCRM-update.apk" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(updateDir, safeName)

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "CallCRM-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IllegalStateException("Empty APK response")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var read: Int
                        var lastReported = -1f
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                if (pct - lastReported >= 0.02f || pct >= 1f) {
                                    lastReported = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }
            onProgress(1f)
            targetFile
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFilePath: String): Boolean {
        val file = File(apkFilePath)
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun signaturesMatch(installed: Set<String>, incoming: Set<String>): Boolean {
        if (installed.isEmpty() || incoming.isEmpty()) return true
        return installed.any { it in incoming }
    }

    fun isVersionDowngrade(incomingCode: Long, installedCode: Long): Boolean {
        return incomingCode > 0L && installedCode > 0L && incomingCode < installedCode
    }

    suspend fun verifyDownloadedApk(context: Context, apkFilePath: String): ApkCompatibility =
        withContext(Dispatchers.IO) {
            val file = File(apkFilePath)
            if (!file.exists() || file.length() <= 0L) return@withContext ApkCompatibility.Corrupted

            val pm = context.packageManager
            val archiveInfo = readPackageArchiveInfo(pm, apkFilePath)
                ?: return@withContext ApkCompatibility.Corrupted

            val incomingPkg = archiveInfo.packageName.orEmpty()
            if (incomingPkg.isNotBlank() && incomingPkg != context.packageName) {
                return@withContext ApkCompatibility.PackageMismatch(incomingPkg)
            }

            val installedInfo = readInstalledPackageInfo(pm, context.packageName)
            val installedCode = installedInfo?.let { PackageInfoCompat.getLongVersionCode(it) }
                ?: BuildConfig.VERSION_CODE.toLong()
            val incomingCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
            if (isVersionDowngrade(incomingCode, installedCode)) {
                return@withContext ApkCompatibility.VersionDowngrade(incomingCode, installedCode)
            }

            val installedDigests = extractSigningSha256s(installedInfo)
            val incomingDigests = extractSigningSha256s(archiveInfo)
            if (!signaturesMatch(installedDigests, incomingDigests)) {
                return@withContext ApkCompatibility.SignatureMismatch(
                    installedSha256 = installedDigests.firstOrNull().orEmpty(),
                    incomingSha256 = incomingDigests.firstOrNull().orEmpty()
                )
            }

            ApkCompatibility.Compatible
        }

    suspend fun saveApkToPublicDownloads(
        context: Context,
        apkFilePath: String,
        displayName: String
    ): String? = withContext(Dispatchers.IO) {
        val source = File(apkFilePath)
        if (!source.exists() || source.length() <= 0L) return@withContext null
        val safeName = displayName.ifBlank { source.name.ifBlank { "CallCRM-update.apk" } }
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return@withContext runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(source).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                } ?: run {
                    resolver.delete(itemUri, null, null)
                    return@runCatching null
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                safeName
            }.getOrNull()
        }
        null
    }

    fun shareOrSaveApk(context: Context, apkFilePath: String): Boolean {
        val file = File(apkFilePath)
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Save or share ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun launchUninstallCurrentApp(context: Context): Boolean {
        val intent = Intent(
            Intent.ACTION_DELETE,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun readInstalledPackageInfo(pm: PackageManager, pkg: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkg,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun readPackageArchiveInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageArchiveInfo(apkPath, flags)
            }
            if (info != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.signingInfo == null) {
                // Retry with legacy flag if signingInfo was omitted on an OEM device
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNATURES.toLong()))
                } else {
                    pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
                }
            } else {
                info
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractSigningSha256s(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val rawCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = info.signingInfo
            val modern = si?.apkContentsSigners ?: si?.signingCertificateHistory
            if (!modern.isNullOrEmpty()) modern else info.signatures
        } else {
            info.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return rawCerts.mapNotNull { sig ->
            runCatching {
                md.digest(sig.toByteArray()).joinToString(":") { "%02X".format(it) }
            }.getOrNull()
        }.toSet()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }
}
