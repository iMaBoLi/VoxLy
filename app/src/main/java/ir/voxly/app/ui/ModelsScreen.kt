package ir.voxly.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import ir.voxly.app.models.Catalog
import ir.voxly.app.models.Model

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ModelsScreen(vm: MainViewModel, padding: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = Catalog.models.filter { model -> model.languages.any { query in it.title || it.code.startsWith(query, true) } }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp)) {
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search languages") }, singleLine = true)
        }
        items(shown, key = Model::id) { model ->
            val installed = model.id in vm.installed
            val progress = vm.downloads[model.id]
            Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(model.languages.joinToString(", ") { it.title }, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (installed) "Installed" else megabytes(model.asset.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            progress != null -> IconButton(onClick = { vm.cancelDownload(model) }) { Icon(Icons.Rounded.Close, "Cancel download") }
                            installed -> IconButton(enabled = vm.recording == Recording.Idle, onClick = { vm.delete(model) }) {
                                Icon(Icons.Rounded.Delete, "Delete model")
                            }
                            else -> IconButton(onClick = { vm.download(model) }) { Icon(Icons.Rounded.Download, "Download model") }
                        }
                    }
                    if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    if (installed) {
                        androidx.compose.foundation.layout.FlowRow {
                            for (language in model.languages) {
                                FilterChip(
                                    selected = vm.settings.modelId == model.id && vm.settings.lang == language.code,
                                    onClick = { vm.select(model, language.code) },
                                    label = { Text(language.title) },
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
