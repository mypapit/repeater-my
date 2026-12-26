package net.mypapit.mobile.myrepeater.data.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnreadNewsTest {

    private fun item(id: String) = NewsItem(id, "Title $id", null, null, "")

    private val new = item("new")
    private val old = item("old")

    @Test
    fun `the newest post pops up until it is read`() {
        assertEquals(new, UnreadNews.popup(listOf(new, old), emptySet()))
        val seen = UnreadNews.afterReading(new, listOf(new, old), emptySet())
        assertNull(UnreadNews.popup(listOf(new, old), seen))
    }

    @Test
    fun `a later post pops up again`() {
        assertEquals(new, UnreadNews.popup(listOf(new, old), setOf("old")))
    }

    @Test
    fun `reading the popup leaves older posts unread and forgets posts gone from the feed`() {
        assertEquals(setOf("new"), UnreadNews.afterReading(new, listOf(new, old), setOf("gone")))
    }

    @Test
    fun `an empty feed has nothing to pop up`() {
        assertNull(UnreadNews.popup(emptyList(), emptySet()))
    }
}
