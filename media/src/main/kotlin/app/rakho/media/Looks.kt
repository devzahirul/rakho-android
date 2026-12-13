package app.rakho.media

import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import app.rakho.domain.model.Look

/**
 * Looks offered on screen 08. Each maps to Media3 GL effects, which run identically in
 * ExoPlayer preview (setVideoEffects) and Transformer export, so only looks that both paths
 * render are exposed.
 */
@OptIn(UnstableApi::class)
object Looks {
    const val WARM = "warm"
    const val COOL = "cool"
    const val VIVID = "vivid"
    const val MONO = "mono"

    val presets = listOf(WARM, COOL, VIVID, MONO)

    fun effects(look: Look?): List<Effect> {
        if (look == null || look.intensity == 0f) return emptyList()
        val k = look.intensity
        return when (look.preset) {
            WARM -> listOf(RgbAdjustment.Builder().setRedScale(1f + 0.12f * k).setBlueScale(1f - 0.12f * k).build())
            COOL -> listOf(RgbAdjustment.Builder().setRedScale(1f - 0.10f * k).setBlueScale(1f + 0.12f * k).build())
            VIVID -> listOf(
                HslAdjustment.Builder().adjustSaturation(35f * k).build(),
                Contrast(0.15f * k),
            )
            MONO -> listOf(HslAdjustment.Builder().adjustSaturation(-100f * k).build())
            else -> throw IllegalArgumentException("unknown look ${look.preset}")
        }
    }
}
