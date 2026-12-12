package com.blocklens.solver.capture

import android.graphics.Rect
import com.blocklens.solver.core.SIZE

/**
 * Where the 8x8 grid sits on screen, in screen pixels.
 *
 * The user aligns this once per game layout (and again if they rotate the phone or
 * change the game's zoom). Everything else — reading cells, drawing highlights —
 * is derived from it.
 */
data class GridGeometry(
    val left: Int,
    val top: Int,
    val size: Int
) {
    val cell: Float get() = size / SIZE.toFloat()

    fun cellRect(row: Int, col: Int): Rect {
        val x0 = left + (col * cell).toInt()
        val y0 = top + (row * cell).toInt()
        val x1 = left + ((col + 1) * cell).toInt()
        val y1 = top + ((row + 1) * cell).toInt()
        return Rect(x0, y0, x1, y1)
    }

    fun cellCenter(row: Int, col: Int): Pair<Int, Int> {
        val r = cellRect(row, col)
        return r.centerX() to r.centerY()
    }

    fun bounds(): Rect = Rect(left, top, left + size, top + size)

    /** True when a screen point falls inside the grid. */
    fun contains(x: Int, y: Int): Boolean =
        x >= left && x < left + size && y >= top && y < top + size

    /** Which cell a screen point is in, or null. */
    fun cellAt(x: Int, y: Int): Pair<Int, Int>? {
        if (!contains(x, y)) return null
        val c = ((x - left) / cell).toInt().coerceIn(0, SIZE - 1)
        val r = ((y - top) / cell).toInt().coerceIn(0, SIZE - 1)
        return r to c
    }
}
