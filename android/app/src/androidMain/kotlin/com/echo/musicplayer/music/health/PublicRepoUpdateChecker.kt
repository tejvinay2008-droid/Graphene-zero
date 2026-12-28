package com.echo.musicplayer.music.health

import com.echo.musicplayer.BuildConfig
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.PublicProviderReleaseNotice
import com.echo.musicplayer.music.domain.UpdateAvailability
import com.echo.musicplayer.network.NetworkConfig
import com.echo.musicplayer.platform.PlatformStorage
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Optional read-only checker for public upstream provider release notes / notices and
 * Graphene-0 GitHub releases (`/repos/tejvinay2008-droid/Graphene-zero/releases/latest`).
 * Persists a local cache & cooldown so launch checks never spam the GitHub API.
 */
class PublicRepoUpdateChecker(
    private val httpClient: OkHttpClient,
    private val dispatchers: DispatcherProvider,
    private val apiBaseUrl: String = GITHUB_API_BASE_URL,
    private val trackedRepos: List<TrackedRepo> = DEFAULT_REPOS
) {
    data class TrackedRepo(
        val slug: String,
        val label: String
    )

    data class GitHubReleaseAsset(
        val name: String,
        val browserDownloadUrl: String,
        val contentType: String = ""
    )

    sealed interface GitHubReleaseCheckResult {
        data class Success(
            val availability: UpdateAvailability,
            val fromCache: Boolean
        ) : GitHubReleaseCheckResult

        data class NoPublishedRelease(
            val releasePageUrl: String
        ) : GitHubReleaseCheckResult

        data class Error(
            val message: String,
            val releasePageUrl: String
        ) : GitHubReleaseCheckResult
    }

    @Serializable
    private data class CachedReleaseSnapshot(
        val tagName: String = "",
        val releaseName: String = "",
        val body: String = "",
        val htmlUrl: String = "",
        val assets: List<CachedAsset> = emptyList(),
        val fetchedAtMs: Long = 0L
    )

    @Serializable
    private data class CachedAsset(
        val name: String = "",
        val browserDownloadUrl: String = "",
        val contentType: String = ""
    )

    companion object {
        const val GITHUB_API_BASE_URL = "https://api.github.com/"
        const val GRAPHENE_REPO_SLUG = "tejvinay2008-droid/Graphene-zero"
        const val GRAPHENE_RELEASES_URL = "https://github.com/$GRAPHENE_REPO_SLUG/releases/latest"

        private const val CHECK_COOLDOWN_MS = 15L * 60L * 1000L
        private const val LAUNCH_UPDATE_COOLDOWN_MS = 6L * 60L * 60L * 1000L
        private const val MANUAL_ANTISPAM_COOLDOWN_MS = 30L * 1000L
        private const val KEY_RELEASE_CACHE_JSON = "graphene_github_release_cache_v1"
        private const val KEY_RELEASE_LAST_CHECK_MS = "graphene_github_release_last_check_ms_v1"

        val DEFAULT_REPOS = listOf(
            TrackedRepo(GRAPHENE_REPO_SLUG, "Graphene-0"),
            TrackedRepo("AudiusProject/audius-protocol", "Audius API")
        )
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val boundedClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(8L, TimeUnit.SECONDS)
            .readTimeout(10L, TimeUnit.SECONDS)
            .callTimeout(15L, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var lastFetchMs: Long = 0L

    @Volatile
    private var cachedNotices: List<PublicProviderReleaseNotice> = emptyList()

    suspend fun fetchNotices(forceRefresh: Boolean = false): List<PublicProviderReleaseNotice> =
        withContext(dispatchers.io) {
            val now = System.currentTimeMillis()
            if (!forceRefresh && cachedNotices.isNotEmpty() && (now - lastFetchMs) < CHECK_COOLDOWN_MS) {
                return@withContext cachedNotices
            }
            val results = trackedRepos.map { repo ->
                fetchLatestReleaseNotice(repo, now)
            }
            cachedNotices = results
            lastFetchMs = now
            results
        }

    suspend fun checkLatestGrapheneRelease(
        forceRefresh: Boolean = false,
        isDevVariant: Boolean = BuildConfig.ENABLE_PROVIDER_DIAGNOSTICS
    ): GitHubReleaseCheckResult = withContext(dispatchers.io) {
        val now = System.currentTimeMillis()
        val lastCheckedMs = PlatformStorage.getString(KEY_RELEASE_LAST_CHECK_MS, "0").toLongOrNull() ?: 0L
        val cached = readCachedSnapshot()
        val effectiveCooldownMs = if (forceRefresh) MANUAL_ANTISPAM_COOLDOWN_MS else LAUNCH_UPDATE_COOLDOWN_MS

        if (cached != null && lastCheckedMs > 0L && (now - lastCheckedMs) in 0L until effectiveCooldownMs) {
            return@withContext GitHubReleaseCheckResult.Success(
                availability = cached.toAvailability(isDevVariant),
                fromCache = true
            )
        }

        val base = if (apiBaseUrl.endsWith("/")) apiBaseUrl else "$apiBaseUrl/"
        val url = "${base}repos/$GRAPHENE_REPO_SLUG/releases/latest"

        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", NetworkConfig.USER_AGENT)
                .build()

            boundedClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    PlatformStorage.setString(KEY_RELEASE_LAST_CHECK_MS, now.toString())
                    return@withContext GitHubReleaseCheckResult.NoPublishedRelease(
                        releasePageUrl = GRAPHENE_RELEASES_URL
                    )
                }
                if (resp.code == 403 || resp.code == 429) {
                    if (cached != null) {
                        return@withContext GitHubReleaseCheckResult.Success(
                            availability = cached.toAvailability(isDevVariant),
                            fromCache = true
                        )
                    }
                    return@withContext GitHubReleaseCheckResult.Error(
                        message = "GitHub API rate limit reached (HTTP ${resp.code}). Open releases page in browser.",
                        releasePageUrl = GRAPHENE_RELEASES_URL
                    )
                }
                if (!resp.isSuccessful) {
                    if (cached != null && !forceRefresh) {
                        return@withContext GitHubReleaseCheckResult.Success(
                            availability = cached.toAvailability(isDevVariant),
                            fromCache = true
                        )
                    }
                    return@withContext GitHubReleaseCheckResult.Error(
                        message = "GitHub release check returned HTTP ${resp.code}.",
                        releasePageUrl = GRAPHENE_RELEASES_URL
                    )
                }

                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                    ?: return@withContext GitHubReleaseCheckResult.Error(
                        message = "Unexpected GitHub release metadata format.",
                        releasePageUrl = GRAPHENE_RELEASES_URL
                    )

                val isDraft = (obj["draft"] as? JsonPrimitive)?.booleanOrNull ?: false
                if (isDraft) {
                    return@withContext GitHubReleaseCheckResult.NoPublishedRelease(GRAPHENE_RELEASES_URL)
                }

                val tagName = (obj["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val releaseName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val resolvedTag = tagName.ifBlank { releaseName }.ifBlank { "latest" }
                val body = (obj["body"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val htmlUrl = (obj["html_url"] as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                    ?: GRAPHENE_RELEASES_URL

                val assetsArray = obj["assets"] as? JsonArray
                val parsedAssets = assetsArray.orEmpty().mapNotNull { elem ->
                    val assetObj = elem as? JsonObject ?: return@mapNotNull null
                    val name = (assetObj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val dlUrl = (assetObj["browser_download_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val contentType = (assetObj["content_type"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    if (name.isEmpty() || (!dlUrl.startsWith("https://", true) && !dlUrl.startsWith("http://", true))) {
                        null
                    } else {
                        CachedAsset(name = name, browserDownloadUrl = dlUrl, contentType = contentType)
                    }
                }

                val snapshot = CachedReleaseSnapshot(
                    tagName = resolvedTag,
                    releaseName = releaseName,
                    body = body,
                    htmlUrl = htmlUrl,
                    assets = parsedAssets,
                    fetchedAtMs = now
                )
                persistCachedSnapshot(snapshot, now)

                GitHubReleaseCheckResult.Success(
                    availability = snapshot.toAvailability(isDevVariant),
                    fromCache = false
                )
            }
        } catch (t: Throwable) {
            if (cached != null && !forceRefresh) {
                return@withContext GitHubReleaseCheckResult.Success(
                    availability = cached.toAvailability(isDevVariant),
                    fromCache = true
                )
            }
            GitHubReleaseCheckResult.Error(
                message = "Could not reach GitHub releases (${t.javaClass.simpleName}).",
                releasePageUrl = GRAPHENE_RELEASES_URL
            )
        }
    }

    private fun CachedReleaseSnapshot.toAvailability(isDevVariant: Boolean): UpdateAvailability {
        val apkAssets = assets
            .filter { it.name.endsWith(".apk", ignoreCase = true) }
            .map { GitHubReleaseAsset(it.name, it.browserDownloadUrl, it.contentType) }
        val selectedApkUrl = selectMatchingApkAsset(apkAssets, isDevVariant)?.browserDownloadUrl.orEmpty()
        val cleanNotes = body.ifBlank {
            if (releaseName.isNotBlank() && !releaseName.equals(tagName, ignoreCase = true)) {
                releaseName
            } else {
                "Graphene-0 $tagName is available on GitHub Releases."
            }
        }
        return UpdateAvailability(
            versionTag = tagName.ifBlank { "latest" },
            notes = cleanNotes,
            apkDownloadUrl = selectedApkUrl,
            releasePageUrl = htmlUrl.ifBlank { GRAPHENE_RELEASES_URL }
        )
    }

    private fun selectMatchingApkAsset(
        apkAssets: List<GitHubReleaseAsset>,
        isDevVariant: Boolean
    ): GitHubReleaseAsset? {
        if (apkAssets.isEmpty()) return null

        fun scoreAsset(asset: GitHubReleaseAsset): Int {
            val lower = asset.name.lowercase()
            val hasZero = lower.contains("zero") || lower.contains("graphene")
            val hasDev = Regex("""(^|[^a-z])dev([^a-z]|$)""").containsMatchIn(lower) || lower.contains("zerodev")
            val hasPublic = Regex("""(^|[^a-z])public([^a-z]|$)""").containsMatchIn(lower) || lower.contains("zeropublic")
            val isReleaseApk = lower.contains("release") && !lower.contains("debug")

            val variantScore = if (isDevVariant) {
                when {
                    hasDev && !hasPublic -> 100
                    !hasDev && !hasPublic -> 40
                    else -> -100
                }
            } else {
                when {
                    hasPublic && !hasDev -> 100
                    !hasDev && !hasPublic -> 40
                    else -> -100
                }
            }
            if (variantScore < 0) return -1
            return variantScore + (if (hasZero) 20 else 0) + (if (isReleaseApk) 10 else 0)
        }

        return apkAssets
            .map { it to scoreAsset(it) }
            .filter { it.second >= 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    private fun readCachedSnapshot(): CachedReleaseSnapshot? {
        val raw = PlatformStorage.getString(KEY_RELEASE_CACHE_JSON, "").trim()
        if (raw.isEmpty()) return null
        return runCatching { json.decodeFromString(CachedReleaseSnapshot.serializer(), raw) }.getOrNull()
    }

    private fun persistCachedSnapshot(snapshot: CachedReleaseSnapshot, checkedAtMs: Long) {
        runCatching {
            val encoded = json.encodeToString(CachedReleaseSnapshot.serializer(), snapshot)
            PlatformStorage.setString(KEY_RELEASE_CACHE_JSON, encoded)
            PlatformStorage.setString(KEY_RELEASE_LAST_CHECK_MS, checkedAtMs.toString())
        }
    }

    private fun fetchLatestReleaseNotice(repo: TrackedRepo, nowMs: Long): PublicProviderReleaseNotice {
        val base = if (apiBaseUrl.endsWith("/")) apiBaseUrl else "$apiBaseUrl/"
        val url = "${base}repos/${repo.slug}/releases/latest"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", NetworkConfig.USER_AGENT)
                .build()
            boundedClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return PublicProviderReleaseNotice(
                        repoSlug = repo.slug,
                        latestTag = "No public release yet",
                        publishedAt = "",
                        summary = "${repo.label} repository active (no tagged release published yet).",
                        htmlUrl = "https://github.com/${repo.slug}",
                        checkedAtMs = nowMs
                    )
                }
                if (resp.code == 403 || resp.code == 429) {
                    return PublicProviderReleaseNotice(
                        repoSlug = repo.slug,
                        latestTag = "Rate limited",
                        publishedAt = "",
                        summary = "Public GitHub API rate limit reached; try again later.",
                        htmlUrl = "https://github.com/${repo.slug}",
                        checkedAtMs = nowMs,
                        errorNote = "HTTP ${resp.code}"
                    )
                }
                if (!resp.isSuccessful) {
                    return PublicProviderReleaseNotice(
                        repoSlug = repo.slug,
                        latestTag = "Unavailable",
                        publishedAt = "",
                        summary = "Public release lookup returned HTTP ${resp.code}.",
                        htmlUrl = "https://github.com/${repo.slug}",
                        checkedAtMs = nowMs,
                        errorNote = "HTTP ${resp.code}"
                    )
                }
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                    ?: return PublicProviderReleaseNotice(
                        repoSlug = repo.slug,
                        latestTag = "Parse error",
                        publishedAt = "",
                        summary = "Unexpected release metadata response format.",
                        htmlUrl = "https://github.com/${repo.slug}",
                        checkedAtMs = nowMs,
                        errorNote = "Invalid JSON"
                    )
                val tag = (obj["tag_name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (obj["name"] as? JsonPrimitive)?.contentOrNull
                    ?: "Latest"
                val published = (obj["published_at"] as? JsonPrimitive)?.contentOrNull.orEmpty().take(10)
                val body = (obj["body"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    .lineSequence()
                    .map { it.trim().trimStart('#', '-', '*', ' ') }
                    .firstOrNull { it.isNotBlank() }
                    .orEmpty()
                    .take(180)
                val htmlUrl = (obj["html_url"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "https://github.com/${repo.slug}"
                PublicProviderReleaseNotice(
                    repoSlug = repo.slug,
                    latestTag = tag,
                    publishedAt = published,
                    summary = body.ifBlank { "${repo.label} release $tag" },
                    htmlUrl = htmlUrl,
                    checkedAtMs = nowMs
                )
            }
        } catch (t: Throwable) {
            PublicProviderReleaseNotice(
                repoSlug = repo.slug,
                latestTag = "Offline / unreachable",
                publishedAt = "",
                summary = "Could not reach public repository feed (${t.javaClass.simpleName}).",
                htmlUrl = "https://github.com/${repo.slug}",
                checkedAtMs = nowMs,
                errorNote = t.message?.take(80).orEmpty()
            )
        }
    }
}
