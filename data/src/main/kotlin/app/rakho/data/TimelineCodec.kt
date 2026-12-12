package app.rakho.data

import app.rakho.domain.model.Timeline
import kotlinx.serialization.json.Json

/**
 * Serialises timelines for revisions. Unknown keys are an error, not silently dropped, so a
 * downgrade cannot lose edits it does not understand. When the format changes, bump
 * [CURRENT], keep a decoder for every older version and add a fixture test.
 */
object TimelineCodec {
    const val CURRENT = 1

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    fun encode(timeline: Timeline): String = json.encodeToString(Timeline.serializer(), timeline)

    fun decode(schema: Int, text: String): Timeline = when (schema) {
        1 -> json.decodeFromString(Timeline.serializer(), text)
        else -> throw UnsupportedTimelineSchema(schema)
    }
}

class UnsupportedTimelineSchema(val schema: Int) :
    IllegalStateException("timeline schema $schema is newer than this app supports (${TimelineCodec.CURRENT})")
