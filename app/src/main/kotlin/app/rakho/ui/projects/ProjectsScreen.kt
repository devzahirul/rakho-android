package app.rakho.ui.projects

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rakho.AppGraph
import app.rakho.R
import app.rakho.data.ProjectSummary
import app.rakho.ui.studio.ProjectRow
import app.rakho.ui.theme.Rakho
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.UUID

/** Screens 21–22: search, archive, delete and version history. Search survives rotation and tab switches. */
@Composable
fun ProjectsScreen(graph: AppGraph, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var archived by rememberSaveable { mutableStateOf(false) }
    val projects by remember(query, archived) { graph.projects.observeProjects(query, archived) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var historyFor by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<ProjectSummary?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val blocked = stringResource(R.string.delete_blocked)

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.projects_search)) },
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
        FilterChip(archived, { archived = !archived }, label = { Text(stringResource(R.string.projects_show_archived)) })
        message?.let { Text(it, color = Rakho.Warning, modifier = Modifier.padding(vertical = 4.dp)) }
        if (projects.isEmpty() && query.isNotEmpty()) {
            Text(stringResource(R.string.projects_no_match, query), color = Rakho.Muted, modifier = Modifier.padding(top = 24.dp))
        }
        LazyColumn {
            items(projects, key = { it.id }) { p ->
                ProjectRow(p, onClick = { onOpen(p.id) }) {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = p.name) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.history)) }, { menu = false; historyFor = p.id })
                        DropdownMenuItem({ Text(stringResource(if (p.archived) R.string.unarchive else R.string.archive)) },
                            { menu = false; scope.launch { graph.projects.setArchived(p.id, !p.archived) } })
                        DropdownMenuItem({ Text(stringResource(R.string.delete)) }, { menu = false; confirmDelete = p })
                    }
                }
            }
        }
    }
    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            text = { Text(stringResource(R.string.delete_confirm)) },
            confirmButton = {
                TextButton({
                    confirmDelete = null
                    scope.launch { if (!graph.projects.delete(p.id)) message = blocked }
                }) { Text(stringResource(R.string.delete), color = Rakho.Warning) }
            },
            dismissButton = { TextButton({ confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    historyFor?.let { id -> HistoryDialog(graph, id, onDismiss = { historyFor = null }, onRestored = { historyFor = null; onOpen(it) }) }
}

/** Screen 22: restoring creates a separate draft; the current one is untouched. */
@Composable
private fun HistoryDialog(graph: AppGraph, projectId: String, onDismiss: () -> Unit, onRestored: (String) -> Unit) {
    val revisions by remember(projectId) { graph.projects.observeHistory(projectId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val name by remember(projectId) { graph.database.projects().observe(projectId) }.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val restoredName = stringResource(R.string.restored_name, name?.name ?: "")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history)) },
        text = {
            LazyColumn {
                items(revisions, key = { it.id }) { r ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.revision_label, r.number,
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(r.createdAtMs))),
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton({
                            scope.launch {
                                val id = UUID.randomUUID().toString()
                                graph.projects.restoreCopy(r.id, id, restoredName)?.let { onRestored(id) }
                            }
                        }) { Text(stringResource(R.string.restore_copy)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.done)) } },
    )
}
