package app.rakho.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A draft. [currentRevisionId] always points at the latest committed revision. */
@Entity(tableName = "projects", indices = [Index("updatedAtMs")])
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val currentRevisionId: Long?,
    val archived: Boolean = false,
    /** Timeline frame chosen as the project cover on screen 12. */
    val coverFrame: Long? = null,
)

/**
 * An immutable snapshot of a project's timeline. Revisions are append-only; undo and restore
 * create new revisions. A revision referenced by an export job cannot be deleted (RESTRICT).
 */
@Entity(
    tableName = "revisions",
    foreignKeys = [ForeignKey(ProjectEntity::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["projectId", "number"], unique = true)],
)
data class RevisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    /** 1, 2, 3… within the project. */
    val number: Int,
    val parentRevisionId: Long?,
    /** Version of the timeline JSON format, see [TimelineCodec]. */
    val timelineSchema: Int,
    val timelineJson: String,
    val createdAtMs: Long,
    /** Why this revision exists, e.g. "trim", "undo", "restored from 4". */
    val label: String,
)

enum class GrantState { PERSISTED, TEMPORARY, REVOKED, MISSING, UNAVAILABLE_OFFLINE }

/** A media file the user selected. URIs and names stay on the device and never enter diagnostics. */
@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: String,
    val uri: String,
    val displayName: String?,
    val mimeType: String?,
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val videoMime: String?,
    val audioMime: String?,
    val isHdr: Boolean,
    val sizeBytes: Long,
    val contentDigest: String?,
    val grant: GrantState,
    /** App-private copy kept on request, relative to the app's files directory. */
    val privateCopyPath: String? = null,
    val addedAtMs: Long,
)

@Entity(
    tableName = "export_jobs",
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(RevisionEntity::class, ["id"], ["revisionId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("projectId"), Index("revisionId"), Index("state")],
)
data class ExportJobEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val revisionId: Long,
    /** JSON of [app.rakho.domain.render.OutputProfile]. */
    val profileJson: String,
    val rescueEnabled: Boolean,
    val state: String,
    val attemptId: String,
    val attemptNumber: Int,
    val totalFrames: Long,
    val verifiedFrames: Long,
    val failureKind: String?,
    val failureFrame: Long?,
    val failureCode: String?,
    val pauseReason: String?,
    val inputNeed: String?,
    val approvedCompatibilityCopy: Boolean,
    val outputUri: String?,
    val outputBytes: Long?,
    /** JSON of [app.rakho.domain.export.PublishRecord] once publishing has begun. */
    val publishJson: String?,
    val leaseOwner: String?,
    val leaseExpiresAtMs: Long?,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/** A verified, renamed section file. A row exists only after the file is durable. */
@Entity(
    tableName = "sections",
    primaryKeys = ["jobId", "sectionIndex"],
    foreignKeys = [ForeignKey(ExportJobEntity::class, ["id"], ["jobId"], onDelete = ForeignKey.CASCADE)],
)
data class SectionEntity(
    val jobId: String,
    @ColumnInfo(name = "sectionIndex") val index: Int,
    val startFrame: Long,
    val endFrame: Long,
    val digest: String,
    val sha256: String,
    val bytes: Long,
    val codecConfigDigest: String,
    /** File name relative to the job's private section directory. */
    val fileName: String,
    val committedAtMs: Long,
)

/** An export job and the name of the project it exports. */
data class NamedExportJob(@Embedded val job: ExportJobEntity, val projectName: String)
