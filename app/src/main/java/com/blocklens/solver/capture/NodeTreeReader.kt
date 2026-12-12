package com.blocklens.solver.capture

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.blocklens.solver.core.Board
import com.blocklens.solver.core.SIZE

/**
 * Reads the board from the accessibility node tree instead of pixels.
 *
 * This only works when the game draws its cells as real views (a Compose/View grid,
 * a RecyclerView of cells, or a Canvas view that publishes virtual nodes). Many games
 * draw everything into one Canvas, in which case there is nothing to read and the
 * pixel path is the one to use. We try this first because it is exact when it works.
 *
 * Strategy: collect every node whose bounds are roughly square and small relative to
 * the grid, then look for a set of 64 of them arranged in 8 rows of 8. A node counts
 * as "filled" when it is clickable/selected, has a non-empty text or content
 * description, or reports itself as enabled while its siblings do not.
 */
object NodeTreeReader {

    data class NodeCell(val row: Int, val col: Int, val filled: Boolean, val bounds: Rect)

    /**
     * @param root the window root to scan
     * @param geo the calibrated grid, used to decide which nodes belong to the board
     * @return a board, or null when the tree does not look like an 8x8 grid
     */
    fun read(root: AccessibilityNodeInfo?, geo: GridGeometry): Board? {
        if (root == null) return null
        val nodes = ArrayList<AccessibilityNodeInfo>(256)
        collect(root, nodes, 0)

        val grid = geo.bounds()
        val candidates = nodes.filter { n ->
            val b = Rect()
            n.getBoundsInScreen(b)
            b.width() > 4 && b.height() > 4 &&
                b.width() <= geo.cell * 1.6f && b.height() <= geo.cell * 1.6f &&
                Rect.intersects(b, grid)
        }
        if (candidates.size < 64) return null

        // Bucket each candidate into a cell of the calibrated grid.
        val byCell = HashMap<Int, MutableList<AccessibilityNodeInfo>>()
        for (n in candidates) {
            val b = Rect()
            n.getBoundsInScreen(b)
            val cell = geo.cellAt(b.centerX(), b.centerY()) ?: continue
            byCell.getOrPut(cell.first * SIZE + cell.second) { ArrayList() }.add(n)
        }
        if (byCell.size < 48) return null // not a full grid; probably not the board

        val board = Board()
        for ((idx, list) in byCell) {
            if (list.any { isFilled(it) }) board.cells[idx] = 1
        }
        return board
    }

    private fun isFilled(n: AccessibilityNodeInfo): Boolean {
        if (n.isSelected || n.isChecked) return true
        val text = n.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty() && text != "0" && text != ".") return true
        val desc = n.contentDescription?.toString()?.trim().orEmpty()
        if (desc.isNotEmpty() && !desc.equals("empty", true) && !desc.equals("blank", true)) return true
        // A view that is clickable but disabled is a common "occupied" marker.
        if (n.isClickable && !n.isEnabled) return true
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (depth > 40 || out.size > 4000) return
        out.add(n)
        for (i in 0 until n.childCount) {
            val child = n.getChild(i) ?: continue
            collect(child, out, depth + 1)
        }
    }
}
