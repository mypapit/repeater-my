package net.mypapit.mobile.myrepeater.data.news

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * @param items newest first; empty when nothing could be loaded or the feed has no posts
 * @param failed the latest download attempt failed, so [items] are older than wanted (or absent)
 */
data class NewsSnapshot(val items: List<NewsItem>, val failed: Boolean)

/**
 * Downloads the developer's news feed and keeps it on disk.
 *
 * A saved copy younger than [MAX_AGE_MS] is used without touching the network.
 * If a download fails, the last saved copy is used instead. Requests carry
 * nothing about the user or device beyond a generic client name.
 */
class NewsRepository(
    private val http: OkHttpClient,
    cacheDir: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val file = File(cacheDir, "news.xml")

    /** The copy on disk, however old, or null when there is none. */
    suspend fun saved(): List<NewsItem>? = withContext(Dispatchers.IO) { readSaved() }

    suspend fun load(): NewsSnapshot = withContext(Dispatchers.IO) {
        val saved = readSaved()
        if (saved != null && isFresh(file.lastModified(), now())) {
            return@withContext NewsSnapshot(saved, failed = false)
        }
        try {
            NewsSnapshot(download(), failed = false)
        } catch (e: IOException) {
            NewsSnapshot(saved.orEmpty(), failed = true)
        } catch (e: NewsFormatException) {
            NewsSnapshot(saved.orEmpty(), failed = true)
        }
    }

    private fun readSaved(): List<NewsItem>? {
        if (!file.isFile) return null
        return try {
            RssParser.parse(file.readBytes())
        } catch (e: NewsFormatException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    private fun download(): List<NewsItem> {
        val request = Request.Builder().url(URL).header("User-Agent", USER_AGENT).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty response")

            // Read with a hard ceiling in case the server does not state a length.
            val collected = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    collected.write(buffer, 0, read)
                    if (collected.size() > MAX_BYTES) throw IOException("Response too large")
                }
            }
            val bytes = collected.toByteArray()

            // Parse before saving, so a bad download never replaces a good copy.
            val items = RssParser.parse(bytes)
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeBytes(bytes)
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            file.setLastModified(now())
            return items
        }
    }

    companion object {
        /** On the same host and in the same folder as the repeater list. */
        const val URL = "https://api.mypapit.net/repeater/news.xml"
        const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
        private const val MAX_BYTES = 1024 * 1024
        private const val USER_AGENT = "RepeaterMY-Android"

        /** True while a copy saved at [savedAt] is still within the six-hour window. */
        fun isFresh(savedAt: Long, now: Long): Boolean = savedAt > 0 && now - savedAt in 0 until MAX_AGE_MS
    }
}
