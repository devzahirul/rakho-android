package app.rakho.speech

import android.content.Context
import app.rakho.domain.layout.TimedWord
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** A streaming Zipformer model for one language, whatever the country. */
data class SherpaModel(val locale: Locale, val name: String, val files: List<ModelFile>)

/** The models in assets/sherpa-models.json (also checked in CI). */
object SherpaCatalog {
    fun parse(json: String): List<SherpaModel> {
        val list = JSONObject(json).getJSONArray("models")
        return List(list.length()) { i ->
            val m = list.getJSONObject(i)
            val files = m.getJSONArray("files")
            SherpaModel(Locale.forLanguageTag(m.getString("locale")), m.getString("name"), List(files.length()) { j ->
                val f = files.getJSONObject(j)
                val path = f.getString("path")
                ModelFile(path.substringAfterLast('/'), m.getString("base") + path, f.getLong("bytes"), f.getString("sha256"))
            })
        }
    }
}

/**
 * Offline speech recognition with sherpa-onnx (issue #42), for languages Vosk's own engine has
 * no model for: Bangla. Same makers and same behaviour as [VoskSpeechEngine]: one model,
 * downloaded once into the same folder, run on the CPU with word timings.
 */
class SherpaSpeechEngine(context: Context, private val store: SpeechModelStore) : SpeechEngine {
    val models: List<SherpaModel> = SherpaCatalog.parse(context.assets.open("sherpa-models.json").bufferedReader().use { it.readText() })

    private fun model(locale: Locale) = models.firstOrNull { it.locale.language == locale.language }

    override suspend fun availability(locale: Locale): SpeechAvailability {
        val model = model(locale) ?: return SpeechAvailability.UNAVAILABLE
        return if (store.isInstalled(model.name)) SpeechAvailability.AVAILABLE else SpeechAvailability.DOWNLOADABLE
    }

    override suspend fun download(locale: Locale, onProgress: (Long, Long?) -> Unit) = runInterruptible(Dispatchers.IO) {
        val model = model(locale) ?: error("no speech model for $locale")
        store.install(model.name, model.files, onProgress)
    }

    override suspend fun transcribe(audio: File, locale: Locale, onHeard: (String) -> Unit): List<TimedWord> = withContext(Dispatchers.Default) {
        val model = model(locale)?.takeIf { store.isInstalled(it.name) } ?: error("speech model for $locale not installed")
        val recognizer = recognizer(store.dir(model.name))
        try {
            val transcriber = PauseTranscriber({ SherpaListener(recognizer) }, onHeard)
            transcriber.use { t ->
                SpeechAudio.decode(audio, t::push)
                t.finish()
            }
        } finally {
            recognizer.release()
        }
    }

    private fun recognizer(dir: File): OnlineRecognizer {
        fun path(name: String) = File(dir, name).path
        val pause = PauseTranscriber.PAUSE_SECONDS
        return OnlineRecognizer(config = OnlineRecognizerConfig(
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(path("encoder.onnx"), path("decoder.onnx"), path("joiner.onnx")),
                tokens = path("tokens.txt"), modelType = "zipformer2", numThreads = 2,
            ),
            // Only real pauses end a section: never a length limit, which could cut a word.
            endpointConfig = EndpointConfig(
                EndpointRule(false, pause, 0f), EndpointRule(true, pause, 0f), EndpointRule(false, 0f, Float.MAX_VALUE),
            ),
        ))
    }

    private class SherpaListener(private val recognizer: OnlineRecognizer) : PauseTranscriber.Listener {
        private val stream = recognizer.createStream()
        private fun decode() { while (recognizer.isReady(stream)) recognizer.decode(stream) }
        override fun accept(samples: FloatArray) { stream.acceptWaveform(samples, Pcm16k.RATE); decode() }
        override val paused get() = recognizer.isEndpoint(stream)
        override fun finish() { stream.inputFinished(); decode() }
        override fun heard() = recognizer.getResult(stream).let { r -> r.tokens.zip(r.timestamps.toList()) }
        override fun close() = stream.release()
    }
}
