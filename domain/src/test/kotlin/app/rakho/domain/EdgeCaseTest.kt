package app.rakho.domain

import app.rakho.domain.edit.EditHistory
import app.rakho.domain.edit.EditRejection
import app.rakho.domain.edit.EditResult
import app.rakho.domain.model.Aspect
import app.rakho.domain.model.Canvas
import app.rakho.domain.model.Caption
import app.rakho.domain.model.CaptionId
import app.rakho.domain.model.CaptionStyle
import app.rakho.domain.model.Clip
import app.rakho.domain.model.ClipId
import app.rakho.domain.model.Fit
import app.rakho.domain.model.Look
import app.rakho.domain.model.MusicTrack
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.SourceInfo
import app.rakho.domain.export.CheckKind
import app.rakho.domain.export.CheckStatus
import app.rakho.domain.export.Diagnosis
import app.rakho.domain.export.ExportJob
import app.rakho.domain.export.InputNeed
import app.rakho.domain.export.JobEvent
import app.rakho.domain.export.JobFailure
import app.rakho.domain.export.FailureKind
import app.rakho.domain.export.JobLease
import app.rakho.domain.export.JobReducer
import app.rakho.domain.export.JobState
import app.rakho.domain.export.JobUpdate
import app.rakho.domain.export.LeasePolicy
import app.rakho.domain.export.ObservedItem
import app.rakho.domain.export.Preflight
import app.rakho.domain.export.PreflightInputs
import app.rakho.domain.export.PublishAction
import app.rakho.domain.export.PublishReconciler
import app.rakho.domain.export.PublishRecord
import app.rakho.domain.export.StorageEstimate
import app.rakho.domain.render.Assembly
import app.rakho.domain.render.AssemblyCheck
import app.rakho.domain.render.CommittedSection
import app.rakho.domain.render.FileCheck
import app.rakho.domain.render.InvalidReason
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.render.PlanResult
import app.rakho.domain.render.Quality
import app.rakho.domain.render.RenderPlanner
import app.rakho.domain.render.ReuseReport
import app.rakho.domain.render.SectionReuse
import app.rakho.domain.time.FrameRange
import app.rakho.domain.time.FrameRate
import app.rakho.domain.time.TimeRange
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

/** Validation, rejection and boundary paths that the scenario tests do not reach. */
class EdgeCaseTest {
    private val editor = DhakaDiaries.editor()
    private val base = DhakaDiaries.timeline(editor)
    private val profile = OutputProfile.of(Quality.P1080, Aspect.PORTRAIT_9_16)

    private fun rejected(r: EditResult) = (r as EditResult.Rejected).reason
    private inline fun invalid(crossinline block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java) { block() }
    }

    @Test
    fun `value types reject impossible values`() {
        invalid { FrameRate(30, 0) }
        invalid { FrameRate.FPS_30.frameAt(-1) }
        invalid { FrameRate.FPS_30.framesCovering(-1) }
        invalid { FrameRange(5, 4) }
        invalid { TimeRange(-1, 4) }
        invalid { SourceInfo(SourceId("s"), -1) }
        invalid { SourceInfo(SourceId("s"), 1, rotationDegrees = 45) }
        invalid { Look("warm", 1.5f) }
        invalid { Clip(ClipId("c"), SourceId("s"), -1, 10) }
        invalid { Clip(ClipId("c"), SourceId("s"), 0, 0) }
        invalid { Clip(ClipId("c"), SourceId("s"), 0, 10, volume = 3f) }
        invalid { CaptionStyle(sizeSp = 8) }
        invalid { CaptionStyle(verticalPosition = 1.2f) }
        invalid { MusicTrack(SourceId("m"), gain = -1f) }
        invalid { OutputProfile(width = 1081, height = 1920, videoBitrate = 1) }
        invalid { OutputProfile(width = 0, height = 1920, videoBitrate = 1) }
        invalid { OutputProfile(width = 1080, height = 1920, videoBitrate = 1, sampleRate = 44_100, rate = FrameRate(30000, 1001)) }
        invalid { RenderPlanner("r", sectionFrames = 0) }
        invalid { EditHistory(base, capacity = 0) }
        invalid { StorageEstimate.of(profile, 10, reusedFrames = 11) }
    }

    @Test
    fun `value helpers`() {
        assertThat(FrameRate(30000, 1001).toString()).isEqualTo("30000/1001")
        assertThat(FrameRate.FPS_30.toString()).isEqualTo("30")
        assertThat(FrameRange(10, 20).shift(5)).isEqualTo(FrameRange(15, 25))
        val t = TimeRange(100, 250)
        assertThat(t.durationUs).isEqualTo(150)
        assertThat(100L in t).isTrue()
        assertThat(250L in t).isFalse()
        val rotated = SourceInfo(SourceId("s"), 1, width = 1920, height = 1080, rotationDegrees = 90)
        assertThat(rotated.displayWidth to rotated.displayHeight).isEqualTo(1080 to 1920)
        val upright = rotated.copy(rotationDegrees = 180)
        assertThat(upright.displayWidth to upright.displayHeight).isEqualTo(1920 to 1080)
        assertThat(profile.id).isEqualTo("1080x1920-30fps-avc")
    }

    @Test
    fun `editor rejects unknown ids and missing sources`() {
        val nope = ClipId("nope")
        val ghost = SourceId("ghost")
        assertThat(rejected(editor.addClips(base, 0, listOf(ghost)))).isEqualTo(EditRejection.UnknownSource(ghost))
        assertThat(rejected(editor.removeClip(base, nope))).isEqualTo(EditRejection.UnknownClip(nope))
        assertThat(rejected(editor.moveClip(base, nope, 0))).isEqualTo(EditRejection.UnknownClip(nope))
        assertThat(rejected(editor.moveClip(base, base.clips[0].id, 5))).isEqualTo(EditRejection.IndexOutOfRange(5, 5))
        assertThat((editor.moveClip(base, base.clips[0].id, 0) as EditResult.Applied).timeline).isSameInstanceAs(base)
        assertThat(rejected(editor.setVolume(base, nope, 1f, false))).isEqualTo(EditRejection.UnknownClip(nope))
        assertThat(rejected(editor.setLook(base, nope, null, false))).isEqualTo(EditRejection.UnknownClip(nope))
        assertThat(rejected(editor.trim(base, base.clips[0].id, -1, 10))).isInstanceOf(EditRejection.OutsideSource::class.java)
        val unknownCaption = CaptionId("x")
        assertThat(rejected(editor.updateCaption(base, unknownCaption, FrameRange(0, 5), "a", CaptionStyle())))
            .isEqualTo(EditRejection.UnknownCaption(unknownCaption))
        assertThat(rejected(editor.removeCaption(base, unknownCaption))).isEqualTo(EditRejection.UnknownCaption(unknownCaption))
        // A trim of a clip whose source record disappeared.
        val orphan = DhakaDiaries.editor(mapOf()).let { e ->
            val t = base.copy(clips = base.clips + Clip(ClipId("o"), ghost, 0, 30))
            e.trim(t, ClipId("o"), 0, 10)
        }
        assertThat(rejected(orphan)).isEqualTo(EditRejection.UnknownSource(ghost))
    }

    @Test
    fun `adding a source shorter than one frame is a zero length clip`() {
        val tiny = SourceInfo(SourceId("tiny"), 20_000)
        val e = DhakaDiaries.editor(mapOf(tiny.id to tiny))
        assertThat(rejected(e.addClips(base, 0, listOf(tiny.id)))).isEqualTo(EditRejection.ZeroLength)
    }

    @Test
    fun `inserting in the middle shifts later captions`() {
        val c = editor.addCaption(base, FrameRange(500, 520), "x").applied()
        val t = editor.addClips(c, 1, listOf(SourceId("src-1"))).applied()
        assertThat(t.captions.single().range).isEqualTo(FrameRange(710, 730))
        val captionBefore = editor.addCaption(base, FrameRange(10, 20), "y").applied()
        assertThat(editor.addClips(captionBefore, 5, listOf(SourceId("src-1"))).applied().captions.single().range)
            .isEqualTo(FrameRange(10, 20))
    }

    @Test
    fun `volume, music, canvas and caption updates`() {
        val loud = editor.setVolume(base, base.clips[0].id, 5f, muted = true).applied().clips[0]
        assertThat(loud.volume).isEqualTo(Clip.MAX_VOLUME)
        assertThat(loud.muted).isTrue()

        val song = SourceInfo(SourceId("song"), 30_000_000, hasVideo = false)
        val silent = SourceInfo(SourceId("silent"), 30_000_000, hasAudio = false)
        val e = DhakaDiaries.editor(mapOf(song.id to song, silent.id to silent))
        assertThat(rejected(e.setMusic(base, MusicTrack(SourceId("ghost"))))).isEqualTo(EditRejection.UnknownSource(SourceId("ghost")))
        assertThat(rejected(e.setMusic(base, MusicTrack(silent.id)))).isEqualTo(EditRejection.NoAudio(silent.id))
        assertThat(rejected(e.setMusic(base, MusicTrack(song.id, sourceStartUs = 30_000_000)))).isInstanceOf(EditRejection.OutsideSource::class.java)
        val withMusic = e.setMusic(base, MusicTrack(song.id)).applied()
        assertThat(e.setMusic(withMusic, null).applied().music).isNull()

        // Relinking the music source only; video clips are untouched.
        val song2 = SourceInfo(SourceId("song2"), 40_000_000, hasVideo = false)
        val e2 = DhakaDiaries.editor(mapOf(song.id to song, song2.id to song2))
        assertThat(e2.relink(withMusic, song.id, song2.id).applied().music!!.sourceId).isEqualTo(song2.id)
        assertThat(rejected(e2.relink(base, SourceId("unused"), song2.id))).isEqualTo(EditRejection.UnknownSource(SourceId("unused")))
        assertThat(rejected(e2.relink(base, SourceId("src-1"), song2.id))).isEqualTo(EditRejection.NoVideo(song2.id))
        assertThat(rejected(e2.relink(base, SourceId("src-1"), SourceId("none")))).isEqualTo(EditRejection.UnknownSource(SourceId("none")))

        val fit = editor.setCanvas(base, Canvas(Aspect.SQUARE_1_1, Fit.FIT)).applied()
        assertThat(fit.canvas.fit).isEqualTo(Fit.FIT)

        val captioned = editor.addCaption(base, FrameRange(0, 30), "a").applied()
        val id = captioned.captions.single().id
        assertThat(rejected(editor.updateCaption(captioned, id, FrameRange(0, 30), " ", CaptionStyle()))).isEqualTo(EditRejection.EmptyCaption)
        val moved = editor.updateCaption(captioned, id, FrameRange(60, 90), " b ", CaptionStyle(sizeSp = 20)).applied()
        assertThat(moved.captions.single()).isEqualTo(Caption(id, FrameRange(60, 90), "b", CaptionStyle(sizeSp = 20)))
        val removed = editor.removeCaption(moved, id)
        assertThat(removed.applied().captions).isEmpty()
    }

    @Test
    fun `redo on an empty future is a no-op`() {
        val h = EditHistory(base)
        assertThat(h.redo()).isSameInstanceAs(h)
        assertThat(h.canUndo).isFalse()
    }

    @Test
    fun `section reuse edge cases`() {
        val plan = (RenderPlanner("r").plan(base, DhakaDiaries.sources, profile) as PlanResult.Ready).plan
        val s0 = plan.sections[0]
        val stray = CommittedSection(42, FrameRange(0, 1), "d", "x", 1, "c")
        val wrongRange = CommittedSection(0, FrameRange(0, 60), s0.digest, "x", 1, "c")
        val report = SectionReuse.decide(plan, listOf(stray, wrongRange)) { FileCheck.OK }
        assertThat(report.invalid).isEqualTo(mapOf(42 to InvalidReason.NOT_IN_PLAN, 0 to InvalidReason.RANGE_CHANGED))
        assertThat(ReuseReport(emptyList(), emptyMap(), emptyList(), 0, 0).reusableFraction).isEqualTo(0.0)

        // Sections that tile the plan but stop short of the end cannot be assembled.
        val short = plan.sections.map { CommittedSection(it.index, it.range, it.digest, "x", 1, "c") }
        val truncatedPlan = app.rakho.domain.render.RenderPlan(plan.profile, plan.canvas, plan.totalFrames + 1, plan.sections,
            plan.audioDigest, plan.rendererVersion)
        assertThat(Assembly.check(truncatedPlan, short)).isEqualTo(AssemblyCheck.FullRenderRequired("sections do not cover the timeline"))
    }

    @Test
    fun `split pieces merge only when they continue the same source`() {
        val split = editor.split(base, 1020).applied()
        // Move the tail's in-point away: the pieces no longer continue each other.
        val jumped = split.copy(clips = split.clips.toMutableList().apply { this[5] = this[5].copy(sourceStartUs = this[5].sourceStartUs + 500_000) })
        // Sections never cross a cut, so a piece is merged only within a section; tested directly
        // by the planner's own boundaries: the split's tail section [1020,1080) changes digest.
        val a = (RenderPlanner("r").plan(split, DhakaDiaries.sources, profile) as PlanResult.Ready).plan
        val b = (RenderPlanner("r").plan(jumped, DhakaDiaries.sources, profile) as PlanResult.Ready).plan
        assertThat(b.sections[11].digest).isNotEqualTo(a.sections[11].digest)
        val looked = split.copy(clips = split.clips.toMutableList().apply { this[5] = this[5].copy(look = Look("warm", 1f)) })
        assertThat((RenderPlanner("r").plan(looked, DhakaDiaries.sources, profile) as PlanResult.Ready).plan.sections[11].digest)
            .isNotEqualTo(a.sections[11].digest)
    }

    @Test
    fun `publishing a visible item that changed after we recorded it`() {
        val visible = PublishRecord(PublishRecord.Step.VISIBLE, "u", "abc", 10)
        // A visible item we published is never second-guessed, even if its bytes changed since.
        assertThat(PublishReconciler.next(visible, ObservedItem(true, false, 99, "edited"))).isEqualTo(PublishAction.Done("u"))
        val notStarted = PublishRecord(PublishRecord.Step.NOT_STARTED, "u", "abc", 10)
        assertThat(PublishReconciler.next(notStarted, ObservedItem(true, true, 10, "abc"))).isEqualTo(PublishAction.CreatePending)
        val sizeOnly = PublishRecord(PublishRecord.Step.COPIED, "u", "abc", 10)
        assertThat(PublishReconciler.next(sizeOnly, ObservedItem(true, true, 10, "other"))).isEqualTo(PublishAction.CopyInto("u"))
    }

    @Test
    fun `reducer covers needs-input, retries and disallowed moves`() {
        val job = ExportJob("j", "p", 1, "x", true, attemptId = "a", totalFrames = 100)
        fun ExportJob.on(e: JobEvent) = (JobReducer.apply(this, e, 1) as JobUpdate.Accepted).job
        val checking = job.on(JobEvent.BeginChecks("a"))
        val blocked = checking.on(JobEvent.NeedInput("a", InputNeed.APPROVE_COMPATIBILITY_COPY, JobFailure(FailureKind.DECODER_UNAVAILABLE, 960)))
        assertThat(blocked.inputNeed).isEqualTo(InputNeed.APPROVE_COMPATIBILITY_COPY)
        assertThat(blocked.failure!!.frame).isEqualTo(960)
        // Progress is only accepted while rendering.
        assertThat(JobReducer.apply(blocked, JobEvent.SectionVerified("a", 10), 1)).isInstanceOf(JobUpdate.Ignored::class.java)
        // Not every state can be resumed, and illegal moves are refused.
        assertThat(JobReducer.apply(checking, JobEvent.Resume("a", "b"), 1)).isInstanceOf(JobUpdate.Ignored::class.java)
        assertThat(JobReducer.apply(checking, JobEvent.Assembled("a"), 1)).isInstanceOf(JobUpdate.Ignored::class.java)
        // An earlier approval is kept on a later resume.
        val approved = blocked.on(JobEvent.Resume("a", "b", approveCopy = true))
        val failed = approved.on(JobEvent.Failed("b", JobFailure(FailureKind.UNKNOWN)))
        assertThat(failed.on(JobEvent.Resume("b", "c")).approvedCompatibilityCopy).isTrue()
        assertThat(LeasePolicy.needsReconciliation(checking, null, 0)).isTrue()
        assertThat(LeasePolicy.needsReconciliation(job, null, 0)).isFalse()
        assertThat(JobLease("j", "a", "w", 1).owner).isEqualTo("w")
        assertThat(JobState.QUEUED.isActive).isFalse()
    }

    @Test
    fun `preflight reports each failing check`() {
        val est = StorageEstimate.of(profile, 1200)
        assertThat(est.outputBytes).isEqualTo(est.assembledBytes)
        val ok = PreflightInputs(0, 0, Long.MAX_VALUE, est, true, true, false)
        fun status(i: PreflightInputs, k: CheckKind) = Preflight.evaluate(i).items.first { it.kind == k }
        assertThat(status(ok.copy(inaccessibleSources = 2), CheckKind.SOURCE_ACCESS).detail).isEqualTo("2 need access")
        assertThat(status(ok.copy(missingSources = 1), CheckKind.SOURCE_ACCESS).detail).isEqualTo("1 missing")
        assertThat(status(ok.copy(decodersAvailable = false), CheckKind.DECODER).status).isEqualTo(CheckStatus.FAILED)
        assertThat(status(ok.copy(encoderSupportsProfile = false), CheckKind.ENCODER).status).isEqualTo(CheckStatus.FAILED)
        assertThat(status(ok, CheckKind.SAMPLE_RENDER).status).isEqualTo(CheckStatus.FAILED)
        assertThat(Preflight.evaluate(ok).bytesToFree(ok)).isEqualTo(0)
    }

    @Test
    fun `rescue summary for a frame past the end and an empty job`() {
        val reuse = ReuseReport(emptyList(), emptyMap(), emptyList(), 0, 0)
        val s = Diagnosis.summarize(base, JobFailure(FailureKind.UNKNOWN, frame = 5000), reuse, emptyList())
        assertThat(s.affectedClip).isNull()
        assertThat(s.restartFrame).isEqualTo(0)
        assertThat(s.savedPercent).isEqualTo(0)
    }
}

class SerializationTest {
    @Test
    fun `a full timeline survives a JSON round trip`() {
        val editor = DhakaDiaries.editor(mapOf(SourceId("m") to SourceInfo(SourceId("m"), 60_000_000, hasVideo = false)))
        val t = DhakaDiaries.timeline(editor)
            .let { editor.addCaption(it, FrameRange(0, 150), "পুরান ঢাকার আকাশে", CaptionStyle(32, 0.7f, app.rakho.domain.model.CaptionPreset.HIGHLIGHT)).applied() }
            .let { editor.setMusic(it, MusicTrack(SourceId("m"), 1_000, 0.4f)).applied() }
            .let { editor.setLook(it, it.clips[2].id, Look("warm", 0.5f), false).applied() }
            .let { editor.setCanvas(it, Canvas(Aspect.PORTRAIT_4_5, Fit.FIT)).applied() }
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val text = json.encodeToString(app.rakho.domain.model.Timeline.serializer(), t)
        assertThat(json.decodeFromString(app.rakho.domain.model.Timeline.serializer(), text)).isEqualTo(t)
        val p = OutputProfile.of(Quality.P720, Aspect.SQUARE_1_1)
        assertThat(json.decodeFromString(OutputProfile.serializer(), json.encodeToString(OutputProfile.serializer(), p))).isEqualTo(p)
        val record = PublishRecord(PublishRecord.Step.COPIED, "u", "abc", 5)
        assertThat(json.decodeFromString(PublishRecord.serializer(), json.encodeToString(PublishRecord.serializer(), record))).isEqualTo(record)
        val job = ExportJob("j", "p", 1, "x", true, attemptId = "a", totalFrames = 1, failure = JobFailure(FailureKind.UNKNOWN, 3, "c"))
        assertThat(json.decodeFromString(ExportJob.serializer(), json.encodeToString(ExportJob.serializer(), job))).isEqualTo(job)
        val lease = JobLease("j", "a", "w", 9)
        assertThat(json.decodeFromString(JobLease.serializer(), json.encodeToString(JobLease.serializer(), lease))).isEqualTo(lease)
        val r = TimeRange(1, 2)
        assertThat(json.decodeFromString(TimeRange.serializer(), json.encodeToString(TimeRange.serializer(), r))).isEqualTo(r)
    }

    @Test
    fun `a stored caption without a style decodes with the default style`() {
        val json = kotlinx.serialization.json.Json
        val c = json.decodeFromString(Caption.serializer(), """{"id":"c1","range":{"start":0,"end":30},"text":"ঢাকা"}""")
        assertThat(c).isEqualTo(Caption(CaptionId("c1"), FrameRange(0, 30), "ঢাকা"))
        assertThat(c.style).isEqualTo(CaptionStyle())
    }

}

class BranchTest {
    private val editor = DhakaDiaries.editor()
    private val base = DhakaDiaries.timeline(editor)
    private val profile = OutputProfile.of(Quality.P1080, Aspect.PORTRAIT_9_16)

    @Test
    fun `trimming to a disjoint part of the source drops the clip's captions`() {
        val long = SourceInfo(SourceId("long"), 20_000_000, contentDigest = "l")
        val e = DhakaDiaries.editor(mapOf(long.id to long))
        // One editor (one ID sequence) for the whole timeline, as in the app.
        val t = e.addClips(DhakaDiaries.timeline(e), 5, listOf(long.id)).applied()
        val withCaption = e.addCaption(t, FrameRange(1200, 1230), "old shot").applied()
        val clip = withCaption.clips[5] // shows 0–20 s of the source; keep only 15–17 s
        val result = e.trim(withCaption, clip.id, 15_000_000, 60)
        val trimmed = (result as? EditResult.Applied) ?: error("rejected: $result")
        assertThat(trimmed.timeline.captions).isEmpty()
        assertThat(trimmed.effects.removedCaptions).hasSize(1)
    }

    @Test
    fun `updating one caption leaves the others`() {
        val t = editor.addCaption(base, FrameRange(0, 10), "a").applied().let { editor.addCaption(it, FrameRange(20, 30), "b").applied() }
        val first = t.captions[0]
        val u = editor.updateCaption(t, first.id, FrameRange(0, 10), "A", first.style).applied()
        assertThat(u.captions.map { it.text }).containsExactly("A", "b").inOrder()
    }

    @Test
    fun `relinking a music-only source needs no video length`() {
        val song = SourceInfo(SourceId("song"), 10_000_000, hasVideo = false, contentDigest = "s")
        val other = SourceInfo(SourceId("other"), 5_000_000, hasVideo = false, contentDigest = "s")
        val e = DhakaDiaries.editor(listOf(song, other).associateBy { it.id })
        val t = e.setMusic(base, MusicTrack(song.id)).applied()
        val r = e.relink(t, song.id, other.id) as EditResult.Applied
        assertThat(r.timeline.music!!.sourceId).isEqualTo(other.id)
        assertThat(r.effects.requiresConfirmation).isFalse() // same digest
        // Relinking a video source keeps an unrelated music track as it was.
        val video = SourceInfo(SourceId("v"), 9_000_000, contentDigest = null)
        val e2 = DhakaDiaries.editor(listOf(song, video).associateBy { it.id })
        val r2 = e2.relink(t, SourceId("src-1"), video.id) as EditResult.Applied
        assertThat(r2.timeline.music!!.sourceId).isEqualTo(song.id)
        assertThat(r2.effects.requiresConfirmation).isTrue() // unknown digest cannot prove identity
    }

    @Test
    fun `negative positions are out of range`() {
        assertThat((editor.addClips(base, -1, listOf(SourceId("src-1"))) as EditResult.Rejected).reason)
            .isEqualTo(EditRejection.IndexOutOfRange(-1, 5))
        assertThat((editor.moveClip(base, base.clips[0].id, -1) as EditResult.Rejected).reason)
            .isEqualTo(EditRejection.IndexOutOfRange(-1, 5))
    }

    @Test
    fun `range overlap is strict on both sides`() {
        assertThat(FrameRange(0, 10).overlaps(FrameRange(10, 20))).isFalse()
        assertThat(FrameRange(10, 20).overlaps(FrameRange(0, 10))).isFalse()
        assertThat(FrameRange(10, 20).overlaps(FrameRange(0, 11))).isTrue()
        assertThat(99L in TimeRange(100, 200)).isFalse()
    }

    @Test
    fun `assembly rejects a section whose range does not match the plan`() {
        val plan = (RenderPlanner("r").plan(base, DhakaDiaries.sources, profile) as PlanResult.Ready).plan
        val sections = plan.sections.map { CommittedSection(it.index, it.range, it.digest, "x", 1, "c") }.toMutableList()
        val s3 = sections[3]
        sections[3] = s3.copy(range = FrameRange(s3.range.start + 1, s3.range.end))
        assertThat(Assembly.check(plan, sections)).isInstanceOf(AssemblyCheck.FullRenderRequired::class.java)
        sections[3] = s3.copy(range = FrameRange(s3.range.start, s3.range.end + 1))
        assertThat(Assembly.check(plan, sections)).isInstanceOf(AssemblyCheck.FullRenderRequired::class.java)
        // Committed entries outside the plan are reported alongside reusable ones.
        val report = SectionReuse.decide(plan, sections.take(1) + CommittedSection(-1, FrameRange(0, 1), "d", "x", 1, "c")) { FileCheck.OK }
        assertThat(report.reusable).containsExactly(0)
        assertThat(report.invalid).containsExactly(-1, InvalidReason.NOT_IN_PLAN)
    }

    @Test
    fun `publishing handles a missing URI or size mismatch`() {
        val noUri = PublishRecord(PublishRecord.Step.PENDING_CREATED, null, "abc", 10)
        assertThat(PublishReconciler.next(noUri, ObservedItem(true, true, 10, "abc"))).isEqualTo(PublishAction.CreatePending)
        val visibleNoUri = PublishRecord(PublishRecord.Step.VISIBLE, null, "abc", 10)
        assertThat(PublishReconciler.next(visibleNoUri, null)).isEqualTo(PublishAction.CreatePending)
        val copied = PublishRecord(PublishRecord.Step.COPIED, "u", "abc", 10)
        assertThat(PublishReconciler.next(copied, ObservedItem(true, true, 9, "abc"))).isEqualTo(PublishAction.CopyInto("u"))
        assertThat(PublishReconciler.next(copied, null)).isEqualTo(PublishAction.CreatePending)
    }

    @Test
    fun `a split adds a section boundary so no section holds two clips`() {
        val split = editor.split(base, 1020).applied()
        val a = (RenderPlanner("r").plan(split, DhakaDiaries.sources, profile) as PlanResult.Ready).plan
        assertThat(a.sections.map { it.range }).contains(FrameRange(960, 1020))
        assertThat(a.sections.map { it.range }).contains(FrameRange(1020, 1080))
        assertThat(a.sections.all { it.inputs.size == 1 }).isTrue()
    }
}
