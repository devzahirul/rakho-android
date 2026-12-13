package app.rakho.media

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.rakho.domain.export.ObservedItem
import app.rakho.domain.export.PublishAction
import app.rakho.domain.export.PublishReconciler
import app.rakho.domain.export.PublishRecord
import java.io.File
import java.security.MessageDigest

/**
 * Publishes one verified MP4 to the shared Movies collection exactly once, following
 * [PublishReconciler]. The pending item's URI is persisted through [persist] before any byte
 * is written, and the item only becomes visible after its contents are verified, so after a
 * crash the next run finishes or rewrites the same item instead of creating a duplicate.
 * Requires Android 10 (API 29) MediaStore pending items; minSdk is 29.
 */
class GalleryPublisher(private val resolver: ContentResolver) {

    class PublishFailed(message: String, cause: Throwable? = null) : Exception(message, cause)

    suspend fun publish(file: File, displayName: String, initial: PublishRecord, persist: suspend (PublishRecord) -> Unit): Uri {
        var record = initial
        repeat(MAX_STEPS) {
            val observed = record.uri?.let { observe(Uri.parse(it)) }
            when (val action = PublishReconciler.next(record, observed)) {
                PublishAction.CreatePending -> {
                    val uri = createPending(displayName)
                    record = record.copy(step = PublishRecord.Step.PENDING_CREATED, uri = uri.toString())
                    persist(record)
                }
                is PublishAction.CopyInto -> {
                    copy(file, Uri.parse(action.uri))
                    record = record.copy(step = PublishRecord.Step.COPIED)
                    persist(record)
                }
                is PublishAction.MakeVisible -> {
                    val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    if (resolver.update(Uri.parse(action.uri), values, null, null) != 1) throw PublishFailed("could not make the video visible")
                    record = record.copy(step = PublishRecord.Step.VISIBLE)
                    persist(record)
                }
                is PublishAction.Done -> {
                    if (record.step != PublishRecord.Step.VISIBLE) persist(record.copy(step = PublishRecord.Step.VISIBLE))
                    return Uri.parse(action.uri)
                }
                is PublishAction.ExternallyDeleted -> throw PublishFailed("the published video was deleted")
            }
        }
        throw PublishFailed("publishing did not converge")
    }

    private fun createPending(displayName: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Rakho")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return resolver.insert(collection, values) ?: throw PublishFailed("the gallery refused a new item")
    }

    private fun copy(file: File, uri: Uri) {
        val out = resolver.openOutputStream(uri, "wt") ?: throw PublishFailed("cannot write the gallery item")
        out.use { o -> file.inputStream().use { it.copyTo(o, 1 shl 16) } }
    }

    /** Reads back what the gallery holds. Pending items are readable by their owner. */
    fun observe(uri: Uri): ObservedItem {
        val projection = arrayOf(MediaStore.MediaColumns.IS_PENDING, MediaStore.MediaColumns.SIZE)
        val row = try {
            resolver.query(uri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getInt(0) to c.getLong(1) else null
            }
        } catch (_: SecurityException) {
            null
        } ?: return ObservedItem(exists = false, pending = false, bytes = null, sha256 = null)
        val md = MessageDigest.getInstance("SHA-256")
        var bytes = 0L
        try {
            resolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                    bytes += n
                }
            } ?: return ObservedItem(true, row.first == 1, null, null)
        } catch (_: Exception) {
            return ObservedItem(true, row.first == 1, null, null)
        }
        return ObservedItem(true, row.first == 1, bytes, md.digest().joinToString("") { "%02x".format(it) })
    }

    companion object {
        private const val MAX_STEPS = 8
    }
}
