package app.rakho.media

import android.graphics.Typeface
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import app.rakho.domain.model.Canvas
import app.rakho.domain.model.Fit
import app.rakho.domain.model.SourceId
import app.rakho.domain.model.Timeline
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.render.SectionPlan
import com.google.common.collect.ImmutableList

/**
 * Translates the domain's timeline and render plan into Media3 compositions. Preview and
 * export use the same clip ranges, look effects, canvas transform and caption overlay, so
 * what the creator sees is what is encoded.
 *
 * [uris] resolves each source to the URI to read. For a job with an approved compatibility
 * copy the caller passes the copy's URI for that source only; the original is never changed.
 */
@OptIn(UnstableApi::class)
class RenderGraph(
    private val uris: (SourceId) -> Uri,
    /**
     * Full length of each source before clipping. CompositionPlayer (the editor preview) rejects
     * items without it; Transformer tolerates its absence, which is why only the preview crashed.
     */
    private val durationsUs: (SourceId) -> Long,
    private val typeface: Typeface = Typeface.DEFAULT,
) {
    /** A video-only composition for one section, with captions at absolute timeline frames. */
    fun section(timeline: Timeline, section: SectionPlan, profile: OutputProfile, extraEffects: List<Effect> = emptyList()): Composition {
        val clipsById = timeline.clips.associateBy { it.id }
        val items = section.inputs.map { piece ->
            val clip = clipsById.getValue(piece.clipId)
            val endUs = piece.sourceStartUs + timeline.rate.startUs(piece.timelineRange.length)
            item(piece.sourceId, piece.sourceStartUs, endUs)
                .setRemoveAudio(true)
                .setEffects(Effects(emptyList(), Looks.effects(clip.look) + canvasTransform(timeline.canvas, profile)))
                .build()
        }
        val captions = timeline.captions.filter { it.range.overlaps(section.range) }
        val overlay = if (captions.isEmpty()) emptyList() else listOf<Effect>(
            OverlayEffect(ImmutableList.of<TextureOverlay>(CaptionOverlay(captions, profile.width, profile.height, timeline.rate, section.range.start, typeface))),
        )
        return Composition.Builder(EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO)).addItems(items).build())
            .setEffects(Effects(emptyList(), overlay + extraEffects))
            .build()
    }

    /** The whole timeline with audio, for the standard (non-sectioned) export path. */
    fun full(timeline: Timeline, profile: OutputProfile, extraEffects: List<Effect> = emptyList()): Composition {
        // Declaring both track types makes Transformer generate silence for clips without audio.
        val video = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)).addItems(timeline.clips.map { clip ->
            item(clip.sourceId, clip.sourceStartUs, clip.sourceEndUs(timeline.rate))
                .setEffects(Effects(listOf(gain(if (clip.muted) 0f else clip.volume)),
                    Looks.effects(clip.look) + canvasTransform(timeline.canvas, profile)))
                .build()
        }).build()
        val overlay = if (timeline.captions.isEmpty()) emptyList() else listOf<Effect>(
            OverlayEffect(ImmutableList.of<TextureOverlay>(CaptionOverlay(timeline.captions, profile.width, profile.height, timeline.rate, 0, typeface))),
        )
        val sequences = listOfNotNull(video, musicSequence(timeline))
        return Composition.Builder(sequences).setEffects(Effects(emptyList(), overlay + extraEffects)).build()
    }

    /**
     * The continuous audio mix for the whole timeline: every clip's audio trimmed to its
     * exact range (silence for clips without audio) plus the music bed. Rendered once per job
     * so no AAC priming or padding is introduced at section joins.
     */
    fun audio(timeline: Timeline): Composition {
        val clips = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO)).apply {
            for (clip in timeline.clips) {
                addItem(
                    item(clip.sourceId, clip.sourceStartUs, clip.sourceEndUs(timeline.rate))
                        .setRemoveVideo(true)
                        .setEffects(Effects(listOf(gain(if (clip.muted) 0f else clip.volume)), emptyList()))
                        .build(),
                )
            }
        }.build()
        return Composition.Builder(listOfNotNull(clips, musicSequence(timeline))).build()
    }

    /**
     * A job-only compatibility copy of one source at the output size in H.264, used when the
     * device cannot decode the original (e.g. 4K HEVC). The original file is never modified.
     */
    fun compatibilityCopy(source: SourceId, profile: OutputProfile): Composition {
        val item = EditedMediaItem.Builder(MediaItem.fromUri(uris(source))).setDurationUs(durationsUs(source))
            .setEffects(Effects(emptyList(), listOf(Presentation.createForShortSide(minOf(profile.width, profile.height)))))
            .build()
        return Composition.Builder(EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)).addItem(item).build()).build()
    }

    private fun musicSequence(timeline: Timeline): EditedMediaItemSequence? {
        val music = timeline.music ?: return null
        val durationUs = timeline.rate.startUs(timeline.durationFrames)
        // A song shorter than the video simply ends; never request a range past its end.
        val end = minOf(music.sourceStartUs + durationUs, durationsUs(music.sourceId))
        val item = item(music.sourceId, music.sourceStartUs, end)
            .setRemoveVideo(true)
            .setEffects(Effects(listOf(gain(music.gain)), emptyList()))
            .build()
        return EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO)).addItem(item).build()
    }

    /** An item showing [startUs, endUs) of [source], with the source's full duration declared. */
    private fun item(source: SourceId, startUs: Long, endUs: Long): EditedMediaItem.Builder =
        EditedMediaItem.Builder(clippedItem(source, startUs, endUs)).setDurationUs(durationsUs(source))

    private fun clippedItem(source: SourceId, startUs: Long, endUs: Long): MediaItem =
        MediaItem.Builder()
            .setUri(uris(source))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionUs(startUs).setEndPositionUs(endUs).build(),
            )
            .build()

    companion object {
        /** One transform for rotation, fit and fill. Transformer applies container rotation before effects. */
        fun canvasTransform(canvas: Canvas, profile: OutputProfile): Presentation =
            Presentation.createForWidthAndHeight(
                profile.width, profile.height,
                if (canvas.fit == Fit.FILL) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT,
            )

        fun gain(volume: Float): AudioProcessor = ChannelMixingAudioProcessor().apply {
            for (channels in 1..2) {
                putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(channels, 2).scaleBy(volume))
            }
        }
    }
}
