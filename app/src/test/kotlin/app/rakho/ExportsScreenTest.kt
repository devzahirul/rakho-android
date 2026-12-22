package app.rakho

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.rakho.data.RakhoDatabase
import app.rakho.domain.model.Aspect
import app.rakho.domain.model.Clip
import app.rakho.domain.model.ClipId
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.Timeline
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.render.Quality
import app.rakho.ui.exports.ExportsScreen
import app.rakho.ui.theme.RakhoTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Exports list names each export by its project, with quality and file type below. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ExportsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val graph = AppGraph(context, RakhoDatabase.build(Room.inMemoryDatabaseBuilder(context, RakhoDatabase::class.java)))

    private fun export(project: String, name: String, quality: Quality, smaller: Boolean): Unit = runBlocking {
        val revision = graph.projects.create(project, name, Timeline(clips = listOf(Clip(ClipId("c"), SourceId("s"), 0, 300)))).revision.id
        graph.exports.startOrGet("job-$project", "a1", project, revision, OutputProfile.of(quality, Aspect.LANDSCAPE_16_9, smaller = smaller), 300, false)
    }

    @Test
    fun `each export shows its project, quality and file type, and opens its own job`() {
        export("p1", "Dhaka Diaries", Quality.P1080, smaller = false)
        export("p2", "Eid at home", Quality.P720, smaller = true)
        var opened: String? = null
        compose.setContent { RakhoTheme { ExportsScreen(graph) { opened = it } } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Eid at home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("1080p · ", substring = true).assertExists()
        // Landscape: quality is still the short side, and only the HEVC export says "Smaller file".
        compose.onNodeWithText("720p · Smaller file · ", substring = true).assertExists()
        assertThat(compose.onAllNodesWithText("Smaller file", substring = true).fetchSemanticsNodes()).hasSize(1)
        assertThat(compose.onAllNodesWithText("1920x1080", substring = true).fetchSemanticsNodes()).isEmpty()
        compose.onNodeWithText("Dhaka Diaries").performClick()
        assertThat(opened).isEqualTo("job-p1")
    }
}
