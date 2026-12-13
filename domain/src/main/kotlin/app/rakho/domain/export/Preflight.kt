package app.rakho.domain.export

import app.rakho.domain.model.Timeline
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.render.ReuseReport

/**
 * Peak private and shared storage an export needs at its worst moment: new video sections
 * (already verified sections cost nothing extra), the audio mix, the assembled file, the
 * pending gallery copy and a safety margin.
 */
data class StorageEstimate(
    val sectionBytes: Long,
    val audioBytes: Long,
    val assembledBytes: Long,
    val galleryCopyBytes: Long,
    val marginBytes: Long,
) {
    val peakBytes: Long get() = sectionBytes + audioBytes + assembledBytes + galleryCopyBytes + marginBytes

    /** Approximate size of the delivered video, shown on screens 13 and 19 before export. */
    val outputBytes: Long get() = assembledBytes

    companion object {
        /** VBR encoders overshoot their target: 15 % headroom, applied as an exact ratio. */
        const val HEADROOM_PERCENT = 115L
        const val MIN_MARGIN_BYTES = 64L * 1024 * 1024
        const val MARGIN_PERCENT = 5L

        fun of(profile: OutputProfile, totalFrames: Long, reusedFrames: Long = 0): StorageEstimate {
            require(reusedFrames in 0..totalFrames)
            val video = bytes(profile.videoBitrate, totalFrames - reusedFrames, profile)
            val audio = bytes(profile.audioBitrate, totalFrames, profile)
            val assembled = bytes(profile.videoBitrate, totalFrames, profile) + audio
            val margin = maxOf(MIN_MARGIN_BYTES, (video + audio + assembled * 2) * MARGIN_PERCENT / 100)
            return StorageEstimate(video, audio, assembled, assembled, margin)
        }

        /** bits/s × frames × den / num / 8 × headroom, rounded up, in exact integer arithmetic. */
        private fun bytes(bitrate: Int, frames: Long, profile: OutputProfile): Long {
            val num = bitrate.toLong() * frames * profile.rate.denominator * HEADROOM_PERCENT
            val den = profile.rate.numerator.toLong() * 8 * 100
            return (num + den - 1) / den
        }
    }
}

enum class CheckStatus { PASSED, FAILED, WARNING, NOT_TESTED }

enum class CheckKind { SOURCE_ACCESS, STORAGE, DECODER, ENCODER, SAMPLE_RENDER, COST }

data class CheckItem(val kind: CheckKind, val status: CheckStatus, val detail: String? = null)

/** Facts gathered by platform adapters before an export starts. */
data class PreflightInputs(
    val inaccessibleSources: Int,
    val missingSources: Int,
    val freeBytes: Long,
    val estimate: StorageEstimate,
    val decodersAvailable: Boolean,
    val encoderSupportsProfile: Boolean,
    /** Null when no sample render ran; a passed sample is still only a partial test. */
    val sampleRenderPassed: Boolean?,
)

data class PreflightResult(val items: List<CheckItem>) {
    val canStart: Boolean get() = items.none { it.status == CheckStatus.FAILED }

    /** Bytes the user must free, or zero. */
    fun bytesToFree(inputs: PreflightInputs): Long = (inputs.estimate.peakBytes - inputs.freeBytes).coerceAtLeast(0)
}

object Preflight {
    fun evaluate(inputs: PreflightInputs): PreflightResult = PreflightResult(
        listOf(
            CheckItem(
                CheckKind.SOURCE_ACCESS,
                if (inputs.missingSources + inputs.inaccessibleSources == 0) CheckStatus.PASSED else CheckStatus.FAILED,
                when {
                    inputs.missingSources > 0 -> "${inputs.missingSources} missing"
                    inputs.inaccessibleSources > 0 -> "${inputs.inaccessibleSources} need access"
                    else -> null
                },
            ),
            CheckItem(CheckKind.STORAGE, if (inputs.freeBytes >= inputs.estimate.peakBytes) CheckStatus.PASSED else CheckStatus.FAILED),
            CheckItem(CheckKind.DECODER, if (inputs.decodersAvailable) CheckStatus.PASSED else CheckStatus.FAILED),
            CheckItem(CheckKind.ENCODER, if (inputs.encoderSupportsProfile) CheckStatus.PASSED else CheckStatus.FAILED),
            CheckItem(
                CheckKind.SAMPLE_RENDER,
                when (inputs.sampleRenderPassed) {
                    null -> CheckStatus.NOT_TESTED
                    true -> CheckStatus.WARNING // passed, but a sample cannot guarantee the full render
                    false -> CheckStatus.FAILED
                },
            ),
            // Rakho is free and adds no watermark; the check states it rather than implying a charge.
            CheckItem(CheckKind.COST, CheckStatus.PASSED, "free, no watermark"),
        ),
    )
}

/** Facts for screen 16: where the export failed and exactly how much is reusable. */
data class RescueSummary(
    val failureFrame: Long?,
    /** Index of the clip under the failure, when known. */
    val affectedClip: Int?,
    /** First frame that has to be rendered again. */
    val restartFrame: Long,
    val reusableFrames: Long,
    val totalFrames: Long,
) {
    val savedPercent: Int get() = if (totalFrames == 0L) 0 else (reusableFrames * 100 / totalFrames).toInt()
}

object Diagnosis {
    fun summarize(timeline: Timeline, failure: JobFailure?, reuse: ReuseReport, sectionStarts: List<Long>): RescueSummary {
        val frame = failure?.frame
        val clip = frame?.let { timeline.clipIndexAt(it) }?.takeIf { it >= 0 }
        val restart = reuse.toRender.minOfOrNull { sectionStarts[it] } ?: reuse.totalFrames
        return RescueSummary(frame, clip, restart, reuse.reusableFrames, reuse.totalFrames)
    }
}
