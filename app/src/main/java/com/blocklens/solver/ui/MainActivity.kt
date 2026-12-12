package com.blocklens.solver.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.blocklens.solver.capture.ScreenCapture
import com.blocklens.solver.core.ComboState
import com.blocklens.solver.core.Pieces
import com.blocklens.solver.overlay.OverlayController
import com.blocklens.solver.prefs.Settings
import com.blocklens.solver.service.BlockLensAccessibilityService
import com.blocklens.solver.service.CaptureService

/**
 * The control panel. Everything the user needs to set up and toggle the overlay.
 */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var statusText: TextView
    private lateinit var comboText: TextView
    private lateinit var trayText: TextView
    private lateinit var toggle: Switch

    private val REQ_CAPTURE = 1001
    private val REQ_NOTIF = 1002

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        setContentView(buildUi())
        askNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 16, 32))
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }

        root.addView(TextView(this).apply {
            text = "BlockLens"
            setTextColor(Color.WHITE)
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Reads the game screen and shows where to place your pieces."
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 14f
            setPadding(0, dp(4), 0, dp(18))
        })

        // ---- master switch ----
        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(17, 24, 39))
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        switchRow.addView(TextView(this).apply {
            text = "Overlay"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        toggle = Switch(this).apply {
            isChecked = settings.overlayEnabled
            setOnCheckedChangeListener { _, on ->
                if (on != settings.overlayEnabled) setOverlay(on)
            }
        }
        switchRow.addView(toggle)
        root.addView(switchRow, lp(top = 0))

        statusText = TextView(this).apply {
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 13f
            setPadding(0, dp(10), 0, dp(16))
        }
        root.addView(statusText)

        // ---- step 1: accessibility ----
        root.addView(section("1. Screen reading service"))
        root.addView(body("BlockLens needs the accessibility service to see the game's grid. It only observes — it never taps or changes anything."))
        root.addView(button("Open accessibility settings") {
            startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
            toast("Find \"BlockLens\" and turn it on")
        })

        // ---- step 2: overlay permission ----
        root.addView(section("2. Draw over other apps"))
        root.addView(body("Lets the highlight layer float above the game."))
        root.addView(button("Allow drawing over apps") {
            if (Build.VERSION.SDK_INT >= 23) {
                startActivity(
                    Intent(
                        AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        })

        // ---- step 3: capture ----
        root.addView(section("3. Screen capture (recommended)"))
        root.addView(body("Most games draw their grid on a canvas, so the accessibility tree has no cells to read. Screen capture reads the pixels instead. Nothing is recorded or uploaded."))
        root.addView(button("Start screen capture") { requestCapture() })

        // ---- step 4: align ----
        root.addView(section("4. Align the grid"))
        root.addView(body("Open the game, then align BlockLens's grid to the game's 8x8 board. Do this once per layout."))
        root.addView(button("Align grid to the game") {
            startActivity(Intent(this, CalibrationActivity::class.java))
        })

        // ---- step 5: pieces ----
        root.addView(section("5. Your current pieces"))
        trayText = TextView(this).apply {
            setTextColor(Color.rgb(226, 232, 240))
            textSize = 15f
            setPadding(0, dp(6), 0, dp(8))
        }
        root.addView(trayText)
        root.addView(button("Choose pieces in the tray") {
            startActivity(Intent(this, PiecePickerActivity::class.java))
        })

        // ---- manual board ----
        root.addView(section("Fix the board by hand"))
        root.addView(body("If the automatic read gets a cell wrong, or you would rather not grant screen capture, tap the cells yourself and solve from there."))
        root.addView(button("Edit the board manually") {
            startActivity(Intent(this, BoardEditorActivity::class.java))
        })

        // ---- combo ----
        root.addView(section("Combo"))
        comboText = TextView(this).apply {
            setTextColor(Color.rgb(226, 232, 240))
            textSize = 15f
            setPadding(0, dp(6), 0, dp(8))
        }
        root.addView(comboText)
        val comboRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        comboRow.addWeighted(button("Scored a clear") {
            val s = settings.comboState().afterMove(1)
            settings.setComboState(s)
            refreshStatus()
        }, 1f)
        comboRow.addWeighted(button("No clear") {
            val s = settings.comboState().afterMove(0)
            settings.setComboState(s)
            refreshStatus()
        }, 1f)
        comboRow.addWeighted(button("Reset") {
            settings.resetCombo()
            refreshStatus()
        }, 1f)
        root.addView(comboRow)

        // ---- target app ----
        root.addView(section("Watch only this app (optional)"))
        root.addView(body("Leave empty to work with whatever is on screen. Set a package name to ignore everything else."))
        val targetField = android.widget.EditText(this).apply {
            hint = "com.example.game"
            setText(settings.targetPackage)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(100, 116, 139))
            setBackgroundColor(Color.rgb(17, 24, 39))
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        root.addView(targetField)
        root.addView(button("Save") {
            settings.targetPackage = targetField.text.toString().trim()
            toast("Saved")
        })

        // ---- stop ----
        root.addView(section("Stop everything"))
        root.addView(button("Turn off overlay and stop capture") {
            settings.overlayEnabled = false
            toggle.isChecked = false
            OverlayController.hide()
            stopService(CaptureService.stopIntent(this))
            ScreenCapture.stop()
            refreshStatus()
        })

        root.addView(TextView(this).apply {
            text = "BlockLens is a separate app. It does not modify, patch or repackage the game in any way."
            setTextColor(Color.rgb(100, 116, 139))
            textSize = 12f
            setPadding(0, dp(24), 0, 0)
        })

        val scroll = ScrollView(this)
        scroll.addView(root)
        return scroll
    }

    // ------------------------------------------------------------- helpers

    private fun section(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.rgb(74, 222, 128))
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(22), 0, dp(4))
    }

    private fun body(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.rgb(148, 163, 184))
        textSize = 13f
        setPadding(0, 0, 0, dp(8))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        setTextColor(Color.rgb(11, 16, 32))
        setBackgroundColor(Color.rgb(74, 222, 128))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(4) }
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    // ------------------------------------------------------------- actions

    private fun setOverlay(on: Boolean) {
        settings.overlayEnabled = on
        if (on) {
            if (!settings.hasGrid) {
                toast("Align the grid first (step 4)")
            }
            if (!BlockLensAccessibilityService.isRunning) {
                toast("Turn on the accessibility service (step 1)")
            }
            OverlayController.attach(this, settings)
            OverlayController.show()
            BlockLensAccessibilityService.instance?.reSolve()
        } else {
            OverlayController.hide()
        }
        refreshStatus()
    }

    private fun requestCapture() {
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                val svc = CaptureService.startIntent(this, resultCode, data)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
                toast("Screen capture started")
            } else {
                toast("Screen capture was not granted")
            }
            refreshStatus()
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            }
        }
    }

    private fun refreshStatus() {
        val acc = BlockLensAccessibilityService.isRunning
        val overlay = if (Build.VERSION.SDK_INT >= 23) AndroidSettings.canDrawOverlays(this) else true
        val cap = ScreenCapture.isReady
        val grid = settings.hasGrid

        statusText.text = buildString {
            append(if (acc) "✓" else "✗"); append(" service   ")
            append(if (overlay) "✓" else "✗"); append(" overlay   ")
            append(if (cap) "✓" else "✗"); append(" capture   ")
            append(if (grid) "✓" else "✗"); append(" grid")
        }

        val tray = settings.tray
        trayText.text = if (tray.isEmpty()) {
            "No pieces selected — the overlay can't suggest a move yet."
        } else {
            tray.joinToString("  ·  ") { Pieces.label(it) }
        }

        val c = settings.comboState()
        comboText.text = "Combo x${c.combo}  ·  ${c.stale}/${com.blocklens.solver.core.ScoringRules.CYCLE} misses until it breaks"
        if (toggle.isChecked != settings.overlayEnabled) toggle.isChecked = settings.overlayEnabled
    }
}
