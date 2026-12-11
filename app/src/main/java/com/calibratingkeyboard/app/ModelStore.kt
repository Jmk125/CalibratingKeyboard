package com.calibratingkeyboard.app

import android.content.Context
import com.calibratingkeyboard.core.TouchModel

/** Saves/loads the learned touch model and settings. Shared by the keyboard and the app. */
class ModelStore(context: Context) {
    // Keyboard service and activities run in the same process, but always re-read from disk
    // so a fresh calibration is picked up the next time the keyboard opens.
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

    private companion object {
        const val KEY_MODEL = "model"
        const val KEY_PASSIVE = "passive"
    }
}
