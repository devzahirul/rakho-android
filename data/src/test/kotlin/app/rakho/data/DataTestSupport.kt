package app.rakho.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.rakho.domain.model.Clip
import app.rakho.domain.model.ClipId
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.Timeline

fun inMemoryDb(): RakhoDatabase = RakhoDatabase.build(
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RakhoDatabase::class.java),
)

fun timelineOf(vararg frames: Long) = Timeline(clips = frames.mapIndexed { i, f -> Clip(ClipId("c$i"), SourceId("s$i"), 0, f) })

class TestClock(var now: Long = 1_000) : () -> Long {
    override fun invoke(): Long = now++
}
