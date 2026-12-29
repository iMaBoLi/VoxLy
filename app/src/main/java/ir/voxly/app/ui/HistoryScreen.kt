package ir.voxly.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording

@Composable
fun HistoryScreen(vm: MainViewModel, padding: PaddingValues, openHome: () -> Unit) {
    val context = LocalContext.current
    if (vm.history.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { Text("Each recording is kept here after you stop.") }
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = vm.history.filter { it.text.contains(query.trim(), ignoreCase = true) }.sortedByDescending { it.pinned }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search history") }, singleLine = true)
        }
        items(shown) { entry ->
            Card(
                onClick = {
                    if (vm.recording == Recording.Idle) {
                        vm.text = entry.text
                        openHome()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp)) {
                    Text(
                        entry.text,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            DateUtils.getRelativeTimeSpanString(entry.time).toString(),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { vm.saveHistory(vm.history.map { if (it == entry) it.copy(pinned = !it.pinned) else it }) }) {
                            Icon(
                                Icons.Rounded.Star,
                                if (entry.pinned) "Unpin" else "Pin",
                                tint = if (entry.pinned) VoiceViolet else MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        IconButton(onClick = { share(context, entry.text) }) { Icon(Icons.Rounded.Share, "Share") }
                        IconButton(onClick = { vm.saveHistory(vm.history - entry) }) { Icon(Icons.Rounded.Delete, "Delete") }
                    }
                }
            }
        }
    }
}
