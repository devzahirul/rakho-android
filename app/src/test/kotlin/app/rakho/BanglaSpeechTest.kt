package app.rakho

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.rakho.domain.layout.TimedWord
import app.rakho.speech.ModelFile
import app.rakho.speech.PauseTranscriber
import app.rakho.speech.SherpaSpeechEngine
import app.rakho.speech.SpeechAvailability
import app.rakho.speech.SpeechModelStore
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

/** Issue #42: Bangla speech recognition on phones without Google's recogniser. */
@RunWith(RobolectricTestRunner::class)
class BanglaSpeechTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(name: String, text: String, sha256: String? = null): ModelFile {
        val f = File(tmp.root, "remote-$name").apply { writeText(text) }
        val sum = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        return ModelFile(name, f.toURI().toURL().toString(), text.length.toLong(), sha256 ?: sum)
    }

    @Test
    fun `Bangla is offered for every country, and nothing else`(): Unit = runBlocking {
        val store = SpeechModelStore(tmp.newFolder("models"))
        val engine = SherpaSpeechEngine(ApplicationProvider.getApplicationContext<Context>(), store)
        for (tag in listOf("bn-BD", "bn-IN")) assertThat(engine.availability(Locale.forLanguageTag(tag))).isEqualTo(SpeechAvailability.DOWNLOADABLE)
        assertThat(engine.availability(Locale.US)).isEqualTo(SpeechAvailability.UNAVAILABLE)
        val model = engine.models.single()
        assertThat(model.files.map { it.name }).containsExactly("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt")
        File(store.dir(model.name).apply { mkdirs() }, ".rakho-ready").writeText("")
        assertThat(engine.availability(Locale.forLanguageTag("bn-BD"))).isEqualTo(SpeechAvailability.AVAILABLE)
    }

    @Test
    fun `a model of several files installs once all match, with one running total`() {
        val store = SpeechModelStore(tmp.newFolder("models"))
        val progress = mutableListOf<Pair<Long, Long?>>()
        store.install("bn", listOf(file("a", "12345"), file("b", "678"))) { done, total -> progress += done to total }
        assertThat(progress).containsExactly(5L to 8L, 8L to 8L).inOrder()
        assertThat(File(store.dir("bn"), "b").readText()).isEqualTo("678")
        assertThat(store.installed()).containsExactly("bn")
    }

    @Test
    fun `a changed file is refused and nothing is left behind`() {
        val root = tmp.newFolder("models")
        val store = SpeechModelStore(root)
        assertThrows(IOException::class.java) { store.install("bn", listOf(file("a", "good"), file("b", "tampered", sha256 = "0".repeat(64)))) }
        assertThat(store.isInstalled("bn")).isFalse()
        assertThat(root.list()).isEmpty()
    }

    @Test
    fun `cancelling stops the download and leaves nothing`() {
        val root = tmp.newFolder("models")
        Thread.currentThread().interrupt()
        assertThrows(InterruptedException::class.java) { SpeechModelStore(root).install("bn", listOf(file("a", "x"))) }
        assertThat(root.list()).isEmpty()
    }

    @Test
    fun `pieces join into words with times on the video's clock`() {
        val pieces = listOf(" তো" to 0.0f, "মার" to 0.3f, " " to 0.64f, "দেশ" to 0.72f, "<unk>" to 0.9f, "▁কি" to 1.6f)
        assertThat(PauseTranscriber.words(pieces, offsetSamples = 32_000))
            .containsExactly(TimedWord("তোমার", 2_000), TimedWord("দেশ", 2_640), TimedWord("কি", 3_600)).inOrder()
        assertThat(PauseTranscriber.words(emptyList(), 0)).isEmpty()
    }

    @Test
    fun `a first piece placed before the speech began is moved next to it`() {
        val words = PauseTranscriber.words(listOf(" এ" to 0f, "দি" to 1.0f, " মি" to 1.5f, "ঃ" to 2.4f), 0)
        assertThat(words.map { it.text }).containsExactly("এদি", "মিঃ").inOrder()
        assertThat(words[0].startMs).isEqualTo(800)
        assertThat(words[1].startMs).isEqualTo(1_500)
    }

    /** Hears one word a second in; pauses once it has had [pauseAt] samples. */
    private class FakeListener(private val pauseAt: Int) : PauseTranscriber.Listener {
        var samples = 0
        var closed = false
        override fun accept(samples: FloatArray) { this.samples += samples.size }
        override val paused get() = samples >= pauseAt
        override fun finish() = Unit
        override fun heard() = if (samples > 16_000) listOf(" word" to 1f) else emptyList()
        override fun close() { closed = true }
    }

    @Test
    fun `each pause starts a new listener that hears the last half second again`() {
        val opened = mutableListOf<FakeListener>()
        val heard = mutableListOf<String>()
        val transcriber = PauseTranscriber({ FakeListener(48_000).also { opened += it } }, heard::add)
        // 5 s of sound: a pause at 3 s, and the second listener starts at 2.5 s.
        val words = transcriber.use { t -> repeat(50) { t.push(ShortArray(1_600)) }; t.push(ShortArray(0)); t.finish() }
        assertThat(opened).hasSize(2)
        assertThat(opened.all { it.closed }).isTrue()
        assertThat(words).containsExactly(TimedWord("word", 1_000), TimedWord("word", 3_500)).inOrder()
        assertThat(heard.first()).isEqualTo("word")
        assertThat(heard.last()).isEqualTo("word word")
    }
}
