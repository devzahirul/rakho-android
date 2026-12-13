package app.rakho.domain.edit

import app.rakho.domain.DhakaDiaries
import app.rakho.domain.applied
import app.rakho.domain.model.CaptionStyle
import app.rakho.domain.model.ClipId
import app.rakho.domain.model.Look
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.SourceInfo
import app.rakho.domain.model.Timeline
import app.rakho.domain.time.FrameRange
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TimelineEditorTest {
    private val editor = DhakaDiaries.editor()
    private val base = DhakaDiaries.timeline(editor)

    private fun rejected(r: EditResult): EditRejection = (r as EditResult.Rejected).reason
    private fun effects(r: EditResult): EditEffects = (r as EditResult.Applied).effects

    @Test
    fun `dhaka diaries has 1200 frames with clip 5 starting at 32 seconds`() {
        assertThat(base.durationFrames).isEqualTo(1200)
        assertThat(base.clipStarts).containsExactly(0L, 210L, 450L, 720L, 960L).inOrder()
        assertThat(base.clipIndexAt(1020)).isEqualTo(4)
        assertThat(base.clipIndexAt(959)).isEqualTo(3)
        assertThat(base.clipIndexAt(1199)).isEqualTo(4)
        assertThat(base.clipIndexAt(1200)).isEqualTo(-1)
    }

    @Test
    fun `first and last frames map to the first and last source frames`() {
        val (first, t0) = base.sourceTimeAt(0)!!
        assertThat(first.sourceId).isEqualTo(SourceId("src-1"))
        assertThat(t0).isEqualTo(0)
        val (last, tEnd) = base.sourceTimeAt(1199)!!
        assertThat(last.sourceId).isEqualTo(SourceId("src-5"))
        assertThat(tEnd).isEqualTo(7_966_667) // frame 239 of an 8 s clip
        assertThat(base.sourceTimeAt(1200)).isNull()
    }

    @Test
    fun `adding clips rejects an empty selection and a source without video`() {
        val audioOnly = SourceInfo(SourceId("song"), 10_000_000, hasVideo = false)
        val e = DhakaDiaries.editor(mapOf(audioOnly.id to audioOnly))
        assertThat(rejected(e.addClips(base, 0, emptyList()))).isEqualTo(EditRejection.NothingSelected)
        assertThat(rejected(e.addClips(base, 0, listOf(audioOnly.id)))).isEqualTo(EditRejection.NoVideo(audioOnly.id))
        assertThat(rejected(e.addClips(base, 9, listOf(SourceId("src-1"))))).isEqualTo(EditRejection.IndexOutOfRange(9, 5))
    }

    @Test
    fun `split creates two adjacent clips that show the same frames`() {
        val split = editor.split(base, 1020).applied()
        assertThat(split.clips).hasSize(6)
        assertThat(split.durationFrames).isEqualTo(1200)
        for (f in listOf(959L, 960L, 1019L, 1020L, 1021L, 1199L)) {
            assertThat(split.sourceTimeAt(f)!!.second).isEqualTo(base.sourceTimeAt(f)!!.second)
            assertThat(split.sourceTimeAt(f)!!.first.sourceId).isEqualTo(base.sourceTimeAt(f)!!.first.sourceId)
        }
        assertThat(split.clipRange(4)).isEqualTo(FrameRange(960, 1020))
        assertThat(split.clipRange(5)).isEqualTo(FrameRange(1020, 1200))
    }

    @Test
    fun `split at a cut or past the end is a zero length cut and is refused`() {
        assertThat(rejected(editor.split(base, 960))).isEqualTo(EditRejection.SplitAtBoundary)
        assertThat(rejected(editor.split(base, 0))).isEqualTo(EditRejection.SplitAtBoundary)
        assertThat(rejected(editor.split(base, 1200))).isEqualTo(EditRejection.SplitAtBoundary)
        val once = editor.split(base, 1020).applied()
        assertThat(rejected(editor.split(once, 1020))).isEqualTo(EditRejection.SplitAtBoundary)
        // One frame from either cut is allowed.
        assertThat(editor.split(once, 1021)).isInstanceOf(EditResult.Applied::class.java)
        assertThat(editor.split(once, 1019)).isInstanceOf(EditResult.Applied::class.java)
    }

    @Test
    fun `trim to zero frames or beyond the source is refused`() {
        val id = base.clips[4].id
        assertThat(rejected(editor.trim(base, id, 0, 0))).isEqualTo(EditRejection.ZeroLength)
        assertThat(rejected(editor.trim(base, id, 0, 241))).isEqualTo(EditRejection.OutsideSource(8_033_334, 8_000_000))
        assertThat(rejected(editor.trim(base, id, 100_000, 240))).isInstanceOf(EditRejection.OutsideSource::class.java)
        assertThat(rejected(editor.trim(base, ClipId("nope"), 0, 10))).isEqualTo(EditRejection.UnknownClip(ClipId("nope")))
    }

    @Test
    fun `trimming the end of a clip ripples later clips and captions`() {
        val withCaptions = editor.addCaption(base, FrameRange(300, 330), "দৃষ্টান্ত").applied()
            .let { editor.addCaption(it, FrameRange(1000, 1100), "শেষ দৃশ্য").applied() }
            .let { editor.addCaption(it, FrameRange(100, 200), "পুরান ঢাকার আকাশে").applied() }
        // Clip 1 loses its last 30 frames (one second).
        val result = editor.trim(withCaptions, withCaptions.clips[0].id, 0, 180)
        val trimmed = result.applied()
        assertThat(trimmed.durationFrames).isEqualTo(1170)
        assertThat(trimmed.clipStarts).containsExactly(0L, 180L, 420L, 690L, 930L).inOrder()
        val byText = trimmed.captions.associate { it.text to it.range }
        assertThat(byText["পুরান ঢাকার আকাশে"]).isEqualTo(FrameRange(100, 180)) // clamped to the shorter clip
        assertThat(byText["দৃষ্টান্ত"]).isEqualTo(FrameRange(270, 300))
        assertThat(byText["শেষ দৃশ্য"]).isEqualTo(FrameRange(970, 1070))
        assertThat(effects(result).trimmedCaptions).hasSize(1)
        assertThat(effects(result).shiftedCaptions).hasSize(2)
    }

    @Test
    fun `trimming the start keeps the remaining frames on the same source time`() {
        val clip = base.clips[1] // 210..449
        val result = editor.trim(base, clip.id, 1_000_000, 210) // drop the first second
        val t = result.applied()
        assertThat(t.durationFrames).isEqualTo(1170)
        // The frame that used to be at timeline 240 (source 1.0 s of clip 2) is now at 210.
        assertThat(t.sourceTimeAt(210)!!.second).isEqualTo(base.sourceTimeAt(240)!!.second)
        assertThat(t.sourceTimeAt(209)!!.second).isEqualTo(base.sourceTimeAt(209)!!.second)
    }

    @Test
    fun `a caption entirely inside trimmed frames is removed and reported`() {
        val c = editor.addCaption(base, FrameRange(190, 205), "gone").applied()
        val result = editor.trim(c, c.clips[0].id, 0, 150)
        assertThat(result.applied().captions).isEmpty()
        assertThat(effects(result).removedCaptions).hasSize(1)
    }

    @Test
    fun `removing a clip closes the gap`() {
        val c = editor.addCaption(base, FrameRange(1000, 1100), "end").applied()
        val result = editor.removeClip(c, c.clips[2].id)
        val t = result.applied()
        assertThat(t.durationFrames).isEqualTo(930)
        assertThat(t.captions.single().range).isEqualTo(FrameRange(730, 830))
    }

    @Test
    fun `moving a clip preserves every clip duration and moves its captions with it`() {
        val c = editor.addCaption(base, FrameRange(960, 990), "clip five").applied()
        val moved = editor.moveClip(c, c.clips[4].id, 0).applied()
        assertThat(moved.clips.map { it.frames }).containsExactly(240L, 210L, 240L, 270L, 240L).inOrder()
        assertThat(moved.durationFrames).isEqualTo(1200)
        assertThat(moved.captions.single().range).isEqualTo(FrameRange(0, 30))
        // Move earlier and later one step at a time, as the accessible buttons do.
        val back = editor.moveClip(moved, moved.clips[0].id, 4).applied()
        assertThat(back.clips.map { it.id }).isEqualTo(c.clips.map { it.id })
        assertThat(back.captions.single().range).isEqualTo(FrameRange(960, 990))
    }

    @Test
    fun `a caption spanning a moved cut keeps only the part over its own clip`() {
        val c = editor.addCaption(base, FrameRange(940, 980), "across the cut").applied()
        val result = editor.moveClip(c, c.clips[4].id, 0)
        assertThat(result.applied().captions.single().range).isEqualTo(FrameRange(1180, 1200))
        assertThat(effects(result).trimmedCaptions).hasSize(1)
    }

    @Test
    fun `captions must have text and fit on the timeline`() {
        assertThat(rejected(editor.addCaption(base, FrameRange(0, 30), "  "))).isEqualTo(EditRejection.EmptyCaption)
        assertThat(rejected(editor.addCaption(base, FrameRange(30, 30), "x"))).isEqualTo(EditRejection.ZeroLength)
        assertThat(rejected(editor.addCaption(base, FrameRange(1190, 1201), "x")))
            .isEqualTo(EditRejection.CaptionOutsideTimeline(FrameRange(1190, 1201), 1200))
        // Adjacent captions on the last frames are fine.
        val t = editor.addCaption(base, FrameRange(1180, 1199), "a").applied()
        assertThat(editor.addCaption(t, FrameRange(1199, 1200), "b").applied().captions).hasSize(2)
    }

    @Test
    fun `mixed script caption text is kept exactly, including conjuncts and marks`() {
        val text = "দৃষ্টান্ত · ঢাকা 1080p\nপুরান ঢাকার আকাশে"
        val t = editor.addCaption(base, FrameRange(0, 30), text).applied()
        assertThat(t.captions.single().text).isEqualTo(text)
    }

    @Test
    fun `bulk caption style reports how many captions change`() {
        val t = editor.addCaption(base, FrameRange(0, 30), "a").applied()
            .let { editor.addCaption(it, FrameRange(40, 60), "b").applied() }
        val result = editor.styleAllCaptions(t, CaptionStyle(sizeSp = 40))
        assertThat(effects(result).restyledCaptions).hasSize(2)
        assertThat(result.applied().captions.map { it.style.sizeSp }).containsExactly(40, 40)
    }

    @Test
    fun `looks apply to the selected clip unless all clips are chosen`() {
        val one = editor.setLook(base, base.clips[1].id, Look("warm", 0.5f), allClips = false).applied()
        assertThat(one.clips.count { it.look != null }).isEqualTo(1)
        val all = editor.setLook(base, base.clips[1].id, Look("warm", 0.5f), allClips = true).applied()
        assertThat(all.clips.all { it.look != null }).isTrue()
    }

    @Test
    fun `relink rejects a short replacement and keeps the cuts`() {
        val short = SourceInfo(SourceId("short"), 7_900_000, contentDigest = "x")
        val fine = SourceInfo(SourceId("fine"), 8_500_000, contentDigest = "y")
        val same = SourceInfo(SourceId("same"), 8_000_000, contentDigest = "digest-5")
        val e = DhakaDiaries.editor(listOf(short, fine, same).associateBy { it.id })
        assertThat(rejected(e.relink(base, SourceId("src-5"), short.id)))
            .isEqualTo(EditRejection.ReplacementTooShort(8_000_000, 7_900_000))
        val result = e.relink(base, SourceId("src-5"), fine.id)
        val t = result.applied()
        assertThat(t.clips[4].sourceId).isEqualTo(fine.id)
        assertThat(t.clips.map { it.frames }).isEqualTo(base.clips.map { it.frames })
        assertThat(effects(result).requiresConfirmation).isTrue()
        // Byte-identical replacement (e.g. regranted access) needs no confirmation.
        assertThat(effects(e.relink(base, SourceId("src-5"), same.id)).requiresConfirmation).isFalse()
    }

    @Test
    fun `undo and redo restore exact timelines, and a new edit clears redo`() {
        var h = EditHistory(base)
        val split = editor.split(base, 1020).applied()
        h = h.commit(split)
        val trimmed = editor.trim(split, split.clips[5].id, split.clips[5].sourceStartUs, 60).applied()
        h = h.commit(trimmed)
        assertThat(h.undo().current).isEqualTo(split)
        assertThat(h.undo().undo().current).isEqualTo(base)
        assertThat(h.undo().undo().undo().current).isEqualTo(base)
        assertThat(h.undo().redo().current).isEqualTo(trimmed)
        val branched = h.undo().commit(editor.removeClip(split, split.clips[0].id).applied())
        assertThat(branched.canRedo).isFalse()
        assertThat(h.commit(trimmed)).isSameInstanceAs(h) // no-op edit is not recorded
    }

    @Test
    fun `history depth is bounded`() {
        var h = EditHistory(base, capacity = 3)
        var t: Timeline = base
        repeat(5) { i -> t = editor.addCaption(t, FrameRange(i * 10L, i * 10L + 5), "c$i").applied(); h = h.commit(t) }
        assertThat(h.undoDepth).isEqualTo(3)
    }
}
