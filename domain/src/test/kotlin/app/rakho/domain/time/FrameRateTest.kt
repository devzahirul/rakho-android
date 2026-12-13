package app.rakho.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class FrameRateTest {
    private val ntsc = FrameRate(30000, 1001)

    @Test
    fun `frame start times round up to the first whole microsecond inside the frame`() {
        val r = FrameRate.FPS_30
        assertThat(r.startUs(0)).isEqualTo(0)
        assertThat(r.startUs(1)).isEqualTo(33_334) // frame 1 begins at 33 333.33 µs
        assertThat(r.startUs(3)).isEqualTo(100_000)
        assertThat(r.startUs(1200)).isEqualTo(40_000_000)
    }

    @Test
    fun `frameAt inverts startUs for every frame, including non-integer frame durations`() {
        for (rate in listOf(FrameRate.FPS_30, ntsc, FrameRate(24), FrameRate(60), FrameRate(24000, 1001))) {
            for (f in 0L..5000L) {
                assertThat(rate.frameAt(rate.startUs(f))).isEqualTo(f)
                if (rate.startUs(f) > 0) assertThat(rate.frameAt(rate.startUs(f) - 1)).isEqualTo(f - 1)
            }
        }
    }

    @Test
    fun `pipeline timestamps snap to the nearest frame`() {
        val r = FrameRate.FPS_30
        assertThat(r.nearestFrame(33_999_999)).isEqualTo(1020) // 34 s minus 1 µs of jitter
        assertThat(r.nearestFrame(34_000_000)).isEqualTo(1020)
        assertThat(r.nearestFrame(34_016_666)).isEqualTo(1020) // just under half a frame late
        assertThat(r.nearestFrame(34_016_667)).isEqualTo(1021) // half a frame or more
        assertThat(r.nearestFrame(0)).isEqualTo(0)
        for (rate in listOf(r, FrameRate(30000, 1001), FrameRate(24))) {
            for (f in 0L..3000L) {
                assertThat(rate.nearestFrame(rate.startUs(f))).isEqualTo(f)
                if (f > 0) assertThat(rate.nearestFrame(rate.startUs(f) - 1)).isEqualTo(f)
            }
        }
        assertThrows(IllegalArgumentException::class.java) { r.nearestFrame(-1) }
    }

    @Test
    fun `large timelines do not lose precision`() {
        val tenHours = 30L * 3600 * 10
        assertThat(FrameRate.FPS_30.startUs(tenHours)).isEqualTo(36_000_000_000L)
        assertThat(ntsc.frameAt(ntsc.startUs(tenHours))).isEqualTo(tenHours)
    }

    @Test
    fun `covering and whole frames differ only for partial frames`() {
        val r = FrameRate.FPS_30
        assertThat(r.framesCovering(7_000_000)).isEqualTo(210)
        assertThat(r.wholeFramesIn(7_000_000)).isEqualTo(210)
        assertThat(r.framesCovering(7_010_000)).isEqualTo(211)
        assertThat(r.wholeFramesIn(7_010_000)).isEqualTo(210)
    }

    @Test
    fun `audio samples align with frames at 48 kHz`() {
        assertThat(FrameRate.FPS_30.samplesPerFrame(48_000)).isEqualTo(1600)
        assertThat(FrameRate.FPS_30.sampleAt(1020, 48_000)).isEqualTo(1_632_000)
        assertThat(ntsc.samplesPerFrame(48_000)).isNull()
        assertThat(ntsc.sampleAt(5, 48_000)).isEqualTo(8008)
        assertThrows(IllegalArgumentException::class.java) { ntsc.sampleAt(1, 48_000) }
    }

    @Test
    fun `invalid values are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { FrameRate(0) }
        assertThrows(IllegalArgumentException::class.java) { FrameRate.FPS_30.startUs(-1) }
        assertThrows(IllegalArgumentException::class.java) { FrameRange(5, 4) }
        assertThrows(IllegalArgumentException::class.java) { FrameRange(-1, 4) }
        assertThrows(IllegalArgumentException::class.java) { TimeRange(10, 9) }
    }

    @Test
    fun `ranges are half open`() {
        val r = FrameRange(960, 1080)
        assertThat(960L in r).isTrue()
        assertThat(1079L in r).isTrue()
        assertThat(1080L in r).isFalse()
        assertThat(r.overlaps(FrameRange(1080, 1200))).isFalse()
        assertThat(r.overlaps(FrameRange(1079, 1200))).isTrue()
        assertThat(r.intersect(FrameRange(1080, 1100))).isNull()
        assertThat(FrameRange(3, 3).isEmpty).isTrue()
    }

    @Test
    fun `timecode labels`() {
        assertThat(formatTimecode(1020, FrameRate.FPS_30)).isEqualTo("0:34.00")
        assertThat(formatTimecode(1199, FrameRate.FPS_30)).isEqualTo("0:39.29")
        assertThat(formatTimecode(30 * 75 + 7, FrameRate.FPS_30)).isEqualTo("1:15.07")
    }
}
