@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ir.voxly.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ir.voxly.app.MainViewModel
import ir.voxly.app.Recording
import ir.voxly.app.models.Catalog
import ir.voxly.app.models.Model

@Composable
fun ModelsScreen(vm: MainViewModel, padding: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = Catalog.models.filter { model ->
        model.languages.any { it.title.contains(query.trim(), ignoreCase = true) || it.code.startsWith(query.trim(), true) }
    }
    val (mine, others) = shown.partition { it.id in vm.installed }
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SearchField(query, { query = it }, "Search languages") }
        if (mine.isNotEmpty()) item { SectionTitle("On this phone") }
        items(mine, key = Model::id) { ModelCard(vm, it, Modifier.animateItem()) }
        if (others.isNotEmpty()) item { SectionTitle("Available to download") }
        items(others, key = Model::id) { ModelCard(vm, it, Modifier.animateItem()) }
    }
}

@Composable
private fun ModelCard(vm: MainViewModel, model: Model, modifier: Modifier) {
    val installed = model.id in vm.installed
    val progress = vm.downloads[model.id]
    val inUse = installed && vm.settings.modelId == model.id
    GlassCard(modifier.fillMaxWidth(), highlight = inUse) {
        Column(Modifier.animateContentSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    Alignment.Center,
                ) {
                    Text(model.languages.first().code.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f)) {
                    Text(model.languages.joinToString(", ") { it.title }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            progress != null -> "Downloading ${(progress * 100).toInt()}% of ${megabytes(model.asset.size)}"
                            inUse -> "In use now"
                            installed -> "Ready, tap a language to use it"
                            else -> megabytes(model.asset.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    progress != null -> RoundIcon(Icons.Rounded.Close, "Cancel download", { vm.cancelDownload(model) }, tint = RecordRed)
                    installed -> RoundIcon(Icons.Rounded.Delete, "Delete model", { vm.delete(model) }, tint = RecordRed, enabled = vm.recording == Recording.Idle)
                    else -> RoundIcon(Icons.Rounded.Download, "Download model", { vm.download(model) }, tint = VoiceCyan)
                }
            }
            if (progress != null) GradientProgress(progress)
            if (installed) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (language in model.languages) {
                        Choice(language.title, inUse && vm.settings.lang == language.code, { vm.select(model, language.code) })
                    }
                }
            }
        }
    }
}
