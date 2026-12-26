package net.mypapit.mobile.myrepeater.data.news

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.newsStore by preferencesDataStore(name = "news")

/** Which posts the user has read, in the popup or on the News screen. Kept on this phone only. */
class SeenNews(private val context: Context) {

    val ids: Flow<Set<String>> = context.newsStore.data.map { it[SEEN].orEmpty() }

    /** Replaces the whole set, so posts that have left the feed are forgotten. */
    suspend fun set(items: List<NewsItem>) {
        context.newsStore.edit { prefs -> prefs[SEEN] = items.map { it.id }.toSet() }
    }

    /** Marks only [read], leaving the other posts in the feed as they are. */
    suspend fun add(read: NewsItem, items: List<NewsItem>) {
        context.newsStore.edit { prefs ->
            prefs[SEEN] = UnreadNews.afterReading(read, items, prefs[SEEN].orEmpty())
        }
    }

    private companion object {
        val SEEN = stringSetPreferencesKey("seen")
    }
}
