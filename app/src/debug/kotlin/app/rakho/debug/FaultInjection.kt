package app.rakho.debug

import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.UnstableApi
import app.rakho.domain.time.FrameRate
import app.rakho.media.FrameWatch

/**
 * Debug-only failure injection for the rescue tests (QA guide §2): fails the render when
 * input reaches an armed timeline frame, then disarms so the resumed attempt succeeds.
 * tools/ci/check_release.py fails the build if this class appears in a release APK.
 */
object FaultInjection {
    @Volatile
    var armedFrame: Long? = null

    @OptIn(UnstableApi::class)
    class Watch(rate: FrameRate, offset: Long) : FrameWatch(rate, offset) {
        override fun beforeFrame(frame: Long, presentationTimeUs: Long) {
            val armed = armedFrame ?: return
            if (frame >= armed) {
                armedFrame = null
                throw VideoFrameProcessingException("injected failure at frame $frame", presentationTimeUs)
            }
        }
    }
}
