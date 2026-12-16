package com.example.focusflow.ui
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.focusflow.data.Task
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun shortDate(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))

// One row used by both the Archive and the Recycle bin.
@Composable
private fun ItemCard(
    title: String, subtitle: String,
    primaryIcon: ImageVector, primaryLabel: String, onPrimary: () -> Unit,
    secondaryIcon: ImageVector, secondaryLabel: String, onSecondary: () -> Unit
) {
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onPrimary) { Icon(primaryIcon, contentDescription = primaryLabel) }
            IconButton(onClick = onSecondary) { Icon(secondaryIcon, contentDescription = secondaryLabel) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(onBack: () -> Unit, vm: TaskViewModel = viewModel()) {
    val items by vm.archived.collectAsState()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.menu_archive)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back)) } }
        )
    }) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.archive_empty))
            }
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(items, key = { it.id }) { t: Task ->
                    ItemCard(
                        title = t.title,
                        subtitle = if (t.isDone) stringResource(R.string.done) else stringResource(R.string.not_done),
                        primaryIcon = Icons.Default.Unarchive, primaryLabel = stringResource(R.string.unarchive), onPrimary = { vm.unarchive(t) },
                        secondaryIcon = Icons.Default.Delete, secondaryLabel = stringResource(R.string.move_to_bin), onSecondary = { vm.delete(t) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(onBack: () -> Unit, vm: TaskViewModel = viewModel()) {
    val items by vm.bin.collectAsState()
    var confirmEmpty by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.recycle_bin)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back)) } },
            actions = { TextButton(onClick = { confirmEmpty = true }, enabled = items.isNotEmpty()) { Text(stringResource(R.string.empty_bin)) } }
        )
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                stringResource(R.string.bin_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.bin_empty)) }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                    items(items, key = { it.id }) { t: Task ->
                        ItemCard(
                            title = t.title,
                            subtitle = stringResource(R.string.deleted_on, shortDate(t.updatedAt)),
                            primaryIcon = Icons.Default.Restore, primaryLabel = stringResource(R.string.restore), onPrimary = { vm.restore(t) },
                            secondaryIcon = Icons.Default.DeleteForever, secondaryLabel = stringResource(R.string.delete_forever), onSecondary = { vm.deleteForever(t) }
                        )
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { confirmEmpty = false },
            title = { Text(stringResource(R.string.empty_bin_q)) },
            text = { Text(stringResource(R.string.empty_bin_msg, items.size)) },
            confirmButton = { TextButton(onClick = { vm.emptyBin(); confirmEmpty = false }) { Text(stringResource(R.string.delete_forever)) } },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
