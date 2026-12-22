package app.rakho.speech

import android.content.Context
import app.rakho.domain.layout.TimedWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.Locale

/**
 * Offline speech recognition on any phone with Vosk (issue #112): one small model per
 * language, downloaded once into app storage, run on the CPU with per-word timings.
 */
class VoskSpeechEngine(context: Context) : SpeechEngine {
    val models: List<VoskModel> = VoskCatalog.parse(context.assets.open("vosk-models.json").bufferedReader().use { it.readText() })
    val store = SpeechModelStore(File(context.filesDir, "speech-models"))

    override suspend fun availability(locale: Locale): SpeechAvailability {
        val model = VoskCatalog.forLocale(models, locale) ?: return SpeechAvailability.UNAVAILABLE
        return if (store.isInstalled(model)) SpeechAvailability.AVAILABLE else SpeechAvailability.DOWNLOADABLE
    }

    override suspend fun download(locale: Locale, onProgress: (Long, Long?) -> Unit) = runInterruptible(Dispatchers.IO) {
        val model = VoskCatalog.forLocale(models, locale) ?: error("no speech model for $locale")
        store.install(model, onProgress)
    }

    override suspend fun transcribe(audio: File, locale: Locale, onHeard: (String) -> Unit): List<TimedWord> = withContext(Dispatchers.Default) {
        val model = VoskCatalog.forLocale(models, locale)?.takeIf(store::isInstalled) ?: error("speech model for $locale not installed")
        val words = mutableListOf<TimedWord>()
        Model(store.dir(model).path).use { m ->
            Recognizer(m, Pcm16k.RATE.toFloat()).use { r ->
                r.setWords(true)
                SpeechAudio.decode(audio) { pcm ->
                    if (pcm.isNotEmpty() && r.acceptWaveForm(pcm, pcm.size)) {
                        words += parse(r.result)
                        onHeard(words.joinToString(" ") { it.text }.takeLast(200))
                    }
                }
                words += parse(r.finalResult)
            }
        }
        words
    }

    companion object {
        /** Words with start times from a Vosk result: {"result":[{"word":"good","start":1.02,...}],"text":"..."}. */
        fun parse(json: String): List<TimedWord> {
            val result = JSONObject(json).optJSONArray("result") ?: return emptyList()
            return List(result.length()) { i ->
                val w = result.getJSONObject(i)
                TimedWord(w.getString("word"), (w.getDouble("start") * 1000).toLong())
            }
        }
    }
}

/**
 * Google's on-device engine where the phone has it (better quality), Vosk everywhere else
 * (issue #112). The choice is made per language and remembered for its download and run.
 */
class CompositeSpeechEngine(private val primary: SpeechEngine, private val fallback: SpeechEngine) : SpeechEngine {
    private val chosen = HashMap<Locale, SpeechEngine>()

    private suspend fun pick(locale: Locale): Pair<SpeechEngine, SpeechAvailability> {
        val first = try { primary.availability(locale) } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            SpeechAvailability.UNAVAILABLE
        }
        val pair = if (first != SpeechAvailability.UNAVAILABLE) primary to first else fallback to fallback.availability(locale)
        synchronized(chosen) { chosen[locale] = pair.first }
        return pair
    }

    private suspend fun engine(locale: Locale) = synchronized(chosen) { chosen[locale] } ?: pick(locale).first

    override suspend fun availability(locale: Locale) = pick(locale).second
    override suspend fun download(locale: Locale, onProgress: (Long, Long?) -> Unit) = engine(locale).download(locale, onProgress)
    override suspend fun transcribe(audio: File, locale: Locale, onHeard: (String) -> Unit) = engine(locale).transcribe(audio, locale, onHeard)
}
