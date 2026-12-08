package com.example.service

import com.example.data.model.OgMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class OgMetadataFetcher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    private data class OEmbedPayload(
        val title: String? = null,
        val authorName: String? = null,
        val providerName: String? = null,
        val thumbnailUrl: String? = null
    )

    fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    suspend fun fetchMetadata(rawUrl: String): OgMetadata = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawUrl)
        if (url.isBlank()) return@withContext OgMetadata()

        val youtubeId = extractYouTubeId(url)
        val youtubeFallbackImage = youtubeId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
        val host = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()
        val hostFavicon = runCatching {
            val uri = URI(url)
            "${uri.scheme ?: "https"}://${uri.host}/favicon.ico"
        }.getOrNull()

        var resolvedTitle: String? = null
        var resolvedDesc: String? = null
        var resolvedImage: String? = null
        var resolvedFavicon: String? = hostFavicon

        // Stage 1: Known oEmbed Providers (YouTube, Vimeo, SoundCloud, Reddit, Spotify, TikTok, etc.)
        val knownOEmbedUrl = resolveKnownOEmbedEndpoint(url)
        if (knownOEmbedUrl != null) {
            fetchOEmbedJson(knownOEmbedUrl)?.let { oembed ->
                resolvedTitle = oembed.title
                resolvedImage = oembed.thumbnailUrl
                resolvedDesc = formatOEmbedSummary(oembed.authorName, oembed.providerName)
            }
        }

        // Stage 2 & 3: Fetch HTML -> Inspect oEmbed <link rel="alternate"> discovery -> Open Graph fallback
        val needsMoreData = resolvedTitle.isNullOrBlank() ||
            resolvedDesc.isNullOrBlank() ||
            resolvedImage.isNullOrBlank()

        if (needsMoreData) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", browserUserAgent)
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string()?.take(200_000).orEmpty()
                    if (body.isNotBlank()) {
                        // Stage 2: HTML oEmbed discovery link if not already resolved by Stage 1
                        if (knownOEmbedUrl == null) {
                            val discoveredOEmbedHref = extractOEmbedDiscoveryHref(body)
                            if (!discoveredOEmbedHref.isNullOrBlank()) {
                                val resolvedOEmbedUrl = resolveRelativeUrl(url, unescapeHtml(discoveredOEmbedHref))
                                fetchOEmbedJson(resolvedOEmbedUrl)?.let { oembed ->
                                    if (resolvedTitle.isNullOrBlank()) resolvedTitle = oembed.title
                                    if (resolvedImage.isNullOrBlank()) resolvedImage = oembed.thumbnailUrl
                                    if (resolvedDesc.isNullOrBlank()) {
                                        resolvedDesc = formatOEmbedSummary(oembed.authorName, oembed.providerName)
                                    }
                                }
                            }
                        }

                        // Stage 3: Open Graph / Twitter / Standard HTML meta tags
                        if (resolvedTitle.isNullOrBlank()) {
                            resolvedTitle = extractMetaContent(body, "og:title")
                                ?: extractMetaContent(body, "twitter:title")
                                ?: extractHtmlTitle(body)
                        }
                        val ogDescription = extractMetaContent(body, "og:description")
                            ?: extractMetaContent(body, "description")
                            ?: extractMetaContent(body, "twitter:description")
                        if (!ogDescription.isNullOrBlank()) {
                            resolvedDesc = ogDescription
                        }
                        if (resolvedImage.isNullOrBlank()) {
                            val ogImg = extractMetaContent(body, "og:image")
                                ?: extractMetaContent(body, "og:image:secure_url")
                                ?: extractMetaContent(body, "twitter:image")
                                ?: extractMetaContent(body, "twitter:image:src")
                            if (!ogImg.isNullOrBlank()) {
                                resolvedImage = resolveRelativeUrl(url, ogImg)
                            }
                        }
                        val iconHref = extractFaviconHref(body)
                        if (!iconHref.isNullOrBlank()) {
                            resolvedFavicon = resolveRelativeUrl(url, iconHref)
                        }
                    }
                }
            }
        }

        // Stage 4: Graceful fallback to YouTube thumbnail / host description / raw link
        val finalImage = resolvedImage?.takeIf { it.isNotBlank() } ?: youtubeFallbackImage
        val finalTitle = resolvedTitle?.let(::unescapeHtml)?.takeIf { it.isNotBlank() }
        val finalDesc = resolvedDesc?.let(::unescapeHtml)?.takeIf { it.isNotBlank() }
            ?: host?.let { "Saved link from $it" }

        OgMetadata(
            title = finalTitle,
            description = finalDesc,
            imageUrl = finalImage,
            faviconUrl = resolvedFavicon
        )
    }

    private fun resolveKnownOEmbedEndpoint(url: String): String? {
        val encoded = runCatching { URLEncoder.encode(url, "UTF-8") }.getOrNull() ?: return null
        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") ->
                "https://www.youtube.com/oembed?url=$encoded&format=json"
            host.contains("vimeo.com") ->
                "https://vimeo.com/api/oembed.json?url=$encoded"
            host.contains("soundcloud.com") ->
                "https://soundcloud.com/oembed?format=json&url=$encoded"
            host.contains("reddit.com") ->
                "https://www.reddit.com/oembed?url=$encoded"
            host.contains("open.spotify.com") ->
                "https://open.spotify.com/oembed?url=$encoded"
            host.contains("tiktok.com") ->
                "https://www.tiktok.com/oembed?url=$encoded"
            host.contains("dailymotion.com") ->
                "https://www.dailymotion.com/services/oembed?format=json&url=$encoded"
            host.contains("codepen.io") ->
                "https://codepen.io/api/oembed?format=json&url=$encoded"
            else -> null
        }
    }

    private fun fetchOEmbedJson(endpointUrl: String): OEmbedPayload? {
        return runCatching {
            val request = Request.Builder()
                .url(endpointUrl)
                .header("User-Agent", browserUserAgent)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val rawJson = response.body?.string()?.take(60_000) ?: return@runCatching null
                val json = JSONObject(rawJson)
                OEmbedPayload(
                    title = json.optString("title").takeIf { it.isNotBlank() },
                    authorName = json.optString("author_name").takeIf { it.isNotBlank() },
                    providerName = json.optString("provider_name").takeIf { it.isNotBlank() },
                    thumbnailUrl = json.optString("thumbnail_url").takeIf { it.isNotBlank() }
                )
            }
        }.getOrNull()
    }

    private fun formatOEmbedSummary(author: String?, provider: String?): String? {
        val parts = listOfNotNull(
            author?.takeIf { it.isNotBlank() },
            provider?.takeIf { it.isNotBlank() }
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    private fun extractOEmbedDiscoveryHref(html: String): String? {
        val linkRegex = Regex(
            """<link\b[^>]*?>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val typeRegex = Regex("""type\s*=\s*["']application/json\+oembed["']""", RegexOption.IGNORE_CASE)
        val relRegex = Regex("""rel\s*=\s*["'][^"']*alternate[^"']*["']""", RegexOption.IGNORE_CASE)
        val hrefRegex = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

        linkRegex.findAll(html).forEach { match ->
            val tag = match.value
            if (typeRegex.containsMatchIn(tag) && relRegex.containsMatchIn(tag)) {
                val href = hrefRegex.find(tag)?.groupValues?.getOrNull(1)?.trim()
                if (!href.isNullOrBlank()) return href
            }
        }
        return null
    }

    private fun extractYouTubeId(url: String): String? {
        val patterns = listOf(
            Regex("(?:youtube\\.com/watch\\?.*?v=)([A-Za-z0-9_-]{11})"),
            Regex("(?:youtu\\.be/)([A-Za-z0-9_-]{11})"),
            Regex("(?:youtube\\.com/shorts/)([A-Za-z0-9_-]{11})"),
            Regex("(?:youtube\\.com/embed/)([A-Za-z0-9_-]{11})")
        )
        for (pattern in patterns) {
            val match = pattern.find(url)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    private fun extractMetaContent(html: String, key: String): String? {
        val escaped = Regex.escape(key)
        val regexA = Regex(
            """<meta\b[^>]*?(?:property|name)\s*=\s*["']$escaped["'][^>]*?content\s*=\s*["']([^"']+)["'][^>]*>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val regexB = Regex(
            """<meta\b[^>]*?content\s*=\s*["']([^"']+)["'][^>]*?(?:property|name)\s*=\s*["']$escaped["'][^>]*>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return regexA.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?: regexB.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractHtmlTitle(html: String): String? {
        val regex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(html)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
    }

    private fun extractFaviconHref(html: String): String? {
        val regex = Regex(
            """<link\b[^>]*?rel\s*=\s*["'][^"']*icon[^"']*["'][^>]*?href\s*=\s*["']([^"']+)["'][^>]*>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun resolveRelativeUrl(baseUrl: String, target: String): String {
        return runCatching {
            URI(baseUrl).resolve(target).toString()
        }.getOrDefault(target)
    }

    private fun unescapeHtml(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .trim()
    }
}
