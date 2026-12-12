package app.rakho.domain.edit

import app.rakho.domain.model.Timeline

/**
 * Undo and redo over committed timelines. Each entry is a full immutable snapshot, so undo
 * can never produce a state that was not previously valid. Depth is bounded; the oldest
 * entries fall off first. Persisted revisions are separate and append-only: an undo is
 * saved as a new revision whose content equals an earlier one.
 */
data class EditHistory(
    val current: Timeline,
    private val past: List<Timeline> = emptyList(),
    private val future: List<Timeline> = emptyList(),
    val capacity: Int = DEFAULT_CAPACITY,
) {
    init {
        require(capacity > 0) { "history capacity must be positive" }
    }

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()
    val undoDepth: Int get() = past.size

    /** Records [next] as a new state. Clears redo. A no-op edit is not recorded. */
    fun commit(next: Timeline): EditHistory {
        if (next == current) return this
        return copy(current = next, past = (past + current).takeLast(capacity), future = emptyList())
    }

    fun undo(): EditHistory {
        if (!canUndo) return this
        return copy(current = past.last(), past = past.dropLast(1), future = listOf(current) + future)
    }

    fun redo(): EditHistory {
        if (!canRedo) return this
        return copy(current = future.first(), past = (past + current).takeLast(capacity), future = future.drop(1))
    }

    companion object {
        const val DEFAULT_CAPACITY = 100
    }
}
