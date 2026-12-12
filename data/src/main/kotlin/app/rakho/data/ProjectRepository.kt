package app.rakho.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import app.rakho.domain.model.Timeline
import kotlinx.coroutines.flow.Flow

/** Result of saving an edit. The UI shows "Saved locally" only for [Saved]. */
sealed interface SaveResult {
    data class Saved(val revisionId: Long, val number: Int) : SaveResult

    /** Another writer committed first; reload and re-apply. Nothing was written. */
    data class Conflict(val currentRevisionId: Long?) : SaveResult

    data object ProjectMissing : SaveResult

    /** The write failed (e.g. disk full). Nothing was committed; keep the edit in memory and offer retry. */
    data class Failed(val cause: Throwable) : SaveResult
}

data class Draft(val project: ProjectEntity, val revision: RevisionEntity, val timeline: Timeline)

class ProjectRepository(
    private val db: RakhoDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val projects = db.projects()
    private val revisions = db.revisions()

    fun observeProjects(query: String = "", includeArchived: Boolean = false): Flow<List<ProjectSummary>> =
        projects.observeSummaries(query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"), includeArchived)

    fun observeHistory(projectId: String): Flow<List<RevisionEntity>> = revisions.observeHistory(projectId)

    /** Creates a project and its first revision in one transaction. */
    suspend fun create(id: String, name: String, timeline: Timeline): Draft = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val now = clock()
            projects.insert(ProjectEntity(id, name, now, now, currentRevisionId = null))
            val rev = RevisionEntity(projectId = id, number = 1, parentRevisionId = null, timelineSchema = TimelineCodec.CURRENT,
                timelineJson = TimelineCodec.encode(timeline), createdAtMs = now, label = "created")
            val revId = revisions.insert(rev)
            check(projects.advance(id, null, revId, now) == 1)
            Draft(projects.get(id)!!, rev.copy(id = revId), timeline)
        }
    }

    suspend fun load(projectId: String): Draft? {
        val project = projects.get(projectId) ?: return null
        val rev = project.currentRevisionId?.let { revisions.get(it) } ?: return null
        return Draft(project, rev, TimelineCodec.decode(rev.timelineSchema, rev.timelineJson))
    }

    suspend fun loadRevision(revisionId: Long): Pair<RevisionEntity, Timeline>? =
        revisions.get(revisionId)?.let { it to TimelineCodec.decode(it.timelineSchema, it.timelineJson) }

    /**
     * Commits [timeline] as a new revision on top of [expectedRevisionId]. The revision insert
     * and the project pointer move happen in one transaction: either both are durable or
     * neither is.
     */
    suspend fun commit(projectId: String, expectedRevisionId: Long, timeline: Timeline, label: String): SaveResult = try {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val project = projects.get(projectId) ?: return@immediateTransaction SaveResult.ProjectMissing
                if (project.currentRevisionId != expectedRevisionId) {
                    return@immediateTransaction SaveResult.Conflict(project.currentRevisionId)
                }
                val now = clock()
                val number = revisions.maxNumber(projectId) + 1
                val id = revisions.insert(
                    RevisionEntity(projectId = projectId, number = number, parentRevisionId = expectedRevisionId,
                        timelineSchema = TimelineCodec.CURRENT, timelineJson = TimelineCodec.encode(timeline),
                        createdAtMs = now, label = label),
                )
                check(projects.advance(projectId, expectedRevisionId, id, now) == 1)
                SaveResult.Saved(id, number)
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        SaveResult.Failed(e)
    }

    /** Restores an old revision as a new, separate draft. The original project is untouched. */
    suspend fun restoreCopy(revisionId: Long, newProjectId: String, name: String): Draft? {
        val (_, timeline) = loadRevision(revisionId) ?: return null
        return create(newProjectId, name, timeline)
    }

    suspend fun rename(projectId: String, name: String): Boolean = projects.rename(projectId, name.trim(), clock()) == 1

    suspend fun setArchived(projectId: String, archived: Boolean): Boolean = projects.setArchived(projectId, archived, clock()) == 1

    /** Keeps the newest [keep] revisions plus any revision that is current or referenced by an export. */
    suspend fun pruneHistory(projectId: String, keep: Int): Int {
        require(keep >= 1)
        return revisions.prune(projectId, keep)
    }

    /**
     * Deletes a draft and its history. Refused while an export of it can still be resumed;
     * finished exports in the gallery are separate files and are not affected.
     */
    suspend fun delete(projectId: String): Boolean = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            if (db.exports().unfinished().any { it.projectId == projectId }) false
            else projects.delete(projectId) == 1
        }
    }
}
