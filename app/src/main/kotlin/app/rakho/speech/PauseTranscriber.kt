package app.rakho.speech

import app.rakho.domain.layout.TimedWord

/**
 * Words with times from a streaming recogniser, started afresh at every pause.
 *
 * One listener for a whole video lost the first words of sentences that followed noise or music:
 * in a measured comparison 11 of 54 sentences came out badly wrong, and none when it starts
 * afresh. Each new listener first hears the last [OVERLAP] of sound again, because the old one
 * may not have decoded its newest audio yet; that part is always inside the pause.
 */
internal class PauseTranscriber(private val open: () -> Listener, private val onHeard: (String) -> Unit = {}) : AutoCloseable {
    /** One run of a streaming recogniser over 16 kHz mono sound. */
    interface Listener : AutoCloseable {
        fun accept(samples: FloatArray)
        /** Whether it has heard [PAUSE_SECONDS] without speech. */
        val paused: Boolean
        /** No more sound: decode what is left. */
        fun finish()
        /** Pieces of words, each with its time in seconds since this listener opened. */
        fun heard(): List<Pair<String, Float>>
    }

    private val words = mutableListOf<TimedWord>()
    private var listener = open()
    /** Samples received, and how many of them came before this listener's first. */
    private var received = 0L
    private var offset = 0L
    private var recent = FloatArray(0)
    private var sinceReport = 0

    fun push(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        val samples = FloatArray(pcm.size) { pcm[it] / 32768f }
        listener.accept(samples)
        received += samples.size
        recent = (recent + samples).let { if (it.size > OVERLAP) it.copyOfRange(it.size - OVERLAP, it.size) else it }
        sinceReport += samples.size
        if (listener.paused) {
            words += words(listener.heard(), offset)
            listener.close()
            offset = received - recent.size
            listener = open()
            listener.accept(recent)
            report(emptyList())
        } else if (sinceReport >= Pcm16k.RATE) {
            report(words(listener.heard(), offset))
        }
    }

    /** The rest of the words, and so all of them. */
    fun finish(): List<TimedWord> {
        // The model looks ahead: without sound after the last word, it would not come out.
        listener.accept(FloatArray(Pcm16k.RATE * 2 / 3))
        listener.finish()
        words += words(listener.heard(), offset)
        return words
    }

    override fun close() = listener.close()

    private fun report(current: List<TimedWord>) {
        sinceReport = 0
        val text = (words.takeLast(40) + current).joinToString(" ") { it.text }
        if (text.isNotEmpty()) onHeard(text.takeLast(200))
    }

    companion object {
        const val PAUSE_SECONDS = 1.2f
        /** Half a second. */
        private const val OVERLAP = Pcm16k.RATE / 2
        /** A gap inside the first word longer than this means its first piece was timed too early. */
        private const val EARLY_GAP = 0.4f
        private const val LEAD_IN = 0.2f

        /** Joins pieces into words: a piece that starts with a space (or "▁") starts a word. */
        fun words(pieces: List<Pair<String, Float>>, offsetSamples: Long): List<TimedWord> {
            val offsetMs = offsetSamples * 1000 / Pcm16k.RATE
            val result = mutableListOf<TimedWord>()
            var text = StringBuilder()
            var start = 0f
            var count = 0
            fun flush() {
                if (text.isNotEmpty()) result += TimedWord(text.toString(), offsetMs + (start * 1000).toLong())
                text = StringBuilder()
                count = 0
            }
            for ((piece, time) in pieces) {
                if (piece == "<unk>") continue
                if (piece.startsWith(" ") || piece.startsWith("▁")) flush()
                val letters = piece.trim(' ', '▁')
                // Models put the very first piece at the start of the sound, before the speech.
                if (count == 1 && result.isEmpty() && time - start > EARLY_GAP) start = time - LEAD_IN
                if (count == 0) start = time
                count++
                text.append(letters)
            }
            flush()
            return result
        }
    }
}
