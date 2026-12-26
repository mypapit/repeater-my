package net.mypapit.mobile.myrepeater.data.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class RssParserTest {

    private fun feed(items: String, prolog: String = """<?xml version="1.0" encoding="UTF-8"?>""") = """
        $prolog
        <rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom"
             xmlns:content="http://purl.org/rss/1.0/modules/content/">
          <channel>
            <title>Channel title</title>
            <link>https://example.org/</link>
            <image><title>Image title</title></image>
            $items
          </channel>
        </rss>
    """.trimIndent().trim()

    private fun parse(items: String) = RssParser.parse(feed(items).toByteArray())

    private fun millis(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `an item is read with its title, link, date and text`() {
        val item = parse(
            """<item><title>Update &amp; fixes</title><link>https://example.org/1</link>
               <guid isPermaLink="false">post-1</guid>
               <pubDate>Sat, 26 Dec 2026 18:30:00 +0800</pubDate>
               <description><![CDATA[<p>Hello</p>]]></description></item>""",
        ).single()
        assertEquals(
            NewsItem("post-1", "Update & fixes", "https://example.org/1", millis("2026-12-26T10:30:00Z"), "<p>Hello</p>"),
            item,
        )
    }

    @Test
    fun `an atom link does not replace the item's own link`() {
        val item = parse(
            """<item><title>A</title><link>https://example.org/1</link>
               <atom:link href="https://example.org/feed"/></item>""",
        ).single()
        assertEquals("https://example.org/1", item.link)
    }

    @Test
    fun `the full text is used rather than a description`() {
        val item = parse("<item><title>A</title><description>Short</description><content:encoded>Full</content:encoded></item>").single()
        assertEquals("Full", item.html)
    }

    @Test
    fun `newest comes first and undated items go last`() {
        val titles = parse(
            """<item><title>undated</title></item>
               <item><title>old</title><pubDate>01 Jan 2026 00:00 GMT</pubDate></item>
               <item><title>new</title><pubDate>02 Jan 2026 00:00 GMT</pubDate></item>""",
        ).map { it.title }
        assertEquals(listOf("new", "old", "undated"), titles)
    }

    @Test
    fun `only web links are kept`() {
        assertNull(parse("<item><title>A</title><link>intent://x#Intent;end</link></item>").single().link)
    }

    @Test
    fun `a permalink guid stands in for a missing link`() {
        assertEquals("https://example.org/9", parse("<item><title>A</title><guid>https://example.org/9</guid></item>").single().link)
        assertNull(
            parse("""<item><title>A</title><guid isPermaLink="false">https://example.org/9</guid></item>""").single().link,
        )
    }

    @Test
    fun `repeated and empty items are dropped`() {
        assertEquals(1, parse("<item><guid>a</guid><title>A</title></item><item><guid>a</guid><title>A</title></item><item/>").size)
    }

    @Test
    fun `a feed without posts is valid`() {
        assertEquals(emptyList<NewsItem>(), parse(""))
    }

    @Test
    fun `the encoding named in the feed is respected`() {
        val xml = feed("<item><title>Caf\u00e9</title></item>", """<?xml version="1.0" encoding="ISO-8859-1"?>""")
        assertEquals("Caf\u00e9", RssParser.parse(xml.toByteArray(Charsets.ISO_8859_1)).single().title)
    }

    @Test
    fun `anything that is not RSS is refused`() {
        for (text in listOf("", "Service Unavailable", "<html><body/></html>", "<rss><channel>")) {
            assertThrows(NewsFormatException::class.java) { RssParser.parse(text.toByteArray()) }
        }
    }

    @Test
    fun `a document type is refused`() {
        val xml = feed("<item><title>&x;</title></item>", """<!DOCTYPE rss [<!ENTITY x "y">]>""")
        assertThrows(NewsFormatException::class.java) { RssParser.parse(xml.toByteArray()) }
    }

    @Test
    fun `dates are read in the forms feeds use`() {
        val expected = millis("2026-01-02T03:04:00Z")
        for (text in listOf(
            "Fri, 02 Jan 2026 03:04:00 GMT",
            "Mon, 2 Jan 2026 03:04:00 +0000", // wrong weekday
            "2 Jan 26 03:04 UT",
            "Fri, 02 Jan 2026 11:04:00 +0800",
            "Fri, 02 Jan 2026 11:04:00 MYT",
        )) {
            assertEquals(text, expected, RssParser.parseDate(text))
        }
        assertNull(RssParser.parseDate("2026-01-02"))
        assertNull(RssParser.parseDate("32 Jan 2026 00:00 GMT"))
    }
}
