package app.rakho.domain.time

import kotlinx.serialization.Serializable

/**
 * A frame rate as an exact rational number, e.g. 30/1 or 30000/1001.
 *
 * Timeline positions are integer frames on the project clock. Source media offsets are
 * integer microseconds. Every conversion between the two goes through this class so
 * rounding is applied once, by one rule:
 *
 * Frame `f` occupies the real interval `[f / fps, (f + 1) / fps)`. An integer microsecond
 * `t` therefore belongs to frame `floor(t * fps / 1e6)`, and the first whole microsecond
 * inside frame `f` is `ceil(f * 1e6 / fps)`. With this rule `frameAt(startUs(f)) == f` for
 * every frame, including rates whose frame duration is not a whole number of microseconds.
 */
@Serializable
data class FrameRate(val numerator: Int, val denominator: Int = 1) {
    init {
        require(numerator > 0 && denominator > 0) { "frame rate must be positive: $numerator/$denominator" }
    }

    /** First whole microsecond inside frame [frame]. Valid for any frame index, including the end bound. */
    fun startUs(frame: Long): Long {
        require(frame >= 0) { "negative frame $frame" }
        return ceilDiv(Math.multiplyExact(Math.multiplyExact(frame, MICROS), denominator.toLong()), numerator.toLong())
    }

    /** The frame that contains microsecond [timeUs]. */
    fun frameAt(timeUs: Long): Long {
        require(timeUs >= 0) { "negative time $timeUs" }
        return Math.floorDiv(Math.multiplyExact(timeUs, numerator.toLong()), MICROS * denominator)
    }

    /**
     * The frame whose start is nearest to [timeUs]. Use for timestamps that come out of a media
     * pipeline, which can land a microsecond either side of the exact frame start.
     */
    fun nearestFrame(timeUs: Long): Long {
        require(timeUs >= 0) { "negative time $timeUs" }
        val scaled = Math.multiplyExact(timeUs, numerator.toLong()) * 2 + MICROS * denominator
        return Math.floorDiv(scaled, 2 * MICROS * denominator)
    }

    /** Number of frames needed to cover [durationUs], rounding a partial frame up. */
    fun framesCovering(durationUs: Long): Long {
        require(durationUs >= 0) { "negative duration $durationUs" }
        return ceilDiv(Math.multiplyExact(durationUs, numerator.toLong()), MICROS * denominator)
    }

    /** Whole frames that fit entirely inside [durationUs]. */
    fun wholeFramesIn(durationUs: Long): Long = frameAt(durationUs)

    /** Exact sample index at which [frame] starts. Throws if it is not an integer (e.g. 44.1 kHz at 30000/1001). */
    fun sampleAt(frame: Long, sampleRate: Int): Long {
        val num = Math.multiplyExact(Math.multiplyExact(frame, sampleRate.toLong()), denominator.toLong())
        require(num % numerator == 0L) { "frame $frame does not start on a whole sample at $sampleRate Hz" }
        return num / numerator
    }

    /** Samples per frame when that is exact, otherwise null. */
    fun samplesPerFrame(sampleRate: Int): Long? {
        val num = sampleRate.toLong() * denominator
        return if (num % numerator == 0L) num / numerator else null
    }

    override fun toString(): String = if (denominator == 1) "$numerator" else "$numerator/$denominator"

    companion object {
        const val MICROS = 1_000_000L
        val FPS_30 = FrameRate(30)
    }
}

/** A half-open range of timeline frames `[start, end)`. Empty when `start == end`. */
@Serializable
data class FrameRange(val start: Long, val end: Long) {
    init {
        require(start >= 0) { "range starts before zero: $start" }
        require(end >= start) { "range ends before it starts: [$start, $end)" }
    }

    val length: Long get() = end - start
    val isEmpty: Boolean get() = start == end

    operator fun contains(frame: Long): Boolean = frame in start until end

    fun overlaps(other: FrameRange): Boolean = start < other.end && other.start < end

    fun intersect(other: FrameRange): FrameRange? {
        val s = maxOf(start, other.start)
        val e = minOf(end, other.end)
        return if (s < e) FrameRange(s, e) else null
    }

    fun shift(delta: Long): FrameRange = FrameRange(start + delta, end + delta)

    override fun toString(): String = "[$start, $end)"

    companion object {
        fun ofLength(start: Long, length: Long) = FrameRange(start, start + length)
    }
}

/** A half-open range of microseconds `[startUs, endUs)` in a source file's own timebase. */
@Serializable
data class TimeRange(val startUs: Long, val endUs: Long) {
    init {
        require(startUs >= 0) { "range starts before zero: $startUs" }
        require(endUs >= startUs) { "range ends before it starts: [$startUs, $endUs)" }
    }

    val durationUs: Long get() = endUs - startUs

    operator fun contains(timeUs: Long): Boolean = timeUs in startUs until endUs
}

/** Formats a timeline frame as `m:ss.ff` for accessibility labels and diagnostics. */
fun formatTimecode(frame: Long, rate: FrameRate): String {
    val us = rate.startUs(frame)
    val totalSeconds = us / FrameRate.MICROS
    val withinSecond = frame - rate.frameAt(totalSeconds * FrameRate.MICROS)
    return "%d:%02d.%02d".format(totalSeconds / 60, totalSeconds % 60, withinSecond)
}

private fun ceilDiv(a: Long, b: Long): Long = -Math.floorDiv(-a, b)
