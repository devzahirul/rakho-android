package app.rakho.hooks

import app.rakho.debug.FaultInjection
import app.rakho.domain.time.FrameRate
import app.rakho.media.FrameWatch

/** Debug build: frame watches can inject failures for the rescue tests. */
object BuildHooks {
    fun frameWatch(rate: FrameRate, offset: Long): FrameWatch = FaultInjection.Watch(rate, offset)
}
