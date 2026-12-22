package app.rakho.speech

import androidx.media3.transformer.ExportException
import app.rakho.domain.layout.CaptionDraft
import app.rakho.domain.layout.CaptionSegmenter
import app.rakho.domain.model.Timeline
import com.google.mlkit.genai.common.GenAiException
import kotlinx.coroutines.CancellationException
import java.io.File
import java.util.Locale

/**
 * Captions from the speech in a video (issue #107): the clips' own sound (as mixed, without
 * music, so word times are timeline times) is rendered to a file, recognised on the phone with
 * word timings, and split into readable captions by [CaptionSegmenter].
 *
 * If an engine fails, the next one that can do the language takes over in the same run
 * (issue #46).
 *
 * @param renderSpeech writes the timeline's spoken audio to the given file.
 */
class AutoCaptions(private val engine: SpeechEngine, private val renderSpeech: suspend (Timeline, File) -> Unit) {
    sealed interface Progress {
        data class Downloading(val done: Long, val total: Long?) : Progress
        data object Preparing : Progress
        data class Listening(val heard: String) : Progress
    }

    sealed class Failure(message: String) : Exception(message) {
        /** This phone can't recognise speech in the language. */
        class Unavailable(val locale: Locale) : Failure("speech in $locale unavailable")
        /** No clip has sound, or nothing was recognised. */
        class NoSpeech : Failure("no speech")
        /**
         * Every engine that could be tried failed. [detail] says at which step and how, safe to
         * show and share: exception names and codes only, never their messages.
         */
        class Stopped(val step: Step, val detail: String, cause: Throwable) : Failure(detail) {
            init { initCause(cause) }
        }
    }

    enum class Step { DOWNLOAD, SOUND, LISTEN }

    suspend fun run(timeline: Timeline, hasSound: Boolean, locale: Locale, workDir: File, onProgress: (Progress) -> Unit = {}): List<CaptionDraft> {
        if (!hasSound) throw Failure.NoSpeech()
        if (engine.availability(locale) == SpeechAvailability.UNAVAILABLE) throw Failure.Unavailable(locale)
        val audio = File(workDir.apply { mkdirs() }, "speech.m4a")
        val failures = mutableListOf<String>()
        var step = Step.DOWNLOAD
        var rendered = false
        try {
            while (true) {
                try {
                    step = Step.DOWNLOAD
                    if (engine.availability(locale) != SpeechAvailability.AVAILABLE) {
                        engine.download(locale) { done, total -> onProgress(Progress.Downloading(done, total)) }
                    }
                    if (!rendered) {
                        step = Step.SOUND
                        onProgress(Progress.Preparing)
                        renderSpeech(timeline.copy(music = null), audio)
                        rendered = true
                    }
                    step = Step.LISTEN
                    var heard = false
                    val words = engine.transcribe(audio, locale) { heard = heard || it.isNotBlank(); onProgress(Progress.Listening(it)) }
                    val drafts = CaptionSegmenter.segment(words, timeline.rate, timeline.durationFrames)
                    if (drafts.isNotEmpty()) return drafts
                    // Text without word times can't be placed; another engine may have them.
                    if (!heard || !engine.useAnother(locale)) throw Failure.NoSpeech()
                    failures += "LISTEN no word times"
                } catch (e: Throwable) {
                    // LinkageError: a recogniser's native library that doesn't load on this phone.
                    if (e is CancellationException || e is Failure || (e !is Exception && e !is LinkageError)) throw e
                    failures += "$step ${describe(e)}"
                    // The clips' sound is the same for every engine.
                    if (step == Step.SOUND || !engine.useAnother(locale)) throw Failure.Stopped(step, failures.joinToString("; "), e)
                }
            }
        } finally {
            audio.delete()
        }
    }

    companion object {
        /** An exception as names and codes: "ExportException ERROR_CODE_DECODING_FAILED < IOException". */
        @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
        fun describe(e: Throwable): String = generateSequence(e) { it.cause }.take(4).joinToString(" < ") {
            it.javaClass.simpleName + when (it) {
                is GenAiException -> " ${it.errorCode}"
                is ExportException -> " ${it.errorCodeName}"
                else -> ""
            }
        }

        /**
         * Spoken languages offered; each is checked on the phone and only those it can do are
         * shown. Broad on purpose: recognition support differs between phones and updates.
         */
        val CANDIDATES: List<Locale> = listOf(
            "en-US", "en-GB", "en-IN", "es-ES", "es-US", "fr-FR", "de-DE", "it-IT", "pt-BR", "pt-PT", "nl-NL", "sv-SE",
            "da-DK", "nb-NO", "fi-FI", "pl-PL", "cs-CZ", "ro-RO", "hu-HU", "el-GR", "ru-RU", "uk-UA", "tr-TR", "ar-SA",
            "ar-EG", "he-IL", "fa-IR", "hi-IN", "bn-BD", "bn-IN", "ur-PK", "ta-IN", "te-IN", "mr-IN", "gu-IN", "kn-IN",
            "ml-IN", "th-TH", "vi-VN", "id-ID", "ms-MY", "fil-PH", "ja-JP", "ko-KR", "zh-CN", "zh-TW", "sw-KE",
        ).map(Locale::forLanguageTag)

        /** [CANDIDATES] plus every language an offline model exists for (issue #112). */
        fun candidates(offline: List<Locale>): List<Locale> =
            (CANDIDATES + offline.filter { o -> CANDIDATES.none { it.language == o.language } }).distinct()
    }
}
