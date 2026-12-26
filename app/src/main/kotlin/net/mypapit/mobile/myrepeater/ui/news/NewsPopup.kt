package net.mypapit.mobile.myrepeater.ui.news

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.mypapit.mobile.myrepeater.R
import net.mypapit.mobile.myrepeater.data.news.NewsItem

/** The newest post, shown over the app the first time it arrives. Closing it in any way counts as reading it. */
@Composable
fun NewsPopup(item: NewsItem, onClose: () -> Unit, onOpenNews: () -> Unit) {
    val body = remember(item.html) { plainText(item.html) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.title.ifEmpty { stringResource(R.string.news_title) }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.publishedAt != null) NewsDate(item.publishedAt)
                if (body.isNotEmpty()) Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) } },
        dismissButton = { TextButton(onClick = onOpenNews) { Text(stringResource(R.string.news_all)) } },
    )
}
