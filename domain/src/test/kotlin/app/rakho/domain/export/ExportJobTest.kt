package app.rakho.domain.export

import app.rakho.domain.DhakaDiaries
import app.rakho.domain.model.Aspect
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.render.Quality
import app.rakho.domain.render.ReuseReport
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExportJobTest {
    private val job = ExportJob(
        id = "job", projectId = "p", revisionId = 7, profileId = "1080p", rescueEnabled = true,
        attemptId = "a1", totalFrames = 1200,
    )

    private fun ExportJob.on(vararg events: JobEvent): ExportJob = events.fold(this) { j, e ->
        when (val u = JobReducer.apply(j, e, 1)) {
            is JobUpdate.Accepted -> u.job
            is JobUpdate.Ignored -> error("ignored $e: ${u.reason}")
        }
    }

    private fun ignored(j: ExportJob, e: JobEvent) = JobReducer.apply(j, e, 1) is JobUpdate.Ignored

    @Test
    fun `happy path reaches completed with the output recorded`() {
        val done = job.on(
            JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"), JobEvent.SectionVerified("a1", 120),
            JobEvent.SectionVerified("a1", 1200), JobEvent.VideoComplete("a1"), JobEvent.Assembled("a1"),
            JobEvent.Published("a1", "content://media/1", 61_000_000),
        )
        assertThat(done.state).isEqualTo(JobState.COMPLETED)
        assertThat(done.outputUri).isEqualTo("content://media/1")
        assertThat(ignored(done, JobEvent.Cancel("a1"))).isTrue()
    }

    @Test
    fun `every transition outside the table is refused`() {
        val all = JobState.entries
        val allowed = mapOf(
            JobState.QUEUED to setOf(JobState.CHECKING, JobState.CANCELLED),
            JobState.PUBLISHING to setOf(JobState.COMPLETED, JobState.FAILED),
            JobState.COMPLETED to emptySet(),
            JobState.CANCELLED to emptySet(),
        )
        for ((from, to) in allowed) for (s in all) assertThat(JobState.canMove(from, s)).isEqualTo(s in to)
        assertThat(JobState.canMove(JobState.FAILED, JobState.CHECKING)).isTrue()
        assertThat(JobState.canMove(JobState.FAILED, JobState.RENDERING)).isFalse()
    }

    @Test
    fun `callbacks from a superseded attempt are ignored`() {
        val failed = job.on(JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"), JobEvent.SectionVerified("a1", 960),
            JobEvent.Failed("a1", JobFailure(FailureKind.DECODE_ERROR, frame = 1020)))
        val resumed = failed.on(JobEvent.Resume("a1", "a2", approveCopy = true))
        assertThat(resumed.attemptNumber).isEqualTo(2)
        assertThat(resumed.state).isEqualTo(JobState.CHECKING)
        assertThat(resumed.approvedCompatibilityCopy).isTrue()
        assertThat(resumed.verifiedFrames).isEqualTo(960)
        // A late callback from the killed first attempt.
        assertThat(ignored(resumed, JobEvent.SectionVerified("a1", 1080))).isTrue()
        assertThat(ignored(resumed, JobEvent.Failed("a1", JobFailure(FailureKind.UNKNOWN)))).isTrue()
    }

    @Test
    fun `repeated resume taps produce one attempt`() {
        val paused = job.on(JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"), JobEvent.Paused("a1", PauseReason.USER))
        val once = paused.on(JobEvent.Resume("a1", "a2"))
        assertThat(ignored(once, JobEvent.Resume("a1", "a3"))).isTrue() // second tap carries the old attempt
        assertThat(ignored(once, JobEvent.Resume("a2", "a3"))).isTrue() // and the new attempt is already running
    }

    @Test
    fun `cancel is refused once publishing has started`() {
        val publishing = job.on(JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"), JobEvent.VideoComplete("a1"),
            JobEvent.Assembled("a1"))
        assertThat(publishing.state).isEqualTo(JobState.PUBLISHING)
        assertThat(ignored(publishing, JobEvent.Cancel("a1"))).isTrue()
        val rendering = job.on(JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"))
        assertThat(rendering.on(JobEvent.Cancel("a1")).state).isEqualTo(JobState.CANCELLED)
    }

    @Test
    fun `progress never goes backwards or past the end`() {
        val r = job.on(JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"), JobEvent.SectionVerified("a1", 480))
        assertThat(ignored(r, JobEvent.SectionVerified("a1", 360))).isTrue()
        assertThat(ignored(r, JobEvent.SectionVerified("a1", 1201))).isTrue()
    }

    @Test
    fun `lease can be claimed only when free, owned or expired`() {
        val lease = JobLease("job", "a1", "worker-1", expiresAtMs = 1_000)
        assertThat(LeasePolicy.canClaim(null, "w", 0)).isTrue()
        assertThat(LeasePolicy.canClaim(lease, "worker-2", 999)).isFalse()
        assertThat(LeasePolicy.canClaim(lease, "worker-1", 999)).isTrue()
        assertThat(LeasePolicy.canClaim(lease, "worker-2", 1_000)).isTrue()
        val rendering = job.on(JobEvent.BeginChecks("a1"), JobEvent.ChecksPassed("a1"))
        assertThat(LeasePolicy.needsReconciliation(rendering, lease, 2_000)).isTrue()
        assertThat(LeasePolicy.needsReconciliation(rendering, lease, 500)).isFalse()
    }

    @Test
    fun `publishing reconciles to exactly one gallery item`() {
        val r = PublishRecord(expectedSha256 = "abc", expectedBytes = 100)
        assertThat(PublishReconciler.next(r, null)).isEqualTo(PublishAction.CreatePending)
        val pending = r.copy(step = PublishRecord.Step.PENDING_CREATED, uri = "u1")
        // Killed while copying: rewrite into the same pending item instead of creating another.
        assertThat(PublishReconciler.next(pending, ObservedItem(true, true, 40, "partial"))).isEqualTo(PublishAction.CopyInto("u1"))
        // Killed after copying but before clearing pending.
        val copied = pending.copy(step = PublishRecord.Step.COPIED)
        assertThat(PublishReconciler.next(copied, ObservedItem(true, true, 100, "abc"))).isEqualTo(PublishAction.MakeVisible("u1"))
        // Killed after clearing pending but before recording it.
        assertThat(PublishReconciler.next(copied, ObservedItem(true, false, 100, "abc"))).isEqualTo(PublishAction.Done("u1"))
        // The system discarded the pending item.
        assertThat(PublishReconciler.next(copied, ObservedItem(false, false, null, null))).isEqualTo(PublishAction.CreatePending)
        // A visible file that is not ours is never overwritten.
        assertThat(PublishReconciler.next(pending, ObservedItem(true, false, 5, "other"))).isEqualTo(PublishAction.CreatePending)
        val visible = copied.copy(step = PublishRecord.Step.VISIBLE)
        assertThat(PublishReconciler.next(visible, ObservedItem(false, false, null, null))).isEqualTo(PublishAction.ExternallyDeleted("u1"))
    }

    @Test
    fun `storage estimate covers sections, audio, assembly, gallery copy and margin`() {
        val profile = OutputProfile.of(Quality.P1080, Aspect.PORTRAIT_9_16)
        val full = StorageEstimate.of(profile, 1200)
        assertThat(full.sectionBytes).isEqualTo(69_000_000) // 12 Mbit/s × 40 s × 1.15
        assertThat(full.galleryCopyBytes).isEqualTo(full.assembledBytes)
        assertThat(full.marginBytes).isAtLeast(StorageEstimate.MIN_MARGIN_BYTES)
        val resumed = StorageEstimate.of(profile, 1200, reusedFrames = 960)
        assertThat(resumed.sectionBytes).isEqualTo(13_800_000)
        assertThat(resumed.peakBytes).isLessThan(full.peakBytes)
    }

    @Test
    fun `preflight fails on low storage, separates an untested sample and states the cost`() {
        val est = StorageEstimate.of(OutputProfile.of(Quality.P1080, Aspect.PORTRAIT_9_16), 1200)
        val inputs = PreflightInputs(0, 0, est.peakBytes - 1, est, true, true, null)
        val result = Preflight.evaluate(inputs)
        assertThat(result.canStart).isFalse()
        assertThat(result.bytesToFree(inputs)).isEqualTo(1)
        assertThat(result.items.first { it.kind == CheckKind.SAMPLE_RENDER }.status).isEqualTo(CheckStatus.NOT_TESTED)
        assertThat(result.items.first { it.kind == CheckKind.COST }.detail).isEqualTo("free, no watermark")
        val ok = Preflight.evaluate(inputs.copy(freeBytes = est.peakBytes, sampleRenderPassed = true))
        assertThat(ok.canStart).isTrue()
        assertThat(ok.items.first { it.kind == CheckKind.SAMPLE_RENDER }.status).isEqualTo(CheckStatus.WARNING)
        assertThat(Preflight.evaluate(inputs.copy(freeBytes = Long.MAX_VALUE, missingSources = 1)).canStart).isFalse()
    }

    @Test
    fun `rescue summary reports 80 percent saved and a restart at 32 seconds`() {
        val t = DhakaDiaries.timeline()
        val reuse = ReuseReport((0..7).toList(), emptyMap(), listOf(8, 9), 960, 1200)
        val s = Diagnosis.summarize(t, JobFailure(FailureKind.DECODE_ERROR, frame = 1020), reuse, (0 until 10).map { it * 120L })
        assertThat(s.affectedClip).isEqualTo(4)
        assertThat(s.restartFrame).isEqualTo(960)
        assertThat(s.savedPercent).isEqualTo(80)
        val unknown = Diagnosis.summarize(t, null, reuse, (0 until 10).map { it * 120L })
        assertThat(unknown.affectedClip).isNull()
    }
}
