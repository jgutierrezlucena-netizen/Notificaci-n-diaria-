package com.example.update

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.URI
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val tagName: String,
    val displayVersion: String,
    val currentVersion: String,
    val downloadUrl: String,
    val isDirectApk: Boolean,
    val releaseNotes: String?
)

sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Error : UpdateCheckResult
}

object VersionComparator {
    /**
     * Returns true when [remoteTag] represents a strictly higher version than [currentVersion].
     * Leading 'v' or 'V' prefixes are ignored before comparing dot-separated version components.
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val cleanRemote = normalizeTag(remoteTag)
        val cleanCurrent = normalizeTag(currentVersion)
        if (cleanRemote.isEmpty() || cleanCurrent.isEmpty()) return false

        val (remoteCore, remotePre) = splitPreRelease(cleanRemote)
        val (currentCore, currentPre) = splitPreRelease(cleanCurrent)

        val remoteNums = parseNumericSegments(remoteCore)
        val currentNums = parseNumericSegments(currentCore)
        if (remoteNums.isEmpty() || currentNums.isEmpty()) return false

        val maxLen = maxOf(remoteNums.size, currentNums.size)
        for (i in 0 until maxLen) {
            val r = remoteNums.getOrElse(i) { 0 }
            val c = currentNums.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }

        // Same numeric core: stable (no pre-release) > pre-release
        if (currentPre != null && remotePre == null) return true
        return false
    }

    fun normalizeTag(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    private fun splitPreRelease(version: String): Pair<String, String?> {
        val dashIdx = version.indexOf('-')
        val plusIdx = version.indexOf('+')
        val cut = listOf(dashIdx, plusIdx).filter { it >= 0 }.minOrNull()
        return if (cut == null) {
            version to null
        } else {
            version.substring(0, cut) to version.substring(cut + 1).ifEmpty { null }
        }
    }

    private fun parseNumericSegments(core: String): List<Int> {
        return core.split('.').mapNotNull { segment ->
            val digits = segment.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
    }
}

object UpdateChecker {
    private const val GITHUB_API_BASE_URL = "https://api.github.com/"

    private val api: GitHubUpdateApi by lazy {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        Retrofit.Builder()
            .baseUrl(GITHUB_API_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubUpdateApi::class.java)
    }

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val release = api.getLatestRelease()
            evaluateRelease(release, currentVersionName)
        } catch (_: Exception) {
            UpdateCheckResult.Error
        }
    }

    fun evaluateRelease(
        release: GitHubRelease,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult {
        if (release.draft) return UpdateCheckResult.UpToDate

        val isNewer = VersionComparator.isNewerVersion(release.tagName, currentVersionName)
        if (!isNewer) return UpdateCheckResult.UpToDate

        val (resolvedUrl, isApk) = resolveDownloadUrl(release) ?: return UpdateCheckResult.Error
        val cleanRemote = VersionComparator.normalizeTag(release.tagName)
        return UpdateCheckResult.Available(
            UpdateInfo(
                tagName = release.tagName,
                displayVersion = "v$cleanRemote",
                currentVersion = currentVersionName,
                downloadUrl = resolvedUrl,
                isDirectApk = isApk,
                releaseNotes = release.body?.trim()?.ifEmpty { null }
            )
        )
    }

    fun resolveDownloadUrl(release: GitHubRelease): Pair<String, Boolean>? {
        val apkAsset = release.assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) && isSafeHttpsUrl(asset.browserDownloadUrl)
        }
        if (apkAsset != null) {
            return apkAsset.browserDownloadUrl to true
        }
        if (isSafeHttpsUrl(release.htmlUrl)) {
            return release.htmlUrl to false
        }
        return null
    }

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        return runCatching {
            val uri = URI(rawUrl.trim())
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }
}
