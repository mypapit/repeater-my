package net.mypapit.mobile.myrepeater.data.news

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

/**
 * One post from the developer.
 *
 * @param id stays the same between downloads, so a post is counted as new only once
 * @param link web page of the post, http or https only, or null when it has none
 * @param publishedAt epoch millis, or null when the feed gives no readable date
 * @param html the post's whole text, which may hold HTML; empty when there is only a title
 */
data class NewsItem(
    val id: String,
    val title: String,
    val link: String?,
    val publishedAt: Long?,
    val html: String,
)

/** The download is not an RSS 2.0 feed. */
class NewsFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Reads the items of an RSS 2.0 feed, newest first. */
object RssParser {
    const val MAX_ITEMS = 30

    /** The feed is passed as bytes so that the encoding named in the XML itself is respected. */
    fun parse(feed: ByteArray): List<NewsItem> {
        val handler = Handler()
        try {
            val reader = SAXParserFactory.newInstance()
                .apply { isNamespaceAware = true }
                .newSAXParser()
                .xmlReader
            reader.contentHandler = handler
            reader.errorHandler = handler
            reader.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
            reader.parse(InputSource(ByteArrayInputStream(feed)))
        } catch (e: SAXException) {
            throw NewsFormatException("Not a readable feed", e)
        } catch (e: IOException) {
            // Reading from memory cannot fail; this is text that does not match its stated encoding.
            throw NewsFormatException("Not a readable feed", e)
        }
        // Undated posts go last; the sort keeps the feed's own order among equals.
        return handler.items
            .distinctBy { it.id }
            .sortedByDescending { it.publishedAt ?: Long.MIN_VALUE }
            .take(MAX_ITEMS)
    }

    /**
     * Reads the date form RSS uses, such as "Sat, 26 Dec 2026 18:30:00 +0800". The weekday is
     * ignored, because hand-written feeds often get it wrong, and a two-digit year is accepted.
     */
    fun parseDate(text: String): Long? {
        val parts = text.substringAfter(',').trim().split(WHITESPACE)
        if (parts.size != 5) return null
        val (day, month, year, time, zone) = parts
        val fullYear = if (year.length == 2) "20$year" else year
        val offset = when (val name = zone.uppercase(Locale.ROOT)) {
            "GMT", "UT", "UTC", "Z" -> "+0000"
            "MYT" -> "+0800"
            else -> name
        }
        return try {
            OffsetDateTime.parse("$day $month $fullYear $time $offset", RFC_822).toInstant().toEpochMilli()
        } catch (e: DateTimeException) {
            null
        }
    }

    private val WHITESPACE = Regex("\\s+")
    private val RFC_822 = DateTimeFormatter.ofPattern("d MMM yyyy H:mm[:ss] xx", Locale.ENGLISH)

    private const val CONTENT_NS = "http://purl.org/rss/1.0/modules/content/"
    private const val FULL_TEXT = "content:encoded"
    private val ITEM_PATH = listOf("rss", "channel", "item")

    private class Handler : DefaultHandler2() {
        val items = mutableListOf<NewsItem>()

        private val path = ArrayDeque<String>()
        private val fields = mutableMapOf<String, String>()
        private val text = StringBuilder()
        private var guidIsLink = false

        /** A feed needs no document type, and refusing one rules out entity tricks. */
        override fun startDTD(name: String?, publicId: String?, systemId: String?) {
            throw SAXException("Document type not allowed")
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            if (path.isEmpty() && localName != "rss") throw SAXException("Not an RSS feed")
            // Only RSS's own elements and the full text are wanted; others, such as atom:link, share names.
            path.addLast(
                when {
                    uri.isEmpty() -> localName
                    uri == CONTENT_NS && localName == "encoded" -> FULL_TEXT
                    else -> "{$uri}$localName"
                },
            )
            if (path == ITEM_PATH) {
                fields.clear()
                guidIsLink = false
            } else if (inItemField()) {
                text.clear()
                if (path.last() == "guid") guidIsLink = attributes.getValue("isPermaLink") != "false"
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (path.size > ITEM_PATH.size) text.appendRange(ch, start, start + length)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            if (path == ITEM_PATH) {
                buildItem()?.let(items::add)
            } else if (inItemField()) {
                fields[path.last()] = text.toString().trim()
            }
            path.removeLast()
        }

        private fun inItemField() = path.size == ITEM_PATH.size + 1 && path.subList(0, ITEM_PATH.size) == ITEM_PATH

        private fun field(name: String) = fields[name]?.takeIf { it.isNotEmpty() }

        private fun buildItem(): NewsItem? {
            val title = field("title")
            val html = field(FULL_TEXT) ?: field("description")
            if (title == null && html == null) return null
            val guid = field("guid")
            val link = webLink(field("link")) ?: webLink(guid.takeIf { guidIsLink })
            return NewsItem(
                id = guid ?: link ?: "${title ?: html}|${field("pubDate").orEmpty()}",
                title = title.orEmpty(),
                link = link,
                publishedAt = field("pubDate")?.let(::parseDate),
                html = html.orEmpty(),
            )
        }

        /** Only web pages are opened, never other kinds of link that could start another app. */
        private fun webLink(url: String?): String? =
            url?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
    }
}
