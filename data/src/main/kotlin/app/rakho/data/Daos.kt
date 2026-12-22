package app.rakho.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val archived: Boolean,
    val currentRevisionId: Long?,
    val revisionCount: Int,
)

@Dao
interface ProjectDao {
    @Insert
    suspend fun insert(project: ProjectEntity)

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun get(id: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id")
    fun observe(id: String): Flow<ProjectEntity?>

    @Query(
        """
        SELECT p.id, p.name, p.updatedAtMs, p.archived, p.currentRevisionId,
               (SELECT COUNT(*) FROM revisions r WHERE r.projectId = p.id) AS revisionCount
        FROM projects p
        WHERE (:includeArchived OR p.archived = 0)
          AND (:query = '' OR p.name LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY p.updatedAtMs DESC
        """,
    )
    fun observeSummaries(query: String, includeArchived: Boolean): Flow<List<ProjectSummary>>

    /** Advances the current revision only if nobody else committed first (optimistic concurrency). */
    @Query(
        """
        UPDATE projects SET currentRevisionId = :newRevision, updatedAtMs = :nowMs
        WHERE id = :projectId AND currentRevisionId IS :expectedRevision
        """,
    )
    suspend fun advance(projectId: String, expectedRevision: Long?, newRevision: Long, nowMs: Long): Int

    @Query("UPDATE projects SET name = :name, updatedAtMs = :nowMs WHERE id = :id")
    suspend fun rename(id: String, name: String, nowMs: Long): Int

    @Query("UPDATE projects SET archived = :archived, updatedAtMs = :nowMs WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, nowMs: Long): Int

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String): Int
}

@Dao
interface RevisionDao {
    @Insert
    suspend fun insert(revision: RevisionEntity): Long

    @Query("SELECT * FROM revisions WHERE id = :id")
    suspend fun get(id: Long): RevisionEntity?

    @Query("SELECT COALESCE(MAX(number), 0) FROM revisions WHERE projectId = :projectId")
    suspend fun maxNumber(projectId: String): Int

    @Query("SELECT * FROM revisions WHERE projectId = :projectId ORDER BY number DESC")
    fun observeHistory(projectId: String): Flow<List<RevisionEntity>>

    /**
     * Deletes old revisions beyond the newest [keep], except the current revision and any
     * revision an export job still references. Returns the number deleted.
     */
    @Query(
        """
        DELETE FROM revisions
        WHERE projectId = :projectId
          AND number <= (SELECT COALESCE(MAX(number), 0) FROM revisions WHERE projectId = :projectId) - :keep
          AND id NOT IN (SELECT currentRevisionId FROM projects WHERE id = :projectId AND currentRevisionId IS NOT NULL)
          AND id NOT IN (SELECT revisionId FROM export_jobs)
        """,
    )
    suspend fun prune(projectId: String, keep: Int): Int
}

@Dao
interface SourceDao {
    @Upsert
    suspend fun upsert(source: SourceEntity)

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun get(id: String): SourceEntity?

    @Query("SELECT * FROM sources WHERE id IN (:ids)")
    suspend fun getAll(ids: Collection<String>): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id IN (:ids)")
    fun observeAll(ids: Collection<String>): Flow<List<SourceEntity>>

    @Query("UPDATE sources SET grant = :grant WHERE id = :id")
    suspend fun setGrant(id: String, grant: GrantState): Int

    @Query("UPDATE sources SET contentDigest = :digest WHERE id = :id")
    suspend fun setDigest(id: String, digest: String): Int
}

@Dao
interface ExportDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(job: ExportJobEntity)

    @Upsert
    suspend fun update(job: ExportJobEntity)

    @Query("SELECT * FROM export_jobs WHERE id = :id")
    suspend fun get(id: String): ExportJobEntity?

    @Query("SELECT * FROM export_jobs WHERE id = :id")
    fun observe(id: String): Flow<ExportJobEntity?>

    /** Every job with its project's name, newest first. */
    @Query("SELECT j.*, p.name AS projectName FROM export_jobs j JOIN projects p ON p.id = j.projectId ORDER BY j.updatedAtMs DESC")
    fun observeAll(): Flow<List<NamedExportJob>>

    /** The job, if any, for this project, revision and profile that is not finished. Makes duplicate taps idempotent. */
    @Query(
        """
        SELECT * FROM export_jobs
        WHERE projectId = :projectId AND revisionId = :revisionId AND profileJson = :profileJson
          AND state NOT IN ('COMPLETED', 'CANCELLED')
        LIMIT 1
        """,
    )
    suspend fun findOpen(projectId: String, revisionId: Long, profileJson: String): ExportJobEntity?

    @Query("SELECT * FROM export_jobs WHERE state IN ('CHECKING', 'RENDERING', 'ASSEMBLING', 'PUBLISHING')")
    suspend fun active(): List<ExportJobEntity>

    @Query("SELECT * FROM export_jobs WHERE state NOT IN ('COMPLETED', 'CANCELLED')")
    suspend fun unfinished(): List<ExportJobEntity>

    /** Claims the lease atomically when it is free, already ours or expired. */
    @Query(
        """
        UPDATE export_jobs SET leaseOwner = :owner, leaseExpiresAtMs = :expiresAtMs
        WHERE id = :jobId AND attemptId = :attemptId
          AND (leaseOwner IS NULL OR leaseOwner = :owner OR leaseExpiresAtMs <= :nowMs)
        """,
    )
    suspend fun claimLease(jobId: String, attemptId: String, owner: String, nowMs: Long, expiresAtMs: Long): Int

    @Query("UPDATE export_jobs SET leaseOwner = NULL, leaseExpiresAtMs = NULL WHERE id = :jobId AND leaseOwner = :owner")
    suspend fun releaseLease(jobId: String, owner: String): Int

    @Query("DELETE FROM export_jobs WHERE id = :id AND state IN ('COMPLETED', 'CANCELLED')")
    suspend fun deleteFinished(id: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSection(section: SectionEntity)

    @Query("SELECT * FROM sections WHERE jobId = :jobId ORDER BY sectionIndex")
    suspend fun sections(jobId: String): List<SectionEntity>

    @Query("DELETE FROM sections WHERE jobId = :jobId AND sectionIndex = :index")
    suspend fun deleteSection(jobId: String, index: Int): Int

    /** File names of every section that belongs to a job which could still be resumed. */
    @Query(
        """
        SELECT s.jobId || '/' || s.fileName FROM sections s JOIN export_jobs j ON j.id = s.jobId
        WHERE j.state NOT IN ('COMPLETED', 'CANCELLED')
        """,
    )
    suspend fun protectedSectionPaths(): List<String>
}
