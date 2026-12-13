package app.rakho

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.rakho.data.GrantState
import app.rakho.debug.FaultInjection
import app.rakho.domain.edit.EditResult
import app.rakho.domain.edit.IdGenerator
import app.rakho.domain.edit.TimelineEditor
import app.rakho.domain.export.FailureKind
import app.rakho.domain.export.JobState
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.Timeline
import app.rakho.domain.render.OutputProfile
import app.rakho.export.RunOutcome
import app.rakho.media.ProbeResult
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * End-to-end export of the Dhaka Diaries fixture on a device or emulator with the production
 * coordinator, Media3 and the device's own codecs. Run by tools/ci/emulator_export.sh, which
 * pushes the fixture, passes `fixtureDir` and pulls the exported files for tools/fixture/verify.py.
 *
 * 1. Standard export: one pass, published to the gallery.
 * 2. Rescue export with a failure injected at input frame 1,020: ten sections (960 frames)
 *    are committed, the job fails at 1,020, a resume renders only the last two and the
 *    result is published once.
 */
@RunWith(AndroidJUnit4::class)
class ExportEndToEndTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val graph = context.graph
    private val args = InstrumentationRegistry.getArguments()

    /**
     * Copies the pushed fixture into app storage through the instrumentation's shell identity:
     * apps may not read /data/local/tmp directly under SELinux, but the shell can.
     */
    @org.junit.Before
    @org.junit.After
    fun disarm() {
        // A test that stops early must not leave a fault armed for the next one.
        FaultInjection.armedFrame = null
    }

    private fun fixtureDir(): File {
        val remote = args.getString("fixtureDir") ?: "/data/local/tmp/rakho-fixture"
        val local = File(context.filesDir, "fixture-src").apply { deleteRecursively(); mkdirs() }
        val listing = shell("ls $remote").lines().map { it.trim() }.filter { it.isNotEmpty() }
        assumeTrue("fixture not pushed to $remote", "project.json" in listing)
        for (name in listing) File(local, name).outputStream().use { out -> shellStream("cat $remote/$name").use { it.copyTo(out) } }
        return local
    }

    private fun shellStream(command: String): java.io.InputStream =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command))

    private fun shell(command: String): String = shellStream(command).bufferedReader().readText()

    private fun importFixture(dir: File): Pair<String, Timeline> = runBlocking {
        val project = JSONObject(File(dir, "project.json").readText())
        val local = File(context.filesDir, "fixture").apply { mkdirs() }
        val ids = mutableListOf<SourceId>()
        val clips = project.getJSONArray("clips")
        val infos = mutableMapOf<SourceId, app.rakho.domain.model.SourceInfo>()
        for (i in 0 until clips.length()) {
            val name = clips.getJSONObject(i).getString("file")
            val copy = File(local, name).also { File(dir, name).copyTo(it, overwrite = true) }
            val id = SourceId("fixture-$i")
            val probe = graph.prober.probe(id, Uri.fromFile(copy)) as ProbeResult.Readable
            val info = probe.info.copy(contentDigest = graph.prober.digest(Uri.fromFile(copy)))
            graph.sources.save(info, Uri.fromFile(copy).toString(), name, "video/mp4", GrantState.PERSISTED)
            infos[id] = info
            ids += id
        }
        var n = 0
        val editor = TimelineEditor({ infos[it] }, IdGenerator { "e2e-${++n}" })
        val timeline = (editor.addClips(Timeline(), 0, ids) as EditResult.Applied).timeline
        val projectId = UUID.randomUUID().toString()
        val draft = graph.projects.create(projectId, "Dhaka Diaries e2e", timeline)
        draft.revision.id.toString() to timeline
    }

    private fun profileFor(dir: File): OutputProfile {
        val canvas = JSONObject(File(dir, "project.json").readText()).getJSONObject("canvas")
        val w = canvas.getInt("width")
        val h = canvas.getInt("height")
        return OutputProfile(width = w, height = h, videoBitrate = (w.toLong() * h * 6).toInt().coerceAtLeast(1_000_000))
    }

    /** Results go to app-private storage; the CI script reads them with `run-as`. */
    private fun pullable(name: String, uri: String) {
        val out = File(File(context.filesDir, "e2e").apply { mkdirs() }, name)
        context.contentResolver.openInputStream(Uri.parse(uri))!!.use { input -> out.outputStream().use { input.copyTo(it) } }
    }

    /**
     * Opens the real editor on the fixture project and plays the preview. Preview 0.1.14 crashed
     * here: CompositionPlayer requires each item's source duration, which export does not.
     */
    @Test
    fun editorPreviewPlays() = runBlocking {
        val dir = fixtureDir()
        val (revision, _) = importFixture(dir)
        val projectId = graph.projects.loadRevision(revision.toLong())!!.first.projectId
        val vm = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { app.rakho.ui.editor.EditorViewModel(graph, projectId) }
        try {
            val ready = kotlinx.coroutines.withTimeoutOrNull(30_000) {
                while (true) {
                    val state = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        Triple(vm.state.value.loading, vm.state.value.previewUnavailable, vm.player.playbackState)
                    }
                    assertEquals("preview reported unavailable", false, state.second)
                    if (!state.first && state.third == androidx.media3.common.Player.STATE_READY) break
                    kotlinx.coroutines.delay(100)
                }
            }
            assertEquals("preview never became ready", Unit, ready)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { vm.player.play() }
            kotlinx.coroutines.delay(1_500)
            val position = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { vm.player.currentPosition }
            assertEquals("preview did not advance (position $position ms)", true, position > 200)
            assertEquals(false, vm.state.value.previewUnavailable)
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { vm.player.release() }
        }
    }

    /** Repeated because the failure it guards against was intermittent (see docs/export-rescue-proof.md). */
    @Test
    fun standardExport() = runBlocking {
        val dir = fixtureDir()
        repeat(REPEATS) { i ->
            val (revision, timeline) = importFixture(dir)
            val job = graph.exports.startOrGet(UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                graph.projects.loadRevision(revision.toLong())!!.first.projectId, revision.toLong(), profileFor(dir),
                timeline.durationFrames, rescueEnabled = false).job
            val outcome = graph.coordinator.run(job.id)
            assertEquals("job ended as ${graph.exports.get(job.id)}", RunOutcome.COMPLETED, outcome)
            pullable("standard-${i + 1}.mp4", graph.exports.get(job.id)!!.outputUri!!)
        }
    }

    @Test
    fun rescueAfterFailureAtFrame1020() = runBlocking {
        val dir = fixtureDir()
        val (revision, timeline) = importFixture(dir)
        val projectId = graph.projects.loadRevision(revision.toLong())!!.first.projectId
        val job = graph.exports.startOrGet(UUID.randomUUID().toString(), UUID.randomUUID().toString(), projectId,
            revision.toLong(), profileFor(dir), timeline.durationFrames, rescueEnabled = true).job

        FaultInjection.armedFrame = 1020
        assertEquals(RunOutcome.FAILED, graph.coordinator.run(job.id))
        val failed = graph.exports.get(job.id)!!
        assertEquals(JobState.FAILED, failed.state)
        assertEquals("failure was ${failed.failure}", FailureKind.DECODE_ERROR, failed.failure!!.kind)
        assertEquals(1020L, failed.failure!!.frame)
        assertEquals(960L, failed.verifiedFrames)
        // Sections never cross a cut: everything before 32 s is 10 sections (960 frames).
        val before = graph.exports.sections(job.id)
        assertEquals(10, before.size)

        graph.coordinator.resume(job.id)
        val outcome = graph.coordinator.run(job.id)
        assertEquals("job ended as ${graph.exports.get(job.id)}", RunOutcome.COMPLETED, outcome)
        val done = graph.exports.get(job.id)!!
        assertEquals(JobState.COMPLETED, done.state)
        pullable("rescued.mp4", done.outputUri!!)
        // Report what was reused for the evidence artifact.
        File(File(context.filesDir, "e2e").apply { mkdirs() }, "rescue.json").writeText(
            JSONObject(mapOf("reusedSections" to before.size, "verifiedBeforeResume" to failed.verifiedFrames,
                "failureFrame" to failed.failure!!.frame, "attempts" to done.attemptNumber)).toString(),
        )
    }

    private companion object {
        const val REPEATS = 3
    }
}
