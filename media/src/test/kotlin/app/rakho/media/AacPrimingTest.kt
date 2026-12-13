package app.rakho.media

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AacPrimingTest {
    @Test
    fun `the calibration click is found at its exact sample`() {
        for (channels in 1..2) {
            assertThat(AacPriming.onset(AacPriming.clickSignal(channels), channels)).isEqualTo(AacPriming.CLICK_AT)
        }
    }

    @Test
    fun `a delayed click measures the delay`() {
        val clean = AacPriming.clickSignal(2)
        val delayed = ShortArray(clean.size + 2048 * 2).also { clean.copyInto(it, 2048 * 2) }
        assertThat(AacPriming.delayFrom(AacPriming.onset(delayed, 2))).isEqualTo(2048)
    }

    @Test
    fun `silence and implausible results are rejected`() {
        assertThat(AacPriming.onset(ShortArray(48_000), 1)).isNull()
        assertThat(AacPriming.onset(ShortArray(2), 1)).isNull()
        assertThat(AacPriming.delayFrom(null)).isNull()
        assertThat(AacPriming.delayFrom(AacPriming.CLICK_AT - 1)).isNull() // negative delay
        assertThat(AacPriming.delayFrom(AacPriming.CLICK_AT + 100_000)).isNull()
    }
}
