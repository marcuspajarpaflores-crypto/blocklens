package com.blocklens.solver.core

/** One concrete placement of a shape on the board. */
data class Placement(
    val shapeId: String,
    val rotation: Int,
    val row: Int,
    val col: Int,
    val cells: List<IntArray>
) {
    fun contains(r: Int, c: Int): Boolean = cells.any { it[0] == r && it[1] == c }
}

/** A move: which tray slot was used, and where it went. */
data class Move(val pieceIndex: Int, val placement: Placement)

/** The solver's answer. */
data class Solution(
    val moves: List<Move>,
    val totalScore: Long,
    val linesCleared: Int,
    val finalBoard: Board,
    val comboAfter: ComboState
) {
    val isEmpty: Boolean get() = moves.isEmpty()
}

/**
 * Exhaustive-with-beam search over the current tray.
 *
 * For a single piece the search is fully exhaustive (every rotation x every anchor).
 * For 2-3 pieces it is a beam search: at each depth the best [beamWidth] distinct
 * boards survive, which keeps a phone-class CPU well under a frame budget while
 * still exploring every ordering of the tray.
 */
object Solver {

    /** All legal placements of [shape] on [board]. */
    fun placements(board: Board, shape: Shape, shapeId: String): List<Placement> {
        val out = ArrayList<Placement>(64)
        val rots = shape.rotations()
        for ((ri, rot) in rots.withIndex()) {
            for (r in 0..(SIZE - rot.height)) {
                for (c in 0..(SIZE - rot.width)) {
                    var ok = true
                    for (cell in rot.cells) {
                        if (!board.isEmpty(r + cell[0], c + cell[1])) { ok = false; break }
                    }
                    if (ok) {
                        val abs = rot.cells.map { intArrayOf(r + it[0], c + it[1]) }
                        out.add(Placement(shapeId, ri, r, c, abs))
                    }
                }
            }
        }
        return out
    }

    /** Applies [placement] to a copy of [board] and clears every completed line. */
    fun apply(board: Board, placement: Placement, colour: Int = 1): Pair<Board, Int> {
        val next = board.copy()
        for (cell in placement.cells) next[cell[0], cell[1]] = colour
        val rows = next.fullRows()
        val cols = next.fullCols()
        for (r in rows) for (c in 0 until SIZE) next[r, c] = 0
        for (c in cols) for (r in 0 until SIZE) next[r, c] = 0
        return next to (rows.size + cols.size)
    }

    /**
     * Static evaluation of a board for the beam, in "score points" so it can be added
     * to the accumulated score. Rewards lines that are one or two cells from complete
     * (those are the moves that actually score next), punishes buried single holes and
     * a crowded board.
     */
    fun heuristic(board: Board): Double {
        var h = 0.0
        var filled = 0
        for (r in 0 until SIZE) {
            var n = 0
            for (c in 0 until SIZE) if (!board.isEmpty(r, c)) n++
            filled += n
            h += when (n) {
                7 -> 7.0
                6 -> 2.5
                5 -> 0.6
                else -> 0.0
            }
        }
        for (c in 0 until SIZE) {
            var n = 0
            for (r in 0 until SIZE) if (!board.isEmpty(r, c)) n++
            h += when (n) {
                7 -> 7.0
                6 -> 2.5
                5 -> 0.6
                else -> 0.0
            }
        }
        // Buried holes: an empty cell with all four neighbours filled is very hard to use.
        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) {
                if (!board.isEmpty(r, c)) continue
                val up = r > 0 && !board.isEmpty(r - 1, c)
                val down = r < SIZE - 1 && !board.isEmpty(r + 1, c)
                val left = c > 0 && !board.isEmpty(r, c - 1)
                val right = c < SIZE - 1 && !board.isEmpty(r, c + 1)
                if (up && down && left && right) h -= 4.0
            }
        }
        // Crowding: a fuller board is closer to losing.
        h -= filled * 0.35
        return h
    }

    private class Node(
        val board: Board,
        val score: Long,
        val combo: ComboState,
        val lines: Int,
        val moves: List<Move>,
        val usedMask: Int
    ) {
        var value: Double = 0.0
    }

    /**
     * Finds the highest-scoring way to place [shapes] (in any order) on [board].
     *
     * @param shapes the pieces currently in the tray, in tray order
     * @param shapeIds the catalogue ids matching [shapes], for reporting
     * @param combo the combo state before the move
     * @param beamWidth how many boards survive each depth (>= 1)
     */
    fun solve(
        board: Board,
        shapes: List<Shape>,
        shapeIds: List<String>,
        combo: ComboState = ComboState(),
        beamWidth: Int = 48
    ): Solution {
        if (shapes.isEmpty()) {
            return Solution(emptyList(), 0, 0, board, combo)
        }

        // Pre-compute placements per tray slot.
        val perSlot = shapes.mapIndexed { i, s -> placements(board, s, shapeIds.getOrElse(i) { "piece$i" }) }

        var beam = ArrayList<Node>(1)
        beam.add(Node(board, 0L, combo, 0, emptyList(), 0))

        for (depth in shapes.indices) {
            val next = ArrayList<Node>(beam.size * 64)
            for (node in beam) {
                for (slot in shapes.indices) {
                    if (node.usedMask and (1 shl slot) != 0) continue
                    // Recompute placements against this node's board.
                    val pls = if (node.board === board) perSlot[slot]
                    else placements(node.board, shapes[slot], shapeIds.getOrElse(slot) { "piece$slot" })
                    for (p in pls) {
                        val (nb, lines) = apply(node.board, p)
                        val gained = ScoringRules.gained(lines, node.combo.combo)
                        val nc = node.combo.afterMove(lines)
                        val n = Node(
                            nb,
                            node.score + gained,
                            nc,
                            node.lines + lines,
                            node.moves + Move(slot, p),
                            node.usedMask or (1 shl slot)
                        )
                        n.value = n.score + heuristic(nb)
                        next.add(n)
                    }
                }
            }
            if (next.isEmpty()) break

            // Keep the best distinct boards.
            next.sortByDescending { it.value }
            val kept = ArrayList<Node>(beamWidth)
            val seen = HashSet<Long>(beamWidth * 2)
            for (n in next) {
                if (seen.add(n.board.key())) {
                    kept.add(n)
                    if (kept.size >= beamWidth) break
                }
            }
            beam = kept
        }

        val winner = beam.firstOrNull() ?: return Solution(emptyList(), 0, 0, board, combo)
        return Solution(
            winner.moves,
            winner.score,
            winner.lines,
            winner.board,
            winner.combo
        )
    }

    /**
     * Convenience for the overlay: the single best placement for one piece, plus the
     * runner-up so the UI can show a second option.
     */
    fun bestSingle(board: Board, shape: Shape, shapeId: String, combo: ComboState): List<Solution> {
        val pls = placements(board, shape, shapeId)
        val scored = pls.map { p ->
            val (nb, lines) = apply(board, p)
            val gained = ScoringRules.gained(lines, combo.combo)
            Solution(
                listOf(Move(0, p)),
                gained,
                lines,
                nb,
                combo.afterMove(lines)
            )
        }
        return scored.sortedByDescending { it.totalScore + heuristic(it.finalBoard) }
    }
}
