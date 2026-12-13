package app.rakho.hooks

import app.rakho.domain.time.FrameRate
import app.rakho.media.FrameWatch

/** Release build: plain frame watches, no failure injection. */
object BuildHooks {
    fun frameWatch(rate: FrameRate, offset: Long): FrameWatch = FrameWatch(rate, offset)
}
