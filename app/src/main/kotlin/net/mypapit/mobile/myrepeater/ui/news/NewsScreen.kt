package net.mypapit.mobile.myrepeater.ui.news

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import net.mypapit.mobile.myrepeater.R
import net.mypapit.mobile.myrepeater.data.news.NewsItem
import net.mypapit.mobile.myrepeater.ui.DateFormats
import net.mypapit.mobile.myrepeater.ui.screenInsets
import net.mypapit.mobile.myrepeater.ui.topBarInsets

/** @param failed the last check did not work, so [items] may be out of date */
data class NewsState(
    val items: List<NewsItem> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

/** Posts from the developer, newest first. Full posts open in the browser. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(state: NewsState, onOpen: () -> Unit, onSeen: () -> Unit, onRetry: () -> Unit, onBack: () -> Unit) {
    LaunchedEffect(Unit) { onOpen() }
    LaunchedEffect(state.items) { if (state.items.isNotEmpty()) onSeen() }

    Scaffold(
        contentWindowInsets = screenInsets,
        topBar = {
            TopAppBar(
                windowInsets = topBarInsets,
                title = { Text(stringResource(R.string.news_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(direction) + 16.dp,
                end = padding.calculateEndPadding(direction) + 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state.loading -> item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.failed -> item(key = "failed") {
                    Column {
                        Note(stringResource(if (state.items.isEmpty()) R.string.news_failed else R.string.news_stale))
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.sync_retry)) }
                    }
                }
                state.items.isEmpty() -> item(key = "empty") { Note(stringResource(R.string.news_empty)) }
            }
            items(state.items, key = { "news:${it.id}" }) { NewsCard(it) }
        }
    }
}

@Composable
private fun NewsCard(item: NewsItem) {
    val uriHandler = LocalUriHandler.current
    val body = remember(item.html) { plainText(item.html) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.title.isNotEmpty()) Text(item.title, style = MaterialTheme.typography.titleMedium)
            if (item.publishedAt != null) {
                val use24Hour = DateFormat.is24HourFormat(LocalContext.current)
                Text(
                    text = remember(item.publishedAt, use24Hour) {
                        DateFormats.malaysiaDateTime(item.publishedAt, use24Hour)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (body.isNotEmpty()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    // Without a page to open, the whole text has to be readable here.
                    maxLines = if (item.link != null) SUMMARY_LINES else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.link != null) {
                // A phone with no browser throws here; there is nothing useful to do about it.
                TextButton(onClick = { runCatching { uriHandler.openUri(item.link) } }) {
                    Text(stringResource(R.string.news_read_more))
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val SUMMARY_LINES = 8

/** Feed text is usually HTML. Pictures are not downloaded, so their placeholder is dropped. */
private fun plainText(html: String): String =
    HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().replace("\uFFFC", "").trim()
