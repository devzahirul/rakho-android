package app.rakho.domain.render

import app.rakho.domain.time.FrameRange

/** A section the store reports as committed: renamed into place and recorded in the manifest. */
data class CommittedSection(
    val index: Int,
    val range: FrameRange,
    val digest: String,
    val sha256: String,
    val bytes: Long,
    /** Hash of the codec configuration (e.g. SPS and PPS) the section was encoded with. */
    val codecConfigDigest: String,
)

/** What the store finds on disk for a committed section when it re-reads the file. */
enum class FileCheck { OK, MISSING, CHECKSUM_MISMATCH }

enum class InvalidReason { DEPENDENCIES_CHANGED, RANGE_CHANGED, FILE_MISSING, CHECKSUM_MISMATCH, IDENTITY_UNVERIFIED, NOT_IN_PLAN }

data class ReuseReport(
    val reusable: List<Int>,
    val invalid: Map<Int, InvalidReason>,
    val toRender: List<Int>,
    val reusableFrames: Long,
    val totalFrames: Long,
) {
    /** Share of video frames already verified, e.g. 0.8 for 960 of 1,200. */
    val reusableFraction: Double get() = if (totalFrames == 0L) 0.0 else reusableFrames.toDouble() / totalFrames
}

object SectionReuse {
    /**
     * Decides which committed sections may be reused for [plan]. A section is reused only
     * when its file is intact, its range and dependency digest match the plan, and every
     * source it reads has a verified identity. Anything else is rendered again.
     */
    fun decide(plan: RenderPlan, committed: List<CommittedSection>, check: (CommittedSection) -> FileCheck): ReuseReport {
        val byIndex = committed.associateBy { it.index }
        val reusable = mutableListOf<Int>()
        val invalid = linkedMapOf<Int, InvalidReason>()
        for (c in committed) if (c.index !in plan.sections.indices) invalid[c.index] = InvalidReason.NOT_IN_PLAN
        for (section in plan.sections) {
            val c = byIndex[section.index] ?: continue
            val reason = when {
                c.range != section.range -> InvalidReason.RANGE_CHANGED
                c.digest != section.digest -> InvalidReason.DEPENDENCIES_CHANGED
                !section.identityVerified -> InvalidReason.IDENTITY_UNVERIFIED
                else -> when (check(c)) {
                    FileCheck.OK -> null
                    FileCheck.MISSING -> InvalidReason.FILE_MISSING
                    FileCheck.CHECKSUM_MISMATCH -> InvalidReason.CHECKSUM_MISMATCH
                }
            }
            if (reason == null) reusable += section.index else invalid[section.index] = reason
        }
        val toRender = plan.sections.map { it.index }.filterNot { it in reusable }
        val frames = plan.sections.filter { it.index in reusable }.sumOf { it.range.length }
        return ReuseReport(reusable, invalid, toRender, frames, plan.totalFrames)
    }
}

sealed interface AssemblyCheck {
    data object Ready : AssemblyCheck
    data class Incomplete(val missing: List<Int>) : AssemblyCheck
    /** Remuxing is unsafe; the job must offer a full render with this explanation. */
    data class FullRenderRequired(val reason: String) : AssemblyCheck
}

object Assembly {
    /** Sections may be remuxed only when they tile the timeline exactly and share one codec configuration. */
    fun check(plan: RenderPlan, sections: List<CommittedSection>): AssemblyCheck {
        val byIndex = sections.associateBy { it.index }
        val missing = plan.sections.map { it.index }.filter { it !in byIndex }
        if (missing.isNotEmpty()) return AssemblyCheck.Incomplete(missing)
        var expected = 0L
        for (s in plan.sections) {
            val c = byIndex.getValue(s.index)
            if (c.range.start != expected || c.range != s.range || c.digest != s.digest) {
                return AssemblyCheck.FullRenderRequired("section ${s.index + 1} does not match the current plan")
            }
            expected = c.range.end
        }
        if (expected != plan.totalFrames) return AssemblyCheck.FullRenderRequired("sections do not cover the timeline")
        val configs = sections.map { it.codecConfigDigest }.toSet()
        if (configs.size != 1) {
            return AssemblyCheck.FullRenderRequired("the encoder produced ${configs.size} different codec configurations")
        }
        return AssemblyCheck.Ready
    }
}
