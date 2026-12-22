package app.rakho

import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.milliseconds
import java.net.UnknownHostException
import java.io.IOException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import app.rakho.speech.failWhenSilentFor
import app.rakho.speech.SpeechStalledException
import app.rakho.speech.CompositeSpeechEngine
import app.rakho.domain.layout.TimedWord
import app.rakho.domain.model.Clip
import app.rakho.domain.model.ClipId
import app.rakho.domain.model.MusicTrack
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.Timeline
import app.rakho.speech.AutoCaptions
import app.rakho.speech.SpeechAvailability
import app.rakho.speech.SpeechEngine
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

/** Issue #107: speech to captions, with a fake recogniser. */
class AutoCaptionsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val timeline = Timeline(clips = listOf(Clip(ClipId("1"), SourceId("a"), 0, 300)), music = MusicTrack(SourceId("m")))

    private class Fake(var status: SpeechAvailability, private val words: List<TimedWord>) : SpeechEngine {
        val downloads = mutableListOf<Locale>()
        var heardFile: File? = null
        override suspend fun availability(locale: Locale) = status
        override suspend fun download(locale: Locale, onProgress: (Long, Long?) -> Unit) {
            onProgress(0, 100); onProgress(100, 100); downloads += locale; status = SpeechAvailability.AVAILABLE
        }
        override suspend fun transcribe(audio: File, locale: Locale, onHeard: (String) -> Unit): List<TimedWord> {
            heardFile = audio
            assertThat(audio.readText()).isEqualTo("speech")
            onHeard("Good morning")
            return words
        }
    }

    private val rendered = mutableListOf<Timeline>()
    private val render: suspend (Timeline, File) -> Unit = { t, f -> rendered += t; f.writeText("speech") }
    private val speech = listOf(TimedWord("Good", 1_000), TimedWord("morning.", 1_300), TimedWord("Welcome!", 2_600))

    @Test
    fun `speech becomes timed captions from the clips' own sound`(): Unit = runBlocking {
        val engine = Fake(SpeechAvailability.AVAILABLE, speech)
        val progress = mutableListOf<AutoCaptions.Progress>()
        val drafts = AutoCaptions(engine, render).run(timeline, hasSound = true, Locale.US, tmp.root) { progress += it }
        assertThat(drafts.map { it.text }).containsExactly("Good morning.", "Welcome!").inOrder()
        assertThat(drafts[0].range.start).isEqualTo(30)
        // Music is left out of what the recogniser hears; the temporary file is removed.
        assertThat(rendered.single().music).isNull()
        assertThat(engine.heardFile!!.exists()).isFalse()
        assertThat(engine.downloads).isEmpty()
        assertThat(progress).containsExactly(AutoCaptions.Progress.Preparing, AutoCaptions.Progress.Listening("Good morning")).inOrder()
    }

    @Test
    fun `a language that needs its model is downloaded first`(): Unit = runBlocking {
        val engine = Fake(SpeechAvailability.DOWNLOADABLE, speech)
        val progress = mutableListOf<AutoCaptions.Progress>()
        AutoCaptions(engine, render).run(timeline, true, Locale.US, tmp.root) { progress += it }
        assertThat(engine.downloads).containsExactly(Locale.US)
        assertThat(progress.first()).isEqualTo(AutoCaptions.Progress.Downloading(0, 100))
    }

    @Test
    fun `a language this phone can't do, no sound, or no words are explained`() {
        assertThrows(AutoCaptions.Failure.Unavailable::class.java) {
            runBlocking { AutoCaptions(Fake(SpeechAvailability.UNAVAILABLE, speech), render).run(timeline, true, Locale.US, tmp.root) }
        }
        assertThrows(AutoCaptions.Failure.NoSpeech::class.java) {
            runBlocking { AutoCaptions(Fake(SpeechAvailability.AVAILABLE, speech), render).run(timeline, false, Locale.US, tmp.root) }
        }
        assertThrows(AutoCaptions.Failure.NoSpeech::class.java) {
            runBlocking { AutoCaptions(Fake(SpeechAvailability.AVAILABLE, emptyList()), render).run(timeline, true, Locale.US, tmp.root) }
        }
        assertThat(tmp.root.listFiles().orEmpty().flatMap { it.listFiles().orEmpty().toList() }).isEmpty()
    }

    @Test
    fun `the offered languages are many and well formed`() {
        assertThat(AutoCaptions.CANDIDATES.size).isAtLeast(40)
        assertThat(AutoCaptions.CANDIDATES.map { it.language }).containsAtLeast("en", "bn", "hi", "es", "ar", "zh")
        assertThat(AutoCaptions.CANDIDATES.distinct()).hasSize(AutoCaptions.CANDIDATES.size)
    }

    /** Says it can do every language, then does what [download] and [listen] do. */
    private class Scripted(var status: SpeechAvailability, val download: () -> Unit = {}, val listen: ((String) -> Unit) -> List<TimedWord>) : SpeechEngine {
        var listened = 0
        override suspend fun availability(locale: Locale) = status
        override suspend fun download(locale: Locale, onProgress: (Long, Long?) -> Unit) { download(); status = SpeechAvailability.AVAILABLE }
        override suspend fun transcribe(audio: File, locale: Locale, onHeard: (String) -> Unit): List<TimedWord> { listened++; return listen(onHeard) }
    }

    private fun captions(first: SpeechEngine, second: SpeechEngine) =
        runBlocking { AutoCaptions(CompositeSpeechEngine(first, second), render).run(timeline, true, Locale.US, tmp.root).map { it.text } }

    @Test
    fun `when the first engine can't download, fails, won't load or gives no times, the offline one takes over`() {
        val broken = listOf(
            Scripted(SpeechAvailability.DOWNLOADABLE, download = { throw IOException("x") }) { error("not reached") },
            Scripted(SpeechAvailability.AVAILABLE) { throw IOException("x") },
            Scripted(SpeechAvailability.AVAILABLE) { throw UnsatisfiedLinkError("x") },
            Scripted(SpeechAvailability.AVAILABLE) { heard -> heard("Good morning"); emptyList() },
        )
        for (first in broken) {
            rendered.clear()
            val second = Scripted(SpeechAvailability.DOWNLOADABLE) { speech }
            assertThat(captions(first, second)).containsExactly("Good morning.", "Welcome!").inOrder()
            assertThat(second.listened).isEqualTo(1)
            // The sound is extracted once, whichever engine listens.
            assertThat(rendered).hasSize(1)
        }
    }

    @Test
    fun `an engine that failed isn't asked again for that language, others still are`(): Unit = runBlocking {
        val first = Scripted(SpeechAvailability.AVAILABLE) { throw IOException("x") }
        val both = CompositeSpeechEngine(first, Scripted(SpeechAvailability.DOWNLOADABLE) { speech })
        repeat(2) { AutoCaptions(both, render).run(timeline, true, Locale.US, tmp.root) }
        assertThat(first.listened).isEqualTo(1)
        assertThat(both.availability(Locale.FRANCE)).isEqualTo(SpeechAvailability.AVAILABLE)
    }

    @Test
    fun `the third engine is reached through nested ones`(): Unit = runBlocking {
        val fails = { Scripted(SpeechAvailability.AVAILABLE) { throw IOException("x") } }
        val all = CompositeSpeechEngine(fails(), CompositeSpeechEngine(fails(), Scripted(SpeechAvailability.AVAILABLE) { speech }))
        assertThat(AutoCaptions(all, render).run(timeline, true, Locale.US, tmp.root)).hasSize(2)
    }

    @Test
    fun `when all fail, the reason names each step and never repeats a message`() {
        val first = Scripted(SpeechAvailability.AVAILABLE) { throw IllegalStateException("secret", IOException("/sdcard/me.mp4")) }
        val second = Scripted(SpeechAvailability.DOWNLOADABLE, download = { throw UnknownHostException("host") }) { speech }
        val e = assertThrows(AutoCaptions.Failure.Stopped::class.java) { captions(first, second) }
        assertThat(e.step).isEqualTo(AutoCaptions.Step.DOWNLOAD)
        assertThat(e.detail).isEqualTo("LISTEN IllegalStateException < IOException; DOWNLOAD UnknownHostException")
        assertThat(File(tmp.root, "speech.m4a").exists()).isFalse()
    }

    @Test
    fun `sound that can't be extracted isn't blamed on the engine`() {
        val second = Scripted(SpeechAvailability.AVAILABLE) { speech }
        val both = CompositeSpeechEngine(Scripted(SpeechAvailability.AVAILABLE) { speech }, second)
        val e = assertThrows(AutoCaptions.Failure.Stopped::class.java) {
            runBlocking { AutoCaptions(both) { _, _ -> throw IOException("x") }.run(timeline, true, Locale.US, tmp.root) }
        }
        assertThat(e.step).isEqualTo(AutoCaptions.Step.SOUND)
        assertThat(second.listened).isEqualTo(0)
    }

    @Test
    fun `cancelling and silence don't start another engine`() {
        val second = Scripted(SpeechAvailability.AVAILABLE) { speech }
        assertThrows(CancellationException::class.java) { captions(Scripted(SpeechAvailability.AVAILABLE) { throw CancellationException() }, second) }
        assertThrows(AutoCaptions.Failure.NoSpeech::class.java) { captions(Scripted(SpeechAvailability.AVAILABLE) { emptyList() }, second) }
        assertThat(second.listened).isEqualTo(0)
    }

    @Test
    fun `a service that stops answering is a failure, not a cancellation`() {
        assertThrows(SpeechStalledException::class.java) {
            runBlocking { flow { emit(1); delay(60_000) }.failWhenSilentFor(50.milliseconds).collect {} }
        }
        assertThat(runBlocking { flowOf(1, 2).failWhenSilentFor(5.seconds).toList() }).containsExactly(1, 2).inOrder()
    }
}
