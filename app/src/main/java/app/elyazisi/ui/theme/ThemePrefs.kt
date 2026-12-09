package app.elyazisi.ui.theme

import android.content.Context

class ThemePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)

    // Default LIGHT regardless of the phone's dark mode; unknown stored values fall back too.
    fun get(): ThemeChoice =
        ThemeChoice.entries.firstOrNull { it.name == prefs.getString("choice", null) } ?: ThemeChoice.LIGHT

    fun set(t: ThemeChoice) = prefs.edit().putString("choice", t.name).apply()
}
