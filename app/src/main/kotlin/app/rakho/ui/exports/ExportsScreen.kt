package app.rakho.ui.exports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rakho.AppGraph
import app.rakho.R
import app.rakho.data.ExportListing
import app.rakho.domain.render.OutputProfile
import androidx.compose.ui.text.style.TextOverflow
import app.rakho.domain.export.JobState
import app.rakho.ui.theme.Rakho
import java.text.DateFormat
import java.util.Date

private enum class Filter(val label: Int, val states: Set<JobState>?) {
    ALL(R.string.filter_all, null),
    ACTIVE(R.string.filter_active, setOf(JobState.QUEUED, JobState.CHECKING, JobState.RENDERING, JobState.ASSEMBLING, JobState.PUBLISHING)),
    ATTENTION(R.string.filter_needs_attention, setOf(JobState.PAUSED, JobState.NEEDS_INPUT, JobState.FAILED)),
    DONE(R.string.filter_completed, setOf(JobState.COMPLETED)),
}

fun stateLabel(state: JobState) = when (state) {
    JobState.QUEUED -> R.string.state_queued
    JobState.CHECKING -> R.string.state_checking
    JobState.RENDERING -> R.string.state_rendering
    JobState.PAUSED -> R.string.state_paused
    JobState.NEEDS_INPUT -> R.string.state_needs_input
    JobState.ASSEMBLING -> R.string.state_assembling
    JobState.PUBLISHING -> R.string.state_publishing
    JobState.COMPLETED -> R.string.state_completed
    JobState.FAILED -> R.string.state_failed
    JobState.CANCELLED -> R.string.state_cancelled
}

/** Screen 20: every job appears once, filtered by status; the filter survives rotation. */
@Composable
fun ExportsScreen(graph: AppGraph, onOpen: (String) -> Unit) {
    val jobs by remember { graph.exports.observeAll() }.collectAsStateWithLifecycle(initialValue = null)
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in Filter.entries) FilterChip(filter == f, { filter = f }, label = { Text(stringResource(f.label)) })
        }
        val shown = jobs.orEmpty().filter { filter.states == null || it.job.state in filter.states!! }
        if (jobs != null && jobs!!.isEmpty()) Text(stringResource(R.string.exports_empty), color = Rakho.Muted)
        LazyColumn {
            items(shown, key = { it.job.id }) { e -> JobRow(e) { onOpen(e.job.id) } }
        }
    }
}

@Composable
private fun JobRow(export: ExportListing, onClick: () -> Unit) {
    val job = export.job
    val profile = export.profile
    // "1080p · Smaller file · Dec 1, 2026, 10:30 AM"
    val details = listOfNotNull(
        "${minOf(profile.width, profile.height)}p",
        if (profile.videoMime == OutputProfile.HEVC) stringResource(R.string.export_smaller) else null,
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(job.updatedAtMs)),
    ).joinToString(" · ")
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(export.projectName, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(details, color = Rakho.Muted,
                style = MaterialTheme.typography.bodyMedium)
        }
        val color = when (job.state) {
            JobState.COMPLETED -> Rakho.Action
            JobState.FAILED, JobState.NEEDS_INPUT, JobState.PAUSED -> Rakho.Warning
            else -> Rakho.Text
        }
        Text(stringResource(stateLabel(job.state)), color = color, style = MaterialTheme.typography.labelMedium)
    }
}
