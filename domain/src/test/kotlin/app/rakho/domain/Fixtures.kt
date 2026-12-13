package app.rakho.domain

import app.rakho.domain.edit.EditResult
import app.rakho.domain.edit.IdGenerator
import app.rakho.domain.edit.TimelineEditor
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.SourceInfo
import app.rakho.domain.model.Timeline
import com.google.common.truth.Truth.assertWithMessage

/** The Dhaka Diaries project from the screen guide: clips of 7, 8, 9, 8 and 8 seconds at 30 fps. */
object DhakaDiaries {
    val seconds = listOf(7, 8, 9, 8, 8)
    val sources: MutableMap<SourceId, SourceInfo> = seconds.mapIndexed { i, s ->
        val id = SourceId("src-${i + 1}")
        id to SourceInfo(id, durationUs = s * 1_000_000L, width = 1080, height = 1920, contentDigest = "digest-${i + 1}")
    }.toMap().toMutableMap()

    fun ids(): IdGenerator {
        var n = 0
        return IdGenerator { "id-${++n}" }
    }

    fun editor(extra: Map<SourceId, SourceInfo> = emptyMap()) = TimelineEditor({ extra[it] ?: sources[it] }, ids())

    fun timeline(editor: TimelineEditor = editor()): Timeline =
        editor.addClips(Timeline(), 0, sources.keys.sortedBy { it.value }).applied()
}

fun EditResult.applied(): Timeline {
    assertWithMessage("edit was rejected: $this").that(this).isInstanceOf(EditResult.Applied::class.java)
    return (this as EditResult.Applied).timeline
}
