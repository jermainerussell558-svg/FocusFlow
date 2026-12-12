package com.example.focusflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.focusflow.sync.SyncManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(vm: AuthViewModel = viewModel()) {
    val user by vm.user.collectAsState()
    val busy by vm.busy.collectAsState()
    val message by vm.message.collectAsState()
    val sync by SyncManager.state.collectAsState()
    val context = LocalContext.current   // the Activity: the account picker needs it

    Scaffold(topBar = { TopAppBar(title = { Text("Account") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val u = user
            if (u == null) {
                Text("Sign in to back up your tasks and sync them across devices.")
                Button(onClick = { vm.signIn(context) }, enabled = !busy) {
                    Text(if (busy) "Signing in..." else "Sign in with Google")
                }
            } else {
                Text(u.displayName ?: "Signed in", style = MaterialTheme.typography.titleLarge)
                Text(u.email ?: "", style = MaterialTheme.typography.bodyLarge)

                // Cloud sync status
                val status = when {
                    sync.syncing -> "Syncing..."
                    sync.error != null -> "Sync failed: ${sync.error}"
                    sync.lastSyncedAt != null -> "Last synced " + Instant.ofEpochMilli(sync.lastSyncedAt!!)
                        .atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
                    else -> "Not synced yet"
                }
                Text(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (sync.error != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (sync.localOnly > 0) {
                    Text(
                        "${sync.localOnly} task(s) on this phone were made before you signed in, so they are not uploaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { SyncManager.uploadExisting(context) }, enabled = !sync.syncing) {
                        Text("Upload them")
                    }
                }
                Button(onClick = { SyncManager.requestSync(context) }, enabled = !sync.syncing) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync now")
                }
                OutlinedButton(onClick = { vm.signOut(context) }) { Text("Sign out") }
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
