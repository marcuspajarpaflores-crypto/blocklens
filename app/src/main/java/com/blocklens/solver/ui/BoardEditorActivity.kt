package com.blocklens.solver.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.blocklens.solver.capture.GridGeometry
import com.blocklens.solver.core.Board
import com.blocklens.solver.core.Pieces
import com.blocklens.solver.core.SIZE
import com.blocklens.solver.core.Solver
import com.blocklens.solver.prefs.Settings
import com.blocklens.solver.service.BlockLensAccessibilityService

/**
 * Manual board editor.
 *
 * The overlay's automatic read is usually right, but a game with unusual colours or a
 * badly aligned grid can confuse it. Here the user taps cells to match what they see,
 * and the solver runs on exactly that board. This is also the way to use BlockLens
 * without granting screen capture at all.
 */
class BoardEditorActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var view: EditorView
    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)

        val root = FrameLayout(this)
        view = EditorView(this)
        root.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(240, 11, 16, 32))
            setPadding(dp(16), dp(12), dp(16), dp(20))
        }
        info = TextView(this).apply {
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 13f
        }
        bar.addView(info)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addWeighted(btn("Clear") {
            view.board = Board()
            view.invalidate()
            updateInfo()
        }, 1f)
        row.addWeighted(btn("Solve") {
            solve()
        }, 1f)
        row.addWeighted(btn("Done") { finish() }, 1f)
        bar.addView(row)

        root.addView(bar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM })

        setContentView(root)

        // Seed from the last automatic read, if there is one.
        val last = BlockLensAccessibilityService.instance?.currentBoard()
        view.board = last?.copy() ?: Board()
        updateInfo()
    }

    private fun solve() {
        val tray = settings.tray
        val shapes = tray.mapNotNull { Pieces.shape(it) }
        val ids = tray.filter { Pieces.shape(it) != null }
        if (shapes.isEmpty()) {
            info.text = "Pick your pieces first (main screen, step 5)."
            return
        }
        val combo = settings.comboState()
        val sol = Solver.solve(view.board, shapes, ids, combo, beamWidth = 40)
        if (sol.moves.isEmpty()) {
            info.text = "No legal placement for those pieces on this board."
            return
        }
        val firstMove = sol.moves[0]
        val first = firstMove.placement
        info.text = "Best: +${sol.totalScore} points, ${sol.linesCleared} line(s) cleared. " +
            "Place piece ${firstMove.pieceIndex + 1} at row ${first.row + 1}, column ${first.col + 1}."
        // Push it to the overlay so the highlight appears over the game.
        BlockLensAccessibilityService.instance?.solveFor(view.board)
    }

    private fun updateInfo() {
        info.text = "Tap cells to match the game. ${view.board.filledCount()} filled."
    }

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(Color.rgb(11, 16, 32))
        setBackgroundColor(Color.rgb(74, 222, 128))
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private inner class EditorView(ctx: Activity) : View(ctx) {

        var board: Board = Board()

        private val cellFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val gridLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.rgb(51, 65, 85)
        }
        private val rect = RectF()
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }

        private var left = 0f
        private var top = 0f
        private var size = 0f

        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
            super.onSizeChanged(w, h, ow, oh)
            size = minOf(w, h) * 0.9f
            left = (w - size) / 2f
            top = (h - size) / 2f - h * 0.06f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cell = size / SIZE
            for (r in 0 until SIZE) {
                for (c in 0 until SIZE) {
                    rect.set(
                        left + c * cell, top + r * cell,
                        left + (c + 1) * cell, top + (r + 1) * cell
                    )
                    cellFill.color = if (board[r, c] != 0) 0xFF4ADE80.toInt() else Color.rgb(17, 24, 39)
                    canvas.drawRect(rect, cellFill)
                    canvas.drawRect(rect, gridLine)
                }
            }
            // Row/column numbers, so the solver's answer is easy to follow.
            label.textSize = (cell * 0.3f).coerceIn(14f, 30f)
            for (i in 0 until SIZE) {
                canvas.drawText("${i + 1}", left + i * cell + cell / 2f, top - 8f, label)
                canvas.drawText("${i + 1}", left - 18f, top + i * cell + cell / 2f + 8f, label)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked != MotionEvent.ACTION_DOWN) return true
            val cell = size / SIZE
            if (size <= 0f) return true
            val c = ((event.x - left) / cell).toInt()
            val r = ((event.y - top) / cell).toInt()
            if (r in 0 until SIZE && c in 0 until SIZE) {
                board[r, c] = if (board[r, c] == 0) 1 else 0
                invalidate()
                updateInfo()
            }
            return true
        }
    }
}
