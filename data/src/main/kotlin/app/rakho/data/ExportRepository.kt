package app.rakho.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import app.rakho.domain.export.ExportJob
import app.rakho.domain.export.FailureKind
import app.rakho.domain.export.InputNeed
import app.rakho.domain.export.JobEvent
import app.rakho.domain.export.JobFailure
import app.rakho.domain.export.JobReducer
import app.rakho.domain.export.JobState
import app.rakho.domain.export.JobUpdate
import app.rakho.domain.export.PauseReason
import app.rakho.domain.export.PublishRecord
import app.rakho.domain.render.CommittedSection
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.time.FrameRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** One export in the Exports list: the job, its project's name and what it makes. */
data class ExportListing(val job: ExportJob, val projectName: String, val profile: OutputProfile)

/** Durable export jobs. Every state change goes through [JobReducer] inside one transaction. */
class ExportRepository(
    private val db: RakhoDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.exports()

    data class Started(val job: ExportJob, val created: Boolean)

    /**
     * Returns the unfinished job for this revision and profile, or creates one. A second tap on
     * Export therefore resumes the same job instead of starting a duplicate.
     */
    suspend fun startOrGet(jobId: String, attemptId: String, projectId: String, revisionId: Long, profile: OutputProfile,
                           totalFrames: Long, rescueEnabled: Boolean): Started = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val profileJson = JSON.encodeToString(OutputProfile.serializer(), profile)
            dao.findOpen(projectId, revisionId, profileJson)?.let { return@immediateTransaction Started(it.toDomain(), false) }
            val now = clock()
            val job = ExportJob(jobId, projectId, revisionId, profile.id, rescueEnabled, attemptId = attemptId,
                totalFrames = totalFrames, updatedAtMs = now)
            dao.insert(job.toEntity(profileJson, publishJson = null, createdAtMs = now))
            Started(job, true)
        }
    }

    suspend fun get(jobId: String): ExportJob? = dao.get(jobId)?.toDomain()

    suspend fun profile(jobId: String): OutputProfile? = dao.get(jobId)?.let { JSON.decodeFromString(OutputProfile.serializer(), it.profileJson) }

    fun observe(jobId: String): Flow<ExportJob?> = dao.observe(jobId).map { it?.toDomain() }

    /** Every job as the Exports list shows it, newest first. */
    fun observeAll(): Flow<List<ExportListing>> = dao.observeAll().map { list ->
        list.map { ExportListing(it.job.toDomain(), it.projectName, JSON.decodeFromString(OutputProfile.serializer(), it.job.profileJson)) }
    }

    suspend fun unfinished(): List<ExportJob> = dao.unfinished().map { it.toDomain() }

    /** Applies [event] atomically. Stale or disallowed events are reported, never written. */
    suspend fun apply(jobId: String, event: JobEvent): JobUpdate = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val entity = dao.get(jobId) ?: return@immediateTransaction JobUpdate.Ignored("no job $jobId")
            val update = JobReducer.apply(entity.toDomain(), event, clock())
            if (update is JobUpdate.Accepted) {
                dao.update(update.job.toEntity(entity.profileJson, entity.publishJson, entity.createdAtMs)
                    .copy(leaseOwner = entity.leaseOwner, leaseExpiresAtMs = entity.leaseExpiresAtMs))
            }
            update
        }
    }

    suspend fun claimLease(jobId: String, attemptId: String, owner: String, durationMs: Long): Boolean {
        val now = clock()
        return dao.claimLease(jobId, attemptId, owner, now, now + durationMs) == 1
    }

    suspend fun releaseLease(jobId: String, owner: String) {
        dao.releaseLease(jobId, owner)
    }

    suspend fun publishRecord(jobId: String): PublishRecord? =
        dao.get(jobId)?.publishJson?.let { JSON.decodeFromString(PublishRecord.serializer(), it) }

    /** Persists publishing progress. Called before each externally visible step. */
    suspend fun savePublishRecord(jobId: String, record: PublishRecord) = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val e = dao.get(jobId) ?: error("no job $jobId")
            dao.update(e.copy(publishJson = JSON.encodeToString(PublishRecord.serializer(), record), updatedAtMs = clock()))
        }
    }

    /** Records a verified section and the job's new verified frame count, only if [attemptId] still owns the job. */
    suspend fun commitSection(jobId: String, attemptId: String, section: CommittedSection, fileName: String): Boolean =
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val e = dao.get(jobId) ?: return@immediateTransaction false
                if (e.attemptId != attemptId) return@immediateTransaction false
                dao.deleteSection(jobId, section.index)
                dao.insertSection(SectionEntity(jobId, section.index, section.range.start, section.range.end, section.digest,
                    section.sha256, section.bytes, section.codecConfigDigest, fileName, clock()))
                true
            }
        }

    suspend fun sections(jobId: String): Map<String, CommittedSection> = dao.sections(jobId).associate {
        it.fileName to CommittedSection(it.index, FrameRange(it.startFrame, it.endFrame), it.digest, it.sha256, it.bytes, it.codecConfigDigest)
    }

    suspend fun dropSection(jobId: String, index: Int) {
        dao.deleteSection(jobId, index)
    }

    /** Job IDs whose files must survive cleanup: every job that is not completed or cancelled. */
    suspend fun protectedJobIds(): Set<String> = dao.unfinished().map { it.id }.toSet()

    suspend fun deleteFinished(jobId: String): Boolean = dao.deleteFinished(jobId) == 1

    companion object {
        val JSON = Json { encodeDefaults = true }
    }
}

internal fun ExportJobEntity.toDomain() = ExportJob(
    id = id, projectId = projectId, revisionId = revisionId,
    profileId = ExportRepository.JSON.decodeFromString(OutputProfile.serializer(), profileJson).id,
    rescueEnabled = rescueEnabled, state = JobState.valueOf(state), attemptId = attemptId, attemptNumber = attemptNumber,
    totalFrames = totalFrames, verifiedFrames = verifiedFrames,
    failure = failureKind?.let { JobFailure(FailureKind.valueOf(it), failureFrame, failureCode) },
    pauseReason = pauseReason?.let(PauseReason::valueOf), inputNeed = inputNeed?.let(InputNeed::valueOf),
    approvedCompatibilityCopy = approvedCompatibilityCopy, outputUri = outputUri, outputBytes = outputBytes, updatedAtMs = updatedAtMs,
)

internal fun ExportJob.toEntity(profileJson: String, publishJson: String?, createdAtMs: Long) = ExportJobEntity(
    id = id, projectId = projectId, revisionId = revisionId, profileJson = profileJson, rescueEnabled = rescueEnabled,
    state = state.name, attemptId = attemptId, attemptNumber = attemptNumber, totalFrames = totalFrames,
    verifiedFrames = verifiedFrames, failureKind = failure?.kind?.name, failureFrame = failure?.frame, failureCode = failure?.code,
    pauseReason = pauseReason?.name, inputNeed = inputNeed?.name, approvedCompatibilityCopy = approvedCompatibilityCopy,
    outputUri = outputUri, outputBytes = outputBytes, publishJson = publishJson, leaseOwner = null, leaseExpiresAtMs = null,
    createdAtMs = createdAtMs, updatedAtMs = updatedAtMs,
)
