package com.chromalens.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class RemoteImage(val url: String, val label: String)

data class ResolvedLink(val title: String, val images: List<RemoteImage>)

class DownloadedImage(val bytes: ByteArray, val label: String)

private val TWITTER_HOSTS = setOf(
    "x.com", "www.x.com", "mobile.x.com",
    "twitter.com", "www.twitter.com", "mobile.twitter.com",
    "fxtwitter.com", "www.fxtwitter.com", "vxtwitter.com", "www.vxtwitter.com",
    "fixupx.com", "www.fixupx.com", "fixvx.com", "www.fixvx.com",
)

private const val USER_AGENT = "ChromaLens-Android/1.0"
private const val MAX_IMAGE_BYTES = 25 * 1024 * 1024
private const val MAX_HTML_BYTES = 2 * 1024 * 1024

object Links {
    private val urlPattern = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)

    /** Extracts the first http(s) URL from shared or pasted text, dropping trailing punctuation. */
    fun extractHttpUrl(input: String): String? =
        urlPattern.find(input.trim())?.value?.trimEnd(')', ',', '.', ';', '!', '?')

    fun tweetId(rawUrl: String): String? = runCatching {
        val uri = URI(rawUrl)
        if (uri.host?.lowercase() !in TWITTER_HOSTS) return null
        Regex("""/status(?:es)?/(\d+)""", RegexOption.IGNORE_CASE).find(uri.path ?: "")?.groupValues?.get(1)
    }.getOrNull()

    /** Requests the full-resolution original for pbs.twimg.com media. */
    fun upgradeTwitterImageUrl(rawUrl: String): String = runCatching {
        val uri = URI(rawUrl)
        if (uri.host?.lowercase() != "pbs.twimg.com") return rawUrl
        val params = (uri.rawQuery ?: "").split('&').filter { it.isNotBlank() && !it.startsWith("name=") }
        val query = (params + "name=orig").joinToString("&")
        URI(uri.scheme, uri.rawAuthority, uri.rawPath, null, null).toString() + "?" + query
    }.getOrDefault(rawUrl)

    fun fileNameOf(rawUrl: String): String = runCatching {
        URI(rawUrl).path?.split('/')?.lastOrNull { it.isNotBlank() }
    }.getOrNull() ?: "remote-image"
}

/**
 * Resolves shared links into downloadable images directly on the device: X/Twitter posts through
 * the public FxTwitter API (falling back to Twitter syndication), direct image URLs, and web pages
 * that advertise an og:image.
 */
object RemoteImages {
    suspend fun resolve(rawInput: String): ResolvedLink = withContext(Dispatchers.IO) {
        val url = Links.extractHttpUrl(rawInput)
            ?: throw IOException("No http(s) link found in the shared text.")
        val tweetId = Links.tweetId(url)
        if (tweetId != null) {
            resolveTweet(tweetId)
        } else {
            val name = Links.fileNameOf(url)
            ResolvedLink(URI(url).host ?: "Link", listOf(RemoteImage(Links.upgradeTwitterImageUrl(url), name)))
        }
    }

    /** Downloads an image. If the URL serves an HTML page, follows its og:image or twitter:image. */
    suspend fun download(image: RemoteImage): DownloadedImage = withContext(Dispatchers.IO) {
        val first = fetch(image.url, "image/*,text/html;q=0.8,*/*;q=0.5", MAX_IMAGE_BYTES)
        when {
            first.contentType.startsWith("image/") -> DownloadedImage(first.body, image.label)
            first.contentType.contains("html") -> {
                val html = String(first.body.copyOf(minOf(first.body.size, MAX_HTML_BYTES)))
                val ogImage = findMetaImage(html, first.finalUrl)
                    ?: throw IOException("That page has no preview image. Share a direct image link or an X post.")
                val second = fetch(Links.upgradeTwitterImageUrl(ogImage), "image/*", MAX_IMAGE_BYTES)
                if (!second.contentType.startsWith("image/")) {
                    throw IOException("The page's preview link did not return an image.")
                }
                DownloadedImage(second.body, Links.fileNameOf(ogImage))
            }
            else -> throw IOException("That link did not return an image.")
        }
    }

    private fun resolveTweet(id: String): ResolvedLink {
        runCatching { resolveWithFxTwitter(id) }.getOrNull()?.let { return it }
        runCatching { resolveWithSyndication(id) }.getOrNull()?.let { return it }
        throw IOException("No images found in that X post. It may be private, deleted, or text-only.")
    }

    private fun resolveWithFxTwitter(id: String): ResolvedLink? {
        val json = JSONObject(String(fetch("https://api.fxtwitter.com/status/$id", "application/json", MAX_HTML_BYTES).body))
        val tweet = json.optJSONObject("tweet") ?: return null
        val author = tweet.optJSONObject("author")?.optString("screen_name")?.takeIf { it.isNotBlank() }
            ?.let { "@$it" } ?: "Post $id"
        val media = tweet.optJSONObject("media") ?: return null
        val images = mutableListOf<RemoteImage>()
        media.optJSONArray("photos").forEachObject { idx, p ->
            p.optString("url").takeIf { it.isNotBlank() }?.let {
                images += RemoteImage(Links.upgradeTwitterImageUrl(it), "$author #${idx + 1}")
            }
        }
        if (images.isEmpty()) {
            media.optJSONArray("all").forEachObject { idx, m ->
                val isPhoto = m.optString("type") == "photo"
                val url = if (isPhoto) m.optString("url") else m.optString("thumbnail_url")
                if (url.isNotBlank()) {
                    images += RemoteImage(
                        Links.upgradeTwitterImageUrl(url),
                        if (isPhoto) "$author #${idx + 1}" else "$author frame #${idx + 1}",
                    )
                }
            }
        }
        return images.takeIf { it.isNotEmpty() }?.let { ResolvedLink(author, it) }
    }

    private fun resolveWithSyndication(id: String): ResolvedLink? {
        val body = fetch(
            "https://cdn.syndication.twimg.com/tweet-result?id=$id&lang=en&token=a",
            "application/json",
            MAX_HTML_BYTES,
        ).body
        val json = JSONObject(String(body))
        val author = json.optJSONObject("user")?.optString("screen_name")?.takeIf { it.isNotBlank() }
            ?.let { "@$it" } ?: "Post $id"
        val images = mutableListOf<RemoteImage>()
        json.optJSONArray("photos").forEachObject { idx, p ->
            p.optString("url").takeIf { it.isNotBlank() }?.let {
                images += RemoteImage(Links.upgradeTwitterImageUrl(it), "$author #${idx + 1}")
            }
        }
        if (images.isEmpty()) {
            json.optJSONArray("mediaDetails").forEachObject { idx, m ->
                m.optString("media_url_https").takeIf { it.isNotBlank() }?.let {
                    images += RemoteImage(Links.upgradeTwitterImageUrl(it), "$author #${idx + 1}")
                }
            }
        }
        return images.takeIf { it.isNotEmpty() }?.let { ResolvedLink(author, it) }
    }

    private class Fetched(val body: ByteArray, val contentType: String, val finalUrl: String)

    private fun fetch(url: String, accept: String, limit: Int): Fetched {
        var current = URL(url)
        repeat(6) {
            if (current.protocol != "https" && current.protocol != "http") {
                throw IOException("Only http and https links are supported.")
            }
            val conn = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: throw IOException("Broken redirect.")
                    current = URL(current, location)
                    return@repeat
                }
                if (code !in 200..299) throw IOException("Server responded with HTTP $code.")
                if (conn.contentLengthLong > limit) throw IOException("Image is too large (25 MB limit).")
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() > limit) throw IOException("Image is too large (25 MB limit).")
                    }
                }
                return Fetched(out.toByteArray(), (conn.contentType ?: "").lowercase(), current.toString())
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Too many redirects.")
    }

    private fun findMetaImage(html: String, baseUrl: String): String? {
        val metaTag = Regex("""<meta\s[^>]*>""", RegexOption.IGNORE_CASE)
        val candidates = listOf("og:image:secure_url", "og:image", "twitter:image", "twitter:image:src")
        val tags = metaTag.findAll(html).map { it.value }.toList()
        for (key in candidates) {
            for (tag in tags) {
                val prop = attr(tag, "property") ?: attr(tag, "name") ?: continue
                if (!prop.equals(key, ignoreCase = true)) continue
                val content = attr(tag, "content")?.replace("&amp;", "&") ?: continue
                return runCatching { URL(URL(baseUrl), content).toString() }.getOrNull()
            }
        }
        return null
    }

    private fun attr(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE).find(tag)
            ?.let { it.groupValues[2].ifEmpty { it.groupValues[3] } }
}

private inline fun JSONArray?.forEachObject(block: (Int, JSONObject) -> Unit) {
    if (this == null) return
    for (i in 0 until length()) optJSONObject(i)?.let { block(i, it) }
}
