package app.rakho

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.rakho.speech.SpeechAvailability
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/**
 * Issue #42 on a device: Bangla speech becomes Bangla words. The model downloads (94 MB) and
 * passes its checksums; the recording is real speech, a tone for three seconds, then the same
 * speech again, because sentences after other sound were the ones that lost words. The outcome
 * goes to files/e2e/bangla-result.txt for the CI summary.
 */
@RunWith(AndroidJUnit4::class)
class BanglaSpeechDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun downloadsTheModelAndRecognisesBanglaBeforeAndAfterOtherSound() {
        runBlocking {
            val speech = File(context.cacheDir, "bangla-speech.m4a")
            InstrumentationRegistry.getInstrumentation().context.assets.open("bangla-speech.m4a").use { i -> speech.outputStream().use(i::copyTo) }
            val graph = context.graph
            val engine = graph.sherpaSpeech
            val bangla = Locale.forLanguageTag("bn-BD")
            graph.voskSpeech.store.delete(engine.models.single().name)
            assertEquals(SpeechAvailability.UNAVAILABLE, graph.voskSpeech.availability(bangla))
            assertEquals(SpeechAvailability.DOWNLOADABLE, engine.availability(bangla))
            withTimeout(10 * 60_000L) { engine.download(bangla) { _, _ -> } }
            assertEquals(SpeechAvailability.AVAILABLE, engine.availability(bangla))

            val started = System.nanoTime()
            val words = withTimeout(5 * 60_000L) { engine.transcribe(speech, bangla) {} }
            val seconds = (System.nanoTime() - started) / 1e9
            File(File(context.filesDir, "e2e").apply { mkdirs() }, "bangla-result.txt").writeText(
                "API ${android.os.Build.VERSION.SDK_INT}: 17 s of sound in %.1f s\n".format(seconds) + words.joinToString(" ") { it.text } + "\n",
            )
            // "...জিজ্ঞেস করো না বরং তুমি তোমার দেশের জন্য...": once near the start, once after the tone at 10 s.
            for (word in listOf("জিজ্ঞেস", "বরং", "দেশের")) {
                val times = words.filter { it.text == word }.map { it.startMs }
                assertTrue("$word before the tone: $words", times.any { it < 7_500 })
                assertTrue("$word after the tone: $words", times.any { it > 9_500 })
            }
            assertTrue("word times rise: $words", words.zipWithNext().all { (a, b) -> a.startMs <= b.startMs })
        }
    }
}
