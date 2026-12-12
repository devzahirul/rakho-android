package app.rakho.settings

import android.content.Context
import androidx.core.content.edit

/**
 * Small synchronous preferences. SharedPreferences rather than DataStore because the app
 * language must be read synchronously when an Activity's context is created.
 */
class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("rakho", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = prefs.getBoolean(ONBOARDED, false)
        set(v) = prefs.edit { putBoolean(ONBOARDED, v) }

    /** "system", "en" or "bn". Interface language only; caption language is chosen per caption. */
    var language: String
        get() = prefs.getString(LANGUAGE, SYSTEM) ?: SYSTEM
        set(v) = prefs.edit { putString(LANGUAGE, v) }

    var historyToKeep: Int
        get() = prefs.getInt(HISTORY, 50)
        set(v) = prefs.edit { putInt(HISTORY, v.coerceIn(5, 500)) }

    var rescueByDefault: Boolean
        get() = prefs.getBoolean(RESCUE, false)
        set(v) = prefs.edit { putBoolean(RESCUE, v) }

    companion object {
        const val SYSTEM = "system"
        private const val ONBOARDED = "onboarded"
        private const val LANGUAGE = "language"
        private const val HISTORY = "history_keep"
        private const val RESCUE = "rescue_default"
    }
}
