package com.calibratingkeyboard.app

import android.content.Context
import com.calibratingkeyboard.core.TouchModel

/** Saves/loads the learned touch model and settings. Shared by the keyboard and the app. */
class ModelStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("calibration", Context.MODE_PRIVATE)

    fun load(): TouchModel = TouchModel().also { it.load(prefs.getString(KEY_MODEL, null)) }

    fun save(model: TouchModel) {
        prefs.edit().putString(KEY_MODEL, model.serialize()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_MODEL).apply()
    }

    var passiveLearning: Boolean
        get() = prefs.getBoolean(KEY_PASSIVE, true)
        set(v) { prefs.edit().putBoolean(KEY_PASSIVE, v).apply() }

    /** Draw where each key's touch area has moved, on the live keyboard. */
    var showAdjustments: Boolean
        get() = prefs.getBoolean(KEY_SHOW, false)
        set(v) { prefs.edit().putBoolean(KEY_SHOW, v).apply() }

    var themeIndex: Int
        get() = prefs.getInt(KEY_THEME, 0).coerceIn(0, THEMES.size - 1)
        set(v) { prefs.edit().putInt(KEY_THEME, v).apply() }

    val theme: Theme get() = THEMES[themeIndex]

    private companion object {
        const val KEY_MODEL = "model"
        const val KEY_PASSIVE = "passive"
        const val KEY_SHOW = "show"
        const val KEY_THEME = "theme"
    }
}
