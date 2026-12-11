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

    var themeIndex: Int
        get() = prefs.getInt(KEY_THEME, 0).coerceIn(0, THEMES.size - 1)
        set(v) { prefs.edit().putInt(KEY_THEME, v).apply() }

    data class TestResult(val time: Long, val taps: Int, val regular: Int, val calibrated: Int)

    /** Past typing-test results, newest last (the last 20 are kept). */
    fun results(): List<TestResult> = (prefs.getString(KEY_RESULTS, "") ?: "").split(';').mapNotNull { r ->
        val p = r.split(',')
        if (p.size != 4) null else runCatching { TestResult(p[0].toLong(), p[1].toInt(), p[2].toInt(), p[3].toInt()) }.getOrNull()
    }

    fun addResult(taps: Int, regular: Int, calibrated: Int) {
        val all = (results() + TestResult(System.currentTimeMillis(), taps, regular, calibrated)).takeLast(20)
        prefs.edit().putString(KEY_RESULTS, all.joinToString(";") { "${it.time},${it.taps},${it.regular},${it.calibrated}" }).apply()
    }

    /** Vibration on key press: 0 = off, 1 = light, 2 = medium, 3 = strong. */
    var haptic: Int
        get() = prefs.getInt(KEY_HAPTIC, 1).coerceIn(0, 3)
        set(v) { prefs.edit().putInt(KEY_HAPTIC, v).apply() }

    val theme: Theme get() = THEMES[themeIndex]

    private companion object {
        const val KEY_MODEL = "model"
        const val KEY_PASSIVE = "passive"
        const val KEY_THEME = "theme"
        const val KEY_HAPTIC = "haptic"
        const val KEY_RESULTS = "results"
    }
}
