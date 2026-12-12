package app.rakho.media

import app.rakho.domain.render.CommittedSection
import app.rakho.domain.render.FileCheck
import app.rakho.domain.render.OutputProfile
import app.rakho.domain.render.SectionPlan
import java.io.File

/**
 * Durable section files for one job, under `<root>/<jobId>/`. The database row, written by
 * the caller after [commit] returns, is the record of truth: a file without a row is a torn
 * or abandoned write and is deleted by [reconcile].
 *
 * Commit order: render into a hidden `.part` file, fsync it, verify it, hash it, rename it
 * into place within the same directory, fsync the directory, then insert the row.
 */
class SectionStore(private val root: File, private val verifier: SectionVerifier) {

    fun jobDir(jobId: String): File = File(root, jobId).also { it.mkdirs() }

    fun partFile(jobId: String, index: Int): File = File(jobDir(jobId), ".section-%03d.part".format(index))

    fun fileName(index: Int): String = "section-%03d.mp4".format(index)

    sealed interface CommitResult {
        data class Committed(val section: CommittedSection, val fileName: String) : CommitResult
        data class Rejected(val reason: String) : CommitResult
    }

    fun commit(jobId: String, section: SectionPlan, profile: OutputProfile): CommitResult {
        val part = partFile(jobId, section.index)
        if (!part.exists()) return CommitResult.Rejected("no rendered file")
        syncFile(part)
        return when (val check = verifier.check(part, section.range.length, profile)) {
            is SectionCheck.Invalid -> {
                part.delete()
                CommitResult.Rejected(check.reason)
            }
            is SectionCheck.Valid -> {
                val name = fileName(section.index)
                val target = File(jobDir(jobId), name)
                if (!part.renameTo(target)) {
                    part.delete()
                    return CommitResult.Rejected("rename failed")
                }
                syncDirectory(jobDir(jobId))
                CommitResult.Committed(
                    CommittedSection(section.index, section.range, section.digest, check.sha256, check.bytes, check.codecConfigDigest),
                    name,
                )
            }
        }
    }

    /**
     * After a restart: deletes files that have no committed row (torn writes, superseded
     * sections) and reports whether each committed file is still intact.
     */
    fun reconcile(jobId: String, committed: Map<String, CommittedSection>): Map<Int, FileCheck> {
        val dir = jobDir(jobId)
        dir.listFiles()?.filter { it.name !in committed.keys }?.forEach { it.delete() }
        return committed.map { (name, section) ->
            val file = File(dir, name)
            section.index to when {
                !file.isFile -> FileCheck.MISSING
                file.length() != section.bytes || SectionVerifier.sha256(file) != section.sha256 -> FileCheck.CHECKSUM_MISMATCH
                else -> FileCheck.OK
            }
        }.toMap()
    }

    fun file(jobId: String, name: String): File = File(jobDir(jobId), name)

    fun deleteSection(jobId: String, name: String) {
        File(jobDir(jobId), name).delete()
    }

    /** Space used by job directories that are not protected. */
    fun reclaimableBytes(protectedJobs: Set<String>): Long =
        root.listFiles()?.filter { it.isDirectory && it.name !in protectedJobs }?.sumOf { d -> d.walkBottomUp().filter { it.isFile }.sumOf { it.length() } } ?: 0

    /** Deletes job directories except [protectedJobs] (active or resumable jobs). Returns bytes freed. */
    fun cleanup(protectedJobs: Set<String>): Long {
        var freed = 0L
        root.listFiles()?.filter { it.isDirectory && it.name !in protectedJobs }?.forEach { dir ->
            freed += dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            dir.deleteRecursively()
        }
        return freed
    }
}
