package net.mypapit.mobile.myrepeater.data.news

/** Decides which post to pop up, given the ids of the posts already read. */
object UnreadNews {

    /**
     * The newest post, unless it has been read. Older unread posts never pop up:
     * the dot on the bell is enough for them.
     *
     * @param items newest first, as [RssParser] returns them
     */
    fun popup(items: List<NewsItem>, seen: Set<String>): NewsItem? = items.firstOrNull()?.takeIf { it.id !in seen }

    /** [seen] with [read] added, and without posts that have left the feed. */
    fun afterReading(read: NewsItem, items: List<NewsItem>, seen: Set<String>): Set<String> =
        items.map { it.id }.filterTo(mutableSetOf()) { it in seen } + read.id
}
