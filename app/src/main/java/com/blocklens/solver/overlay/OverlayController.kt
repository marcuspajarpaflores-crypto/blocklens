package com.blocklens.solver.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.blocklens.solver.capture.GridGeometry
import com.blocklens.solver.core.Board
import com.blocklens.solver.core.ComboState
import com.blocklens.solver.core.SIZE
import com.blocklens.solver.core.Solution
import com.blocklens.solver.prefs.Settings

/**
 * The floating layer.
 *
 * Two windows:
 *  1. a full-screen, non-touchable canvas that draws the cell highlights, and
 *  2. a small draggable bubble with the score readout and the on/off switch.
 *
 * Both use TYPE_APPLICATION_OVERLAY, so they sit above the game without the game
 * knowing anything about them.
 */
object OverlayController {

    private var context: Context? = null
    private var settings: Settings? = null
    private var wm: WindowManager? = null

    private var gridView: GridOverlayView? = null
    private var bubble: BubbleView? = null
    private var gridParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var board: Board? = null
    private var geo: GridGeometry? = null
    private var solution: Solution? = null
    private var combo: ComboState = ComboState()
    private var message: String? = null

    fun attach(ctx: Context, s: Settings) {
        context = ctx.applicationContext
        settings = s
        wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    fun detach() {
        hide()
        context = null
        settings = null
        wm = null
    }

    val isShowing: Boolean get() = gridView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        val ctx = context ?: return
        val w = wm ?: return
        if (gridView != null) return

        val gv = GridOverlayView(ctx)
        val gp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        gp.gravity = Gravity.TOP or Gravity.START
        try {
            w.addView(gv, gp)
        } catch (t: Throwable) {
            return
        }
        gridView = gv
        gridParams = gp

        val b = BubbleView(ctx)
        val s = settings
        val bp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        bp.gravity = Gravity.TOP or Gravity.START
        bp.x = s?.bubbleX ?: 24
        bp.y = s?.bubbleY ?: 240
        try {
            w.addView(b, bp)
        } catch (t: Throwable) {
            return
        }
        bubble = b
        bubbleParams = bp
        b.attach(w, bp)
    }

    fun hide() {
        val w = wm
        gridView?.let { v -> try { w?.removeView(v) } catch (_: Throwable) {} }
        bubble?.let { v -> try { w?.removeView(v) } catch (_: Throwable) {} }
        gridView = null
        bubble = null
        gridParams = null
        bubbleParams = null
    }

    fun update(b: Board, g: GridGeometry, s: Solution?, c: ComboState) {
        board = b
        geo = g
        solution = s
        combo = c
        message = null
        gridView?.invalidate()
        bubble?.invalidate()
    }

    fun showMessage(text: String) {
        message = text
        gridView?.invalidate()
        bubble?.invalidate()
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    // ------------------------------------------------------------------ grid

    private class GridOverlayView(ctx: Context) : View(ctx) {

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 11, 16, 32)
            style = Paint.Style.FILL
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val g = geo ?: return
            val sol = solution

            // Faint outline of the calibrated grid, so the user can see the alignment.
            stroke.color = Color.argb(90, 74, 222, 128)
            rect.set(
                g.left.toFloat(), g.top.toFloat(),
                (g.left + g.size).toFloat(), (g.top + g.size).toFloat()
            )
            canvas.drawRect(rect, stroke)

            if (sol != null && sol.moves.isNotEmpty()) {
                // Primary move: solid green.
                drawMove(canvas, g, sol.moves[0].placement.cells, 0xCC4ADE80.toInt(), 0xFF16A34A.toInt(), "1")

                // Second option: dashed amber, only if it is a different spot.
                val s = settings
                if (s != null && s.showSecondOption && sol.moves.size > 1) {
                    val second = sol.moves[1].placement.cells
                    val first = sol.moves[0].placement.cells
                    val same = second.size == first.size &&
                        second.all { a -> first.any { b -> a[0] == b[0] && a[1] == b[1] } }
                    if (!same) {
                        drawMove(canvas, g, second, 0x99FBBF24.toInt(), 0xFFB45309.toInt(), "2")
                    }
                }
            }

            message?.let { m ->
                val cx = g.left + g.size / 2f
                val cy = g.top - 60f
                rect.set(cx - 260f, cy - 44f, cx + 260f, cy + 44f)
                canvas.drawRoundRect(rect, 22f, 22f, labelBg)
                canvas.drawText(m, cx, cy + 12f, text)
            }
        }

        private fun drawMove(
            canvas: Canvas,
            g: GridGeometry,
            cells: List<IntArray>,
            fillColour: Int,
            strokeColour: Int,
            label: String
        ) {
            for (cell in cells) {
                val r = g.cellRect(cell[0], cell[1])
                rect.set(
                    r.left + 3f, r.top + 3f,
                    r.right - 3f, r.bottom - 3f
                )
                fill.color = fillColour
                canvas.drawRoundRect(rect, 10f, 10f, fill)
                stroke.color = strokeColour
                stroke.strokeWidth = 5f
                canvas.drawRoundRect(rect, 10f, 10f, stroke)
            }
            // One number on the anchor cell so the order is obvious.
            val anchor = cells.minWithOrNull(compareBy({ it[0] }, { it[1] })) ?: return
            val r = g.cellRect(anchor[0], anchor[1])
            text.textSize = (g.cell * 0.5f).coerceIn(18f, 64f)
            canvas.drawText(label, r.centerX().toFloat(), r.centerY() + text.textSize / 3f, text)
        }
    }

    // ---------------------------------------------------------------- bubble

    @SuppressLint("ViewConstructor")
    private class BubbleView(ctx: Context) : View(ctx) {

        private var w: WindowManager? = null
        private var params: WindowManager.LayoutParams? = null

        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 11, 16, 32) }
        private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4ADE80.toInt() }
        private val warn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFBBF24.toInt() }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
        }
        private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = 24f
        }
        private val rect = RectF()

        private val d: Float get() = resources.displayMetrics.density

        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        fun attach(wm: WindowManager, p: WindowManager.LayoutParams) {
            w = wm
            params = p
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val d = resources.displayMetrics.density
            setMeasuredDimension((300 * d).toInt(), (150 * d).toInt())
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val k = d
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(rect, 26f * k, 26f * k, bg)

            val sol = solution
            val c = combo
            val lines = sol?.linesCleared ?: 0
            val score = sol?.totalScore ?: 0L

            // Combo chip
            accent.color = if (c.isOnTheEdge()) 0xFFFBBF24.toInt() else 0xFF4ADE80.toInt()
            rect.set(16f * k, 16f * k, 120f * k, 58f * k)
            canvas.drawRoundRect(rect, 14f * k, 14f * k, accent)
            txt.color = Color.rgb(11, 16, 32)
            txt.textSize = 26f * k
            canvas.drawText("x${c.combo}", 30f * k, 46f * k, txt)

            txt.color = Color.WHITE
            txt.textSize = 30f * k
            canvas.drawText("+$score", 136f * k, 48f * k, txt)

            small.textSize = 22f * k
            val sub = when {
                message != null -> message!!
                sol == null -> "Pick your pieces"
                sol.moves.isEmpty() -> "No room for that piece"
                lines > 0 -> "$lines line${if (lines == 1) "" else "s"} cleared"
                else -> "no clear this move"
            }
            canvas.drawText(sub, 18f * k, 92f * k, small)

            small.textSize = 20f * k
            canvas.drawText("tap = re-solve   hold = drag", 18f * k, 124f * k, small)

            // On/off dot
            accent.color = 0xFF4ADE80.toInt()
            canvas.drawCircle(width - 26f * k, 26f * k, 9f * k, accent)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val p = params ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = p.x
                    startY = p.y
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && (kotlin.math.abs(dx) > 12 || kotlin.math.abs(dy) > 12)) {
                        dragging = true
                    }
                    if (dragging) {
                        p.x = startX + dx.toInt()
                        p.y = startY + dy.toInt()
                        try { w?.updateViewLayout(this, p) } catch (_: Throwable) {}
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        settings?.bubbleX = p.x
                        settings?.bubbleY = p.y
                    } else {
                        // Tap: re-read and re-solve.
                        com.blocklens.solver.service.BlockLensAccessibilityService.instance?.reSolve()
                    }
                    return true
                }
            }
            return false
        }
    }
}
