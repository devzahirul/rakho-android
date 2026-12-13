package app.rakho.media

import android.content.SharedPreferences
import android.media.metrics.LogSessionId
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Codec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Measures how many priming samples a device's AAC encoder adds, so exported audio can be
 * shifted back by exactly that much.
 *
 * Evidence: Media3 1.11 assumes 1,600 samples, and only for `c2.android.aac.encoder`. CI's
 * emulator runs measured audio late by 9.3 ms on Android 16 (that encoder) and by 42.6 ms on
 * Android 10 (`OMX.google.aac.encoder`, no correction): both are a true delay of 2,048 samples.
 * Vendor encoders on phones publish nothing reliable, so the delay is measured once per encoder
 * and system build by encoding a click and decoding it back.
 */
object AacPriming {
    const val SAMPLE_RATE = 48_000
    const val CLICK_AT = SAMPLE_RATE / 2
    private const val CLICK_SAMPLES = 96 // 2 ms, the same click the fixture and verifier use
    private const val CLICK_HZ = 6_000.0
    private const val MAX_PLAUSIBLE = 8_192
    private const val TIMEOUT_US = 10_000L

    /** Interleaved 16-bit PCM: one second of silence with a click at [CLICK_AT]. */
    fun clickSignal(channels: Int): ShortArray {
        val pcm = ShortArray(SAMPLE_RATE * channels)
        for (k in 0 until CLICK_SAMPLES) {
            val v = (0.8 * sin(2 * PI * CLICK_HZ * k / SAMPLE_RATE) * Short.MAX_VALUE).toInt().toShort()
            for (c in 0 until channels) pcm[(CLICK_AT + k) * channels + c] = v
        }
        return pcm
    }

    /**
     * First sample of the click in decoded audio, found as the verifier finds it: the second
     * difference suppresses low-frequency content and pre-echo stays below a quarter of the peak.
     */
    fun onset(pcm: ShortArray, channels: Int): Int? {
        val frames = pcm.size / channels
        if (frames < 3) return null
        val hp = DoubleArray(frames - 2) { i ->
            val a = pcm[i * channels].toDouble()
            val b = pcm[(i + 1) * channels].toDouble()
            val c = pcm[(i + 2) * channels].toDouble()
            abs(c - 2 * b + a)
        }
        val peak = hp.maxOrNull() ?: return null
        if (peak < 1_000) return null
        val i = hp.indexOfFirst { it > peak * 0.25 }
        return if (i < 0) null else i + 1
    }

    /** Delay in samples, or null when the measurement is implausible. */
    fun delayFrom(onset: Int?): Int? = onset?.let { it - CLICK_AT }?.takeIf { it in 0..MAX_PLAUSIBLE }

    /**
     * Encodes the click with [encoderName] and decodes it with the platform's default AAC
     * decoder. Returns the encoder's priming delay in samples, or null if it cannot be measured.
     */
    fun measure(encoderName: String, channels: Int, bitrate: Int): Int? = try {
        val aac = encode(encoderName, clickSignal(channels), channels, bitrate) ?: return null
        delayFrom(onset(decode(aac.first, aac.second, channels), channels))
    } catch (_: Exception) {
        null
    }

    private fun encode(name: String, pcm: ShortArray, channels: Int, bitrate: Int): Pair<ByteBuffer, List<ByteArray>>? {
        val codec = MediaCodec.createByCodecName(name)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        }
        val bytes = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { asShortBuffer().put(pcm) }
        var csd: ByteBuffer? = null
        val frames = mutableListOf<ByteArray>()
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            pump(codec, bytes, SAMPLE_RATE * channels * 2, channels) { buf, info ->
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) csd = copy(buf, info)
                else if (info.size > 0) frames += ByteArray(info.size).also { buf.position(info.offset); buf.get(it) }
            }
            if (csd == null) csd = codec.outputFormat.getByteBuffer("csd-0")
        } finally {
            codec.release()
        }
        return csd?.let { it to frames }
    }

    private fun decode(csd: ByteBuffer, frames: List<ByteArray>, channels: Int): ShortArray {
        val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, channels).apply { setByteBuffer("csd-0", csd) }
        val out = java.io.ByteArrayOutputStream()
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            var next = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (i >= 0) {
                        if (next < frames.size) {
                            codec.getInputBuffer(i)!!.apply { clear(); put(frames[next]) }
                            codec.queueInputBuffer(i, 0, frames[next].size, next * 1024L * 1_000_000 / SAMPLE_RATE, 0)
                            next++
                        } else {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (o >= 0) {
                    val buf = codec.getOutputBuffer(o)!!
                    val chunk = ByteArray(info.size)
                    buf.position(info.offset)
                    buf.get(chunk)
                    out.write(chunk)
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            codec.release()
        }
        val raw = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return ShortArray(raw.remaining()).also { raw.get(it) }
    }

    private fun pump(codec: MediaCodec, input: ByteBuffer, total: Int, channels: Int, onOutput: (ByteBuffer, MediaCodec.BufferInfo) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var offset = 0
        var inputDone = false
        var ptsFrames = 0L
        while (true) {
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(TIMEOUT_US)
                if (i >= 0) {
                    val dst = codec.getInputBuffer(i)!!
                    dst.clear()
                    val n = minOf(dst.remaining(), total - offset)
                    if (n > 0) {
                        input.position(offset).limit(offset + n)
                        dst.put(input)
                        input.limit(total)
                        codec.queueInputBuffer(i, 0, n, ptsFrames * 1_000_000 / SAMPLE_RATE, 0)
                        ptsFrames += n / (2 * channels)
                        offset += n
                    } else {
                        codec.queueInputBuffer(i, 0, 0, ptsFrames * 1_000_000 / SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (o >= 0) {
                onOutput(codec.getOutputBuffer(o)!!, info)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
    }

    private fun copy(buf: ByteBuffer, info: MediaCodec.BufferInfo): ByteBuffer {
        val b = ByteArray(info.size)
        buf.position(info.offset)
        buf.get(b)
        return ByteBuffer.wrap(b)
    }
}

/** Remembers measured delays per encoder and system build; a firmware update re-measures. */
class AacPrimingCache(private val prefs: SharedPreferences) {
    fun delayFor(encoderName: String, channels: Int, bitrate: Int): Int? {
        val key = "aac:${Build.FINGERPRINT}:$encoderName:$channels:$bitrate"
        if (prefs.contains(key)) return prefs.getInt(key, -1).takeIf { it >= 0 }
        val measured = AacPriming.measure(encoderName, channels, bitrate)
        prefs.edit().putInt(key, measured ?: -1).apply()
        return measured
    }
}

/**
 * Wraps Transformer's encoder factory so the audio encoder reports its measured priming delay.
 * Transformer's muxer wrapper then shifts audio timestamps back by that delay and Media3's
 * muxer writes the edit list players use to skip the priming.
 */
@OptIn(UnstableApi::class)
class PrimingCorrectedEncoderFactory(
    private val delegate: Codec.EncoderFactory,
    private val cache: AacPrimingCache,
) : Codec.EncoderFactory by delegate {

    override fun createForAudioEncoding(format: Format, logSessionId: LogSessionId?): Codec {
        val codec = delegate.createForAudioEncoding(format, logSessionId)
        val channels = if (format.channelCount > 0) format.channelCount else 2
        val bitrate = if (format.averageBitrate > 0) format.averageBitrate else 128_000
        val delay = cache.delayFor(codec.name, channels, bitrate) ?: return codec
        return DelayReportingCodec(codec, delay)
    }

    private class DelayReportingCodec(private val codec: Codec, private val delay: Int) : Codec by codec {
        override fun getOutputFormat(): Format? = codec.outputFormat?.buildUpon()?.setEncoderDelay(delay)?.build()
    }
}
