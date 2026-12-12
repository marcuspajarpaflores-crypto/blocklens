package com.blocklens.solver.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.blocklens.solver.core.Pieces
import com.blocklens.solver.core.Shape
import com.blocklens.solver.prefs.Settings

/**
 * Lets the user say which pieces are in the tray, in tray order.
 *
 * The game hands out up to three pieces at a time; the solver searches every ordering,
 * so the order here only matters for the "1 / 2 / 3" labels on the overlay.
 */
class PiecePickerActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var trayLabel: TextView
    private lateinit var grid: GridLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 16, 32))
            setPadding(dp(16), dp(24), dp(16), dp(16))
        }

        root.addView(TextView(this).apply {
            text = "Current pieces"
            setTextColor(Color.WHITE)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Tap the shapes that are in your tray. Tap again to remove."
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 13f
            setPadding(0, dp(4), 0, dp(12))
        })

        trayLabel = TextView(this).apply {
            setTextColor(Color.rgb(74, 222, 128))
            textSize = 15f
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(trayLabel)

        grid = GridLayout(this).apply { columnCount = 4 }
        root.addView(grid)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addWeighted(btn("Clear") {
            settings.tray = emptyList()
            refresh()
        }, 1f)
        row.addWeighted(btn("Done") { finish() }, 1f)
        root.addView(row)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        buildTiles()
        refresh()
    }

    private fun buildTiles() {
        for ((id, shape) in Pieces.catalogue) {
            val tile = TileView(this, shape, Pieces.label(id))
            tile.setOnClickListener { toggle(id) }
            val lp = GridLayout.LayoutParams()
            lp.width = dp(78)
            lp.height = dp(78)
            lp.setMargins(dp(4), dp(4), dp(4), dp(4))
            grid.addView(tile, lp)
        }
    }

    private fun toggle(id: String) {
        val tray = settings.tray.toMutableList()
        if (tray.contains(id)) tray.remove(id) else if (tray.size < 3) tray.add(id)
        settings.tray = tray
        refresh()
    }

    private fun refresh() {
        val tray = settings.tray
        trayLabel.text = if (tray.isEmpty()) "Nothing selected"
        else tray.mapIndexed { i, id -> "${i + 1}. ${Pieces.label(id)}" }.joinToString("   ")
        for (i in 0 until grid.childCount) {
            val v = grid.getChildAt(i) as? TileView ?: continue
            v.isPicked = tray.contains(v.id)
            v.invalidate()
        }
    }

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(Color.rgb(11, 16, 32))
        setBackgroundColor(Color.rgb(74, 222, 128))
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** One shape tile. */
    private class TileView(ctx: Activity, val shape: Shape, val id: String) : View(ctx) {

        var isPicked = false

        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val cell = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            bg.color = if (isPicked) Color.rgb(20, 60, 40) else Color.rgb(17, 24, 39)
            canvas.drawRoundRect(rect, 14f, 14f, bg)

            val pad = 12f
            val avail = minOf(width, height) - pad * 2 - 14f
            val s = minOf(avail / shape.width, avail / shape.height)
            val ox = (width - s * shape.width) / 2f
            val oy = (height - s * shape.height) / 2f - 6f

            cell.color = if (isPicked) 0xFF4ADE80.toInt() else Color.rgb(71, 85, 105)
            for (c in shape.cells) {
                rect.set(
                    ox + c[1] * s + 1f,
                    oy + c[0] * s + 1f,
                    ox + (c[1] + 1) * s - 1f,
                    oy + (c[0] + 1) * s - 1f
                )
                canvas.drawRoundRect(rect, 3f, 3f, cell)
            }
        }
    }
}
