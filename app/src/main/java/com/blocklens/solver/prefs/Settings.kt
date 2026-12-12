package com.blocklens.solver.prefs

import android.content.Context
import android.content.SharedPreferences
import com.blocklens.solver.core.ComboState

/**
 * All persisted state. Deliberately tiny and synchronous: the accessibility service
 * reads it on every event, so it must never block.
 */
class Settings(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("blocklens", Context.MODE_PRIVATE)

    // ---- overlay on/off -----------------------------------------------------
    var overlayEnabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, false)
        set(v) = sp.edit().putBoolean(KEY_ENABLED, v).apply()

    // ---- which app to watch -------------------------------------------------
    /** Package name of the game. Empty = watch whatever is in the foreground. */
    var targetPackage: String
        get() = sp.getString(KEY_TARGET, "") ?: ""
        set(v) = sp.edit().putString(KEY_TARGET, v).apply()

    // ---- grid geometry ------------------------------------------------------
    var gridLeft: Int
        get() = sp.getInt(KEY_LEFT, -1)
        set(v) = sp.edit().putInt(KEY_LEFT, v).apply()

    var gridTop: Int
        get() = sp.getInt(KEY_TOP, -1)
        set(v) = sp.edit().putInt(KEY_TOP, v).apply()

    var gridSize: Int
        get() = sp.getInt(KEY_SIZE, 0)
        set(v) = sp.edit().putInt(KEY_SIZE, v).apply()

    val hasGrid: Boolean get() = gridLeft >= 0 && gridTop >= 0 && gridSize > 0

    fun saveGrid(left: Int, top: Int, size: Int) {
        sp.edit().putInt(KEY_LEFT, left).putInt(KEY_TOP, top).putInt(KEY_SIZE, size).apply()
    }

    // ---- capture mode -------------------------------------------------------
    /**
     * true  = read pixels from a screen capture (works for any game, needs the
     *         one-time "Start capture" permission).
     * false = read the accessibility node tree (works only if the game exposes
     *         its cells as views).
     */
    var useScreenCapture: Boolean
        get() = sp.getBoolean(KEY_CAPTURE, true)
        set(v) = sp.edit().putBoolean(KEY_CAPTURE, v).apply()

    /** A cell counts as filled when its centre differs from the empty colour by this much. */
    var fillThreshold: Int
        get() = sp.getInt(KEY_THRESHOLD, 40)
        set(v) = sp.edit().putInt(KEY_THRESHOLD, v).apply()

    // ---- tray ---------------------------------------------------------------
    /** Catalogue ids of the pieces currently in the tray, in tray order. */
    var tray: List<String>
        get() = (sp.getString(KEY_TRAY, "") ?: "")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        set(v) = sp.edit().putString(KEY_TRAY, v.joinToString(",")).apply()

    // ---- combo --------------------------------------------------------------
    var combo: Int
        get() = sp.getInt(KEY_COMBO, 1)
        set(v) = sp.edit().putInt(KEY_COMBO, v).apply()

    var comboStale: Int
        get() = sp.getInt(KEY_STALE, 0)
        set(v) = sp.edit().putInt(KEY_STALE, v).apply()

    fun comboState(): ComboState = ComboState(combo.coerceAtLeast(1), comboStale)

    fun setComboState(s: ComboState) {
        sp.edit().putInt(KEY_COMBO, s.combo).putInt(KEY_STALE, s.stale).apply()
    }

    fun resetCombo() = setComboState(ComboState())

    // ---- overlay look -------------------------------------------------------
    var showSecondOption: Boolean
        get() = sp.getBoolean(KEY_SECOND, true)
        set(v) = sp.edit().putBoolean(KEY_SECOND, v).apply()

    var bubbleX: Int
        get() = sp.getInt(KEY_BX, 24)
        set(v) = sp.edit().putInt(KEY_BX, v).apply()

    var bubbleY: Int
        get() = sp.getInt(KEY_BY, 240)
        set(v) = sp.edit().putInt(KEY_BY, v).apply()

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_TARGET = "target"
        private const val KEY_LEFT = "left"
        private const val KEY_TOP = "top"
        private const val KEY_SIZE = "size"
        private const val KEY_CAPTURE = "capture"
        private const val KEY_THRESHOLD = "threshold"
        private const val KEY_TRAY = "tray"
        private const val KEY_COMBO = "combo"
        private const val KEY_STALE = "stale"
        private const val KEY_SECOND = "second"
        private const val KEY_BX = "bx"
        private const val KEY_BY = "by"
    }
}
