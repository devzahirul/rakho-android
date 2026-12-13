package app.rakho.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import app.rakho.domain.model.Caption
import app.rakho.domain.model.CaptionPreset
import app.rakho.domain.time.FrameRate

/**
 * Draws timed captions onto a transparent bitmap the size of the output frame. Text is laid
 * out with StaticLayout, so Bengali conjuncts and marks are shaped by the same HarfBuzz path
 * as the on-screen preview. [frameOffset] converts the composition's presentation time to
 * absolute timeline frames, so captions land on the same frames whichever section renders them.
 */
@OptIn(UnstableApi::class)
class CaptionOverlay(
    private val captions: List<Caption>,
    private val width: Int,
    private val height: Int,
    private val rate: FrameRate,
    private val frameOffset: Long,
    private val typeface: Typeface = Typeface.DEFAULT,
    /** Pixels per sp at the output size; captions scale with the frame, not the device. */
    private val pxPerSp: Float = width / 412f,
) : BitmapOverlay() {
    private val transparent: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val cache = HashMap<Caption, Bitmap>()

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val frame = frameOffset + rate.nearestFrame(presentationTimeUs.coerceAtLeast(0))
        val active = captions.firstOrNull { frame in it.range } ?: return transparent
        return cache.getOrPut(active) { render(active) }
    }

    override fun release() {
        super.release()
        cache.values.forEach(Bitmap::recycle)
        cache.clear()
        transparent.recycle()
    }

    private fun render(caption: Caption): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = caption.style.sizeSp * pxPerSp
            color = Color.WHITE
            typeface = this@CaptionOverlay.typeface
        }
        val maxWidth = (width * 0.84f).toInt()
        val layout = StaticLayout.Builder.obtain(caption.text, 0, caption.text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(true)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .build()
        val top = (height * caption.style.verticalPosition - layout.height / 2f).coerceIn(0f, (height - layout.height).toFloat())
        val left = (width - maxWidth) / 2f
        when (caption.style.preset) {
            CaptionPreset.BOXED, CaptionPreset.HIGHLIGHT -> {
                val pad = paint.textSize * 0.35f
                var lineLeft = Float.MAX_VALUE
                var lineRight = 0f
                for (i in 0 until layout.lineCount) {
                    lineLeft = minOf(lineLeft, layout.getLineLeft(i))
                    lineRight = maxOf(lineRight, layout.getLineRight(i))
                }
                val box = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (caption.style.preset == CaptionPreset.HIGHLIGHT) 0xE6C4AFFF.toInt() else 0xB3101113.toInt()
                }
                canvas.drawRoundRect(
                    RectF(left + lineLeft - pad, top - pad / 2, left + lineRight + pad, top + layout.height + pad / 2),
                    pad, pad, box,
                )
                if (caption.style.preset == CaptionPreset.HIGHLIGHT) paint.color = 0xFF101113.toInt()
            }
            CaptionPreset.PLAIN -> paint.setShadowLayer(paint.textSize * 0.12f, 0f, 0f, 0xCC000000.toInt())
        }
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
        return bitmap
    }
}
