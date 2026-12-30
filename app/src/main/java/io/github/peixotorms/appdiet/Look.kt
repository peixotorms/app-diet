package io.github.peixotorms.appdiet

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.core.content.edit

/** Light or dark mode for this app. It belongs to the phone, so it is not part of a backup. */
enum class Look(val label: String, val configuration: Int, val system: Int) {
    AUTOMATIC("Automatic", Configuration.UI_MODE_NIGHT_UNDEFINED, UiModeManager.MODE_NIGHT_AUTO),
    LIGHT("Light", Configuration.UI_MODE_NIGHT_NO, UiModeManager.MODE_NIGHT_NO),
    DARK("Dark", Configuration.UI_MODE_NIGHT_YES, UiModeManager.MODE_NIGHT_YES),
}

private const val KEY = "look"
private val Context.preferences get() = getSharedPreferences("app", Context.MODE_PRIVATE)

val Context.look: Look
    get() = preferences.getString(KEY, null).let { saved -> Look.entries.find { it.name == saved } } ?: Look.AUTOMATIC

/** Since Android 12 the system keeps the choice and also uses it for the start screen. Before, each activity applies it itself. */
fun Activity.changeLook(look: Look) {
    preferences.edit { putString(KEY, look.name) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(UiModeManager::class.java).setApplicationNightMode(look.system)
    else recreate()
}

/** Called while the activity is attached to [base], before anything reads a color. */
fun Activity.applyLook(base: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || base.look == Look.AUTOMATIC) return
    // A font scale of 0 leaves the one of the phone as it is.
    applyOverrideConfiguration(Configuration().apply { fontScale = 0f; uiMode = base.look.configuration })
}
