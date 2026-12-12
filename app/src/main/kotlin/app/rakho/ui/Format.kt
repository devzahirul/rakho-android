package app.rakho.ui

import java.util.Locale

/** m:ss for durations and positions shown to the user. */
fun formatClock(us: Long): String {
    val s = (us / 1_000_000).coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.ROOT, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.0f MB", bytes / (1L shl 20).toDouble())
    else -> String.format(Locale.ROOT, "%d KB", (bytes / 1024).coerceAtLeast(1))
}
