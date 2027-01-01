package com.zykrave.yorune.data.media

import android.os.Build
import com.zykrave.yorune.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @Json(name = "browser_download_url") val downloadUrl: String = ""
)

interface GitHubReleasesApi {
    @Headers(
        "Accept: application/vnd.github+json",
        "User-Agent: Yorune-Android",
        "Cache-Control: no-cache, no-store",
        "Pragma: no-cache"
    )
    @GET
    suspend fun getLatestRelease(@Url url: String): Response<GitHubReleaseDto>

    @Headers(
        "Accept: application/vnd.github+json",
        "User-Agent: Yorune-Android",
        "Cache-Control: no-cache, no-store",
        "Pragma: no-cache"
    )
    @GET
    suspend fun getReleases(@Url url: String): Response<List<GitHubReleaseDto>>
}

data class AvailableRelease(
    val versionTag: String,
    val title: String,
    val publishedAt: String,
    val changelog: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long
) {
    val downloadTargetUrl: String
        get() = apkDownloadUrl ?: releasePageUrl
}

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: AvailableRelease) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

class GitHubUpdateChecker(
    private val apiProvider: (() -> GitHubReleasesApi)? = null
) {

    private val api: GitHubReleasesApi by lazy {
        apiProvider?.invoke() ?: run {
            val client = OkHttpClient.Builder()
                .cache(null)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GitHubReleasesApi::class.java)
        }
    }

    companion object {
        const val REMIND_COOLDOWN_MS = 7L * 24L * 60L * 60L * 1000L
        const val MSG_UP_TO_DATE = "You're on the latest version"
        const val MSG_CHECK_FAILED = "Couldn't check for updates"

        val REPO_SLUG: String
            get() = "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"

        val RELEASES_API_URL: String
            get() = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases?per_page=20"

        val LATEST_RELEASE_API_URL: String
            get() = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

        val RELEASES_PAGE_URL: String
            get() = "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases"

        fun compareVersions(candidateVersion: String, currentVersion: String): Int {
            val a = parseSemverParts(candidateVersion)
            val b = parseSemverParts(currentVersion)
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val av = a.getOrElse(i) { 0 }
                val bv = b.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }

        private fun parseSemverParts(raw: String): List<Int> {
            val cleaned = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return cleaned.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        }

        /**
         * Shows the update reminder whenever [releaseTag] differs semantically from
         * [lastDismissedTag] (e.g., a newer release published the same day or `v1.4.2` vs `1.4.2`),
         * or after the 7-day cooldown has elapsed for the exact dismissed version.
         */
        fun shouldShowReminder(
            releaseTag: String,
            lastDismissedTag: String,
            lastDismissedAt: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (lastDismissedTag.isBlank()) return true
            if (compareVersions(releaseTag, lastDismissedTag) != 0) return true
            return (nowMs - lastDismissedAt) >= REMIND_COOLDOWN_MS
        }

        fun isTrustedGitHubUrl(url: String): Boolean {
            return url.startsWith("https://github.com/") ||
                url.startsWith("https://objects.githubusercontent.com/") ||
                url.startsWith("https://release-assets.githubusercontent.com/")
        }

        private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")

        fun selectApkAsset(
            assets: List<GitHubAssetDto>,
            supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()
        ): GitHubAssetDto? {
            val trustedApks = assets.filter {
                it.name.endsWith(".apk", ignoreCase = true) && isTrustedGitHubUrl(it.downloadUrl)
            }
            if (trustedApks.isEmpty()) return null

            for (abi in supportedAbis) {
                if (abi.isBlank()) continue
                val match = trustedApks.firstOrNull {
                    it.name.endsWith("-$abi.apk", ignoreCase = true)
                }
                if (match != null) return match
            }

            trustedApks.firstOrNull {
                it.name.endsWith("-universal.apk", ignoreCase = true)
            }?.let { return it }

            if (trustedApks.size == 1) {
                val single = trustedApks.single()
                val hasKnownAbi = KNOWN_ABIS.any { abi ->
                    single.name.contains(abi, ignoreCase = true)
                }
                if (!hasKnownAbi) return single
            }

            return null
        }

        /**
         * Picks the highest non-draft, non-prerelease semantic version strictly newer than
         * [currentVersion], regardless of publish date or API array ordering.
         */
        fun selectHighestNewerRelease(
            releases: List<GitHubReleaseDto>,
            currentVersion: String,
            supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()
        ): AvailableRelease? {
            val best = releases
                .filter { !it.draft && !it.prerelease && it.tagName.isNotBlank() }
                .filter { compareVersions(it.tagName, currentVersion) > 0 }
                .maxWithOrNull { a, b -> compareVersions(a.tagName, b.tagName) }
                ?: return null

            val apkAsset = selectApkAsset(best.assets, supportedAbis)
            return AvailableRelease(
                versionTag = best.tagName,
                title = best.name?.takeIf { it.isNotBlank() } ?: "Yorune ${best.tagName}",
                publishedAt = best.publishedAt?.substringBefore('T') ?: "",
                changelog = best.body?.takeIf { it.isNotBlank() } ?: "No release notes provided.",
                releasePageUrl = RELEASES_PAGE_URL,
                apkDownloadUrl = apkAsset?.downloadUrl,
                apkSizeBytes = apkAsset?.size ?: 0L
            )
        }
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val listResponse = api.getReleases(RELEASES_API_URL)
            if (listResponse.code() == 404) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }
            if (listResponse.isSuccessful) {
                val releases = listResponse.body().orEmpty()
                val best = selectHighestNewerRelease(releases, currentVersion, supportedAbis)
                return@withContext if (best != null) {
                    UpdateCheckResult.UpdateAvailable(best)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
            return@withContext UpdateCheckResult.Error(MSG_CHECK_FAILED)
        } catch (_: Exception) {
            UpdateCheckResult.Error(MSG_CHECK_FAILED)
        }
    }
}
