package com.blocklens.solver.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.blocklens.solver.capture.GridGeometry
import com.blocklens.solver.capture.PixelReader
import com.blocklens.solver.capture.ScreenCapture
import com.blocklens.solver.core.SIZE
import com.blocklens.solver.prefs.Settings

/**
 * Aligns the 8x8 grid to the game's board.
 *
 * The screen is transparent, so the game stays visible underneath. The user drags the
 * green square over the board and pinches (or uses the size buttons) to fit it. A live
 * read-out shows how many cells the reader currently sees as filled, which is the
 * quickest way to confirm the alignment is right.
 */
class CalibrationActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var canvasView: AlignView
    private lateinit var readout: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)

        val root = FrameLayout(this)
        canvasView = AlignView(this)
        root.addView(canvasView, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        // Bottom control bar
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(235, 11, 16, 32))
            setPadding(dp(16), dp(12), dp(16), dp(20))
        }
        readout = TextView(this).apply {
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 13f
            text = "Drag the green box over the game's 8x8 board."
        }
        bar.addView(readout)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addWeighted(smallButton("−") { canvasView.resize(-dp(8)) }, 1f)
        row.addWeighted(smallButton("+") { canvasView.resize(dp(8)) }, 1f)
        row.addWeighted(smallButton("Test read") { testRead() }, 2f)
        row.addWeighted(smallButton("Save") { save() }, 2f)
        bar.addView(row)

        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM }
        root.addView(bar, params)

        setContentView(root)
    }

    private fun save() {
        val g = canvasView.geometry()
        settings.saveGrid(g.left, g.top, g.size)
        Toast.makeText(this, "Grid saved", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun testRead() {
        val g = canvasView.geometry()
        if (!ScreenCapture.isReady) {
            readout.text = "Start screen capture first (step 3 on the main screen)."
            return
        }
        val bmp = ScreenCapture.grab()
        if (bmp == null) {
            readout.text = "No frame yet — wait a second and try again."
            return
        }
        try {
            val r = PixelReader.read(bmp, g, settings.fillThreshold)
            readout.text = "Read ${r.board.filledCount()} filled cells " +
                "(confidence ${(r.confidence * 100).toInt()}%). " +
                "If that looks wrong, nudge the box."
        } finally {
            bmp.recycle()
        }
    }

    private fun smallButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        setTextColor(Color.rgb(11, 16, 32))
        setBackgroundColor(Color.rgb(74, 222, 128))
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ------------------------------------------------------------- the view

    private inner class AlignView(ctx: Activity) : View(ctx) {

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = 0xFF4ADE80.toInt()
        }
        private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.argb(140, 74, 222, 128)
        }
        private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(40, 74, 222, 128)
        }
        private val rect = RectF()

        private var left = 0f
        private var top = 0f
        private var size = 0f

        private var downX = 0f
        private var downY = 0f
        private var startLeft = 0f
        private var startTop = 0f
        private var startSize = 0f
        private var pinchStart = 0f

        init {
            post {
                if (settings.hasGrid) {
                    left = settings.gridLeft.toFloat()
                    top = settings.gridTop.toFloat()
                    size = settings.gridSize.toFloat()
                } else {
                    // Sensible default: a square centred on the screen.
                    val w = width.toFloat()
                    val h = height.toFloat()
                    size = minOf(w, h) * 0.72f
                    left = (w - size) / 2f
                    top = (h - size) / 2f - h * 0.05f
                }
                invalidate()
            }
        }

        fun geometry(): GridGeometry =
            GridGeometry(left.toInt(), top.toInt(), size.toInt())

        fun resize(delta: Int) {
            size = (size + delta).coerceIn(120f, minOf(width, height).toFloat())
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            rect.set(left, top, left + size, top + size)
            canvas.drawRect(rect, shade)
            canvas.drawRect(rect, stroke)

            val cell = size / SIZE
            for (i in 1 until SIZE) {
                val x = left + i * cell
                canvas.drawLine(x, top, x, top + size, grid)
                val y = top + i * cell
                canvas.drawLine(left, y, left + size, y, grid)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x; downY = event.y
                    startLeft = left; startTop = top; startSize = size
                    pinchStart = 0f
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount >= 2) {
                        pinchStart = spacing(event)
                        startSize = size
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount >= 2 && pinchStart > 0f) {
                        val s = spacing(event)
                        val factor = s / pinchStart
                        size = (startSize * factor).coerceIn(120f, minOf(width, height).toFloat())
                    } else {
                        left = startLeft + (event.x - downX)
                        top = startTop + (event.y - downY)
                    }
                    invalidate()
                    return true
                }
            }
            return true
        }

        private fun spacing(e: MotionEvent): Float {
            if (e.pointerCount < 2) return 0f
            val dx = e.getX(0) - e.getX(1)
            val dy = e.getY(0) - e.getY(1)
            return kotlin.math.sqrt(dx * dx + dy * dy)
        }
    }
}
