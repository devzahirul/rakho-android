package app.rakho.media

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/** Flushes a file's contents and metadata to storage. */
fun syncFile(file: File) {
    RandomAccessFile(file, "rw").use { it.fd.sync() }
}

/**
 * Flushes a directory entry so a preceding rename survives power loss. Linux, and therefore
 * Android, allows fsync on a directory opened read-only; other platforms may refuse, which
 * is reported as false rather than failing the commit.
 */
fun syncDirectory(dir: File): Boolean = try {
    FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) }
    true
} catch (_: Exception) {
    false
}
