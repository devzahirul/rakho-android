package app.rakho.media

import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import app.rakho.domain.time.FrameRate
import java.util.concurrent.atomic.AtomicLong

/**
 * A transparent 1×1 overlay that records the last timeline frame the video pipeline
 * processed, so a failure can be reported at the frame where it happened (screen 16).
 * Debug builds subclass it to inject failures; release builds contain no such subclass.
 */
@OptIn(UnstableApi::class)
open class FrameWatch(
    private val rate: FrameRate,
    private val frameOffset: Long,
) : BitmapOverlay() {
    private val pixel: Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    private val last = AtomicLong(-1)

    /** Last timeline frame processed, or null if none yet. */
    val lastFrame: Long? get() = last.get().takeIf { it >= 0 }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val frame = frameOffset + rate.nearestFrame(presentationTimeUs.coerceAtLeast(0))
        beforeFrame(frame, presentationTimeUs)
        last.set(frame)
        return pixel
    }

    /** Called before each frame is accepted. Throwing fails the render at that frame. */
    @Throws(VideoFrameProcessingException::class)
    protected open fun beforeFrame(frame: Long, presentationTimeUs: Long) = Unit
}
