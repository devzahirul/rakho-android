package app.rakho.domain.export

import kotlinx.serialization.Serializable

/**
 * Durable progress of publishing one verified file to the gallery. The URI is recorded
 * before any bytes are written and the item stays pending (invisible) until its contents
 * are verified, so a restart can always finish or undo exactly one gallery item.
 */
@Serializable
data class PublishRecord(
    val step: Step = Step.NOT_STARTED,
    val uri: String? = null,
    val expectedSha256: String,
    val expectedBytes: Long,
) {
    enum class Step { NOT_STARTED, PENDING_CREATED, COPIED, VISIBLE }
}

/** What the platform reports about [PublishRecord.uri] right now. */
data class ObservedItem(val exists: Boolean, val pending: Boolean, val bytes: Long?, val sha256: String?)

sealed interface PublishAction {
    /** Insert a new pending item and persist its URI before writing. */
    data object CreatePending : PublishAction

    /** (Re)write the verified file into the pending item, truncating any partial copy. */
    data class CopyInto(val uri: String) : PublishAction

    /** Contents verified while pending: clear the pending flag to make it visible. */
    data class MakeVisible(val uri: String) : PublishAction

    /** The item is visible and matches; record completion. */
    data class Done(val uri: String) : PublishAction

    /** A completed export was removed outside the app. Offer to publish again or return to the draft. */
    data class ExternallyDeleted(val uri: String) : PublishAction
}

object PublishReconciler {
    /**
     * Decides the next step after a start or restart. Never deletes or overwrites a visible
     * item: if a visible file does not match, it is left alone and a new pending item is made.
     */
    fun next(record: PublishRecord, observed: ObservedItem?): PublishAction {
        val uri = record.uri
        if (record.step == PublishRecord.Step.NOT_STARTED || uri == null || observed == null || !observed.exists) {
            return if (record.step == PublishRecord.Step.VISIBLE && uri != null) PublishAction.ExternallyDeleted(uri)
            else PublishAction.CreatePending
        }
        val matches = observed.bytes == record.expectedBytes && observed.sha256 == record.expectedSha256
        return when {
            !observed.pending && matches -> PublishAction.Done(uri)
            !observed.pending -> if (record.step == PublishRecord.Step.VISIBLE) PublishAction.Done(uri) else PublishAction.CreatePending
            matches -> PublishAction.MakeVisible(uri)
            else -> PublishAction.CopyInto(uri)
        }
    }
}
