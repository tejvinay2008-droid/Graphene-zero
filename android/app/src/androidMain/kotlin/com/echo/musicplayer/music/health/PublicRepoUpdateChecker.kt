package com.echo.musicplayer.music.health

import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.PublicProviderReleaseNotice
import com.echo.musicplayer.network.NetworkConfig
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Optional read-only checker for public upstream provider release notes / notices.
 * Kept strictly separate from runtime error telemetry and caches responses with a cooldown
 * to avoid hitting public API rate limits.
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

    companion object {
        const val GITHUB_API_BASE_URL = "https://api.github.com/"
        private const val CHECK_COOLDOWN_MS = 15L * 60L * 1000L

        val DEFAULT_REPOS = listOf(
            TrackedRepo("tejvinay2008-droid/Graphene-zero", "Graphene Zero"),
            TrackedRepo("AudiusProject/audius-protocol", "Audius API")
        )
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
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

    private fun fetchLatestReleaseNotice(repo: TrackedRepo, nowMs: Long): PublicProviderReleaseNotice {
        val base = if (apiBaseUrl.endsWith("/")) apiBaseUrl else "$apiBaseUrl/"
        val url = "${base}repos/${repo.slug}/releases/latest"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", NetworkConfig.USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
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
