package ir.voxly.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import ir.voxly.app.platform.share

@Composable
fun HistoryScreen(vm: MainViewModel, padding: PaddingValues, openHome: () -> Unit) {
    if (vm.history.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                VoxLogo(Modifier.size(96.dp))
                Text("Each recording is kept here after you stop.", textAlign = TextAlign.Center)
                GradientButton("Start speaking", openHome)
            }
        }
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = vm.history.filter { it.text.contains(query.trim(), ignoreCase = true) }.sortedByDescending { it.pinned }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SearchField(query, { query = it }, "Search recent texts") }
        items(shown) { entry ->
            GlassCard(
                Modifier.animateItem().fillMaxWidth().pressable {
                    if (vm.recording == Recording.Idle) {
                        vm.text = entry.text
                        openHome()
                    }
                },
                highlight = entry.pinned,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        entry.text,
                        Modifier.fillMaxWidth(),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    )
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(
                            ago(entry.time),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        RoundIcon(
                            Icons.Rounded.Star, if (entry.pinned) "Unpin" else "Pin",
                            { vm.saveHistory(vm.history.map { if (it == entry) it.copy(pinned = !it.pinned) else it }) },
                            tint = if (entry.pinned) VoiceViolet else MaterialTheme.colorScheme.outlineVariant, size = 40.dp,
                        )
                        RoundIcon(Icons.Rounded.Share, "Share", { share(entry.text) }, tint = VoiceCyan, size = 40.dp)
                        RoundIcon(Icons.Rounded.Delete, "Delete", { vm.saveHistory(vm.history - entry) }, tint = RecordRed, size = 40.dp)
                    }
                }
            }
        }
    }
}

private fun ago(time: Long): String {
    val minutes = (System.currentTimeMillis() - time) / 60_000
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} days ago"
    }
}
