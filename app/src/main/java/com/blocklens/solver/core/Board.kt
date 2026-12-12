package com.blocklens.solver.core

/** Grid side length. The game is a fixed 8x8 board. */
const val SIZE = 8

/**
 * Immutable-by-convention 8x8 board.
 *
 * A cell holds 0 for "empty" or a positive colour id (1..n) for a filled block.
 * Colour ids are only used for rendering / detection; the solver treats every
 * non-zero value as "occupied", because the game clears a line regardless of
 * the colours in it.
 */
class Board(val cells: IntArray = IntArray(SIZE * SIZE)) {

    init {
        require(cells.size == SIZE * SIZE) { "board must be ${SIZE * SIZE} cells" }
    }

    fun copy(): Board = Board(cells.copyOf())

    operator fun get(r: Int, c: Int): Int = cells[r * SIZE + c]

    operator fun set(r: Int, c: Int, value: Int) {
        cells[r * SIZE + c] = value
    }

    fun isEmpty(r: Int, c: Int): Boolean = cells[r * SIZE + c] == 0

    fun filledCount(): Int {
        var n = 0
        for (v in cells) if (v != 0) n++
        return n
    }

    fun isEmptyBoard(): Boolean = cells.all { it == 0 }

    /** Stable 64-bit fingerprint, used to de-duplicate equivalent placements. */
    fun key(): Long {
        var h = -0x340d631b7bdddcdbL
        for (v in cells) {
            h = h xor (v.toLong() + -0x61c8864680b583ebL + (h shl 6) + (h ushr 2))
        }
        return h
    }

    fun sameAs(other: Board): Boolean = cells.contentEquals(other.cells)

    /** Row indices that are completely filled. */
    fun fullRows(): List<Int> {
        val out = ArrayList<Int>(SIZE)
        for (r in 0 until SIZE) {
            var full = true
            for (c in 0 until SIZE) if (cells[r * SIZE + c] == 0) { full = false; break }
            if (full) out.add(r)
        }
        return out
    }

    /** Column indices that are completely filled. */
    fun fullCols(): List<Int> {
        val out = ArrayList<Int>(SIZE)
        for (c in 0 until SIZE) {
            var full = true
            for (r in 0 until SIZE) if (cells[r * SIZE + c] == 0) { full = false; break }
            if (full) out.add(c)
        }
        return out
    }

    fun toAscii(): String {
        val sb = StringBuilder()
        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) sb.append(if (cells[r * SIZE + c] == 0) '.' else '#')
            sb.append('\n')
        }
        return sb.toString()
    }

    companion object {
        /** Parses 8 lines of 8 characters; '.' or '0' is empty, anything else is filled. */
        fun parse(text: String): Board {
            val rows = text.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
            require(rows.size == SIZE) { "expected $SIZE rows, got ${rows.size}" }
            val b = Board()
            for (r in 0 until SIZE) {
                val line = rows[r]
                require(line.length >= SIZE) { "row $r too short" }
                for (c in 0 until SIZE) {
                    val ch = line[c]
                    b[r, c] = if (ch == '.' || ch == '0' || ch == ' ') 0 else 1
                }
            }
            return b
        }
    }
}
