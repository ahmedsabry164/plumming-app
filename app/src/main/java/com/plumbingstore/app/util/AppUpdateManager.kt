package com.plumbingstore.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.plumbingstore.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GitHubRepoEntry(
    val id: String,
    val slug: String,
    val label: String
)

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val isNewerThanCurrent: Boolean
)

object AppUpdateManager {

    const val DEFAULT_REPO_SLUG = "ahmedsabry164/plumming-app"
    private const val PREFS_NAME = "plumbing_store_updater"
    private const val KEY_GITHUB_REPO = "github_repo"
    private const val KEY_REPOS_JSON = "github_repos_json"
    private const val KEY_ACTIVE_REPO_ID = "github_active_repo_id"

    fun getCurrentVersionName(): String = BuildConfig.VERSION_NAME

    fun getSavedRepos(context: Context): List<GitHubRepoEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_REPOS_JSON, null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val slug = normalizeRepoSlug(o.optString("slug", ""))
                        if (slug.contains('/')) {
                            add(
                                GitHubRepoEntry(
                                    id = o.optString("id", "repo_$i"),
                                    slug = slug,
                                    label = o.optString("label", "مستودع GitHub")
                                )
                            )
                        }
                    }
                }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        val legacy = normalizeRepoSlug(prefs.getString(KEY_GITHUB_REPO, "").orEmpty())
        val initialSlug = if (legacy.contains('/')) legacy else DEFAULT_REPO_SLUG
        val defaultList = listOf(
            GitHubRepoEntry(id = "default_repo", slug = initialSlug, label = "المستودع الرئيسي")
        )
        saveReposList(context, defaultList, "default_repo")
        return defaultList
    }

    fun getActiveRepoId(context: Context): String {
        val repos = getSavedRepos(context)
        val savedId = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_REPO_ID, null)
        return repos.firstOrNull { it.id == savedId }?.id ?: repos.first().id
    }

    fun getSavedRepoSlug(context: Context): String {
        val repos = getSavedRepos(context)
        val activeId = getActiveRepoId(context)
        return repos.firstOrNull { it.id == activeId }?.slug ?: DEFAULT_REPO_SLUG
    }

    fun saveReposList(context: Context, repos: List<GitHubRepoEntry>, activeId: String?) {
        val arr = JSONArray()
        repos.forEach { repo ->
            arr.put(
                JSONObject().apply {
                    put("id", repo.id)
                    put("slug", normalizeRepoSlug(repo.slug))
                    put("label", repo.label)
                }
            )
        }
        val activeSlug = repos.firstOrNull { it.id == activeId }?.slug ?: repos.firstOrNull()?.slug.orEmpty()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPOS_JSON, arr.toString())
            .putString(KEY_ACTIVE_REPO_ID, activeId ?: "")
            .putString(KEY_GITHUB_REPO, normalizeRepoSlug(activeSlug))
            .apply()
    }

    fun saveRepoSlug(context: Context, repoInput: String) {
        val normalized = normalizeRepoSlug(repoInput)
        if (!normalized.contains('/')) return
        val current = getSavedRepos(context).toMutableList()
        val activeId = getActiveRepoId(context)
        val idx = current.indexOfFirst { it.id == activeId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(slug = normalized)
            saveReposList(context, current, activeId)
        } else {
            val newEntry = GitHubRepoEntry(id = "repo_${System.currentTimeMillis()}", slug = normalized, label = "المستودع الرئيسي")
            current.add(newEntry)
            saveReposList(context, current, newEntry.id)
        }
    }

    fun normalizeRepoSlug(raw: String): String {
        return raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
    }

    suspend fun checkLatestGitHubRelease(repoInput: String): Result<GitHubReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = normalizeRepoSlug(repoInput)
                if (!slug.contains('/')) {
                    error("أدخل اسم المستودع بصيغة: owner/repo")
                }

                val apiUrl = URL("https://api.github.com/repos/$slug/releases/latest")
                val conn = (apiUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "PlumbingStoreApp-Updater")
                    connectTimeout = 15_000
                    readTimeout = 15_000
                }

                val code = conn.responseCode
                if (code == 404) {
                    error("لا توجد إصدارات (Releases) منشورة على المستودع حتى الآن.")
                }
                if (code !in 200..299) {
                    error("تعذر الاتصال بـ GitHub (رمز الاستجابة: $code)")
                }

                val jsonText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()

                val obj = JSONObject(jsonText)
                val tagName = obj.optString("tag_name", "").trim()
                val title = obj.optString("name", tagName).ifBlank { tagName }
                val body = obj.optString("body", "").trim()

                var apkUrl: String? = null
                var apkSize = 0L
                val assets = obj.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val assetName = asset.optString("name", "")
                        if (assetName.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                val isNewer = compareVersions(tagName, BuildConfig.VERSION_NAME) > 0
                GitHubReleaseInfo(
                    tagName = tagName,
                    title = title,
                    releaseNotes = body,
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    isNewerThanCurrent = isNewer
                )
            }
        }

    suspend fun downloadAndInstallApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply {
                if (!exists()) mkdirs()
            }
            val apkFile = File(updatesDir, "PlumbingStoreApp_update.apk")
            if (apkFile.exists()) apkFile.delete()

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PlumbingStoreApp-Updater")
                connectTimeout = 20_000
                readTimeout = 30_000
            }

            if (conn.responseCode !in 200..299) {
                error("فشل تحميل ملف التحديث (رمز: ${conn.responseCode})")
            }

            val totalBytes = conn.contentLengthLong
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            withContext(Dispatchers.Main) { onProgress(pct) }
                        }
                    }
                }
            }
            conn.disconnect()

            withContext(Dispatchers.Main) {
                launchApkInstaller(context, apkFile)
            }
        }
    }

    suspend fun installApkFromUri(context: Context, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(context.cacheDir, "updates").apply {
                    if (!exists()) mkdirs()
                }
                val apkFile = File(updatesDir, "PlumbingStoreApp_local_${System.currentTimeMillis()}.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("تعذر قراءة ملف الـ APK المختار.")

                withContext(Dispatchers.Main) {
                    launchApkInstaller(context, apkFile)
                }
            }
        }

    fun launchApkInstaller(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            error("يرجى تفعيل خيار (السماح من هذا المصدر) ثم الضغط على التثبيت مرة أخرى.")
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
    }

    fun compareVersions(remoteTag: String, localVersion: String): Int {
        val rParts = remoteTag.trim().removePrefix("v").removePrefix("V")
            .split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = localVersion.trim().removePrefix("v").removePrefix("V")
            .split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
