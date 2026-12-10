package app.elyazisi.ui

import android.content.Context

/** Research mode (form data) switch and the once-only privacy note; both off by default. */
class ResearchPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("research", Context.MODE_PRIVATE)

    fun enabled(): Boolean = prefs.getBoolean("enabled", false)
    fun set(b: Boolean) = prefs.edit().putBoolean("enabled", b).apply()

    fun privacySeen(): Boolean = prefs.getBoolean("formPrivacySeen", false)
    fun setPrivacySeen() = prefs.edit().putBoolean("formPrivacySeen", true).apply()
}
