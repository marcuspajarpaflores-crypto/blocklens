package com.blocklens.solver.core

/**
 * A polyomino: a set of (row, col) offsets normalised so that the minimum row and
 * column are both 0.
 */
class Shape(val cells: List<IntArray>) {

    val height: Int
    val width: Int
    val size: Int = cells.size

    init {
        var maxR = 0
        var maxC = 0
        for (cell in cells) {
            if (cell[0] > maxR) maxR = cell[0]
            if (cell[1] > maxC) maxC = cell[1]
        }
        height = maxR + 1
        width = maxC + 1
    }

    /** Rotates 90 degrees clockwise and re-normalises. */
    fun rotated(): Shape {
        // (r, c) -> (c, maxR - r)
        val maxR = height - 1
        val out = cells.map { intArrayOf(it[1], maxR - it[0]) }
        return normalise(out)
    }

    fun key(): String {
        val sorted = cells.sortedWith(compareBy({ it[0] }, { it[1] }))
        return sorted.joinToString(";") { "${it[0]},${it[1]}" }
    }

    /** All distinct rotations of this shape (1, 2 or 4 of them). */
    fun rotations(): List<Shape> {
        val out = ArrayList<Shape>(4)
        val seen = HashSet<String>()
        var s = this
        for (i in 0 until 4) {
            if (seen.add(s.key())) out.add(s)
            s = s.rotated()
        }
        return out
    }

    companion object {
        fun normalise(raw: List<IntArray>): Shape {
            var minR = Int.MAX_VALUE
            var minC = Int.MAX_VALUE
            for (cell in raw) {
                if (cell[0] < minR) minR = cell[0]
                if (cell[1] < minC) minC = cell[1]
            }
            val out = raw.map { intArrayOf(it[0] - minR, it[1] - minC) }
                .sortedWith(compareBy({ it[0] }, { it[1] }))
            return Shape(out)
        }

        /** Builds a shape from an ASCII picture, e.g. listOf("##", ".#"). */
        fun of(vararg rows: String): Shape {
            val raw = ArrayList<IntArray>()
            rows.forEachIndexed { r, line ->
                line.forEachIndexed { c, ch ->
                    if (ch == '#' || ch == 'X' || ch == '1') raw.add(intArrayOf(r, c))
                }
            }
            return normalise(raw)
        }
    }
}

/**
 * The piece catalogue. Every entry is one of the shapes the game can hand you;
 * the tray picker in the app shows them so the user can tell the solver what is
 * currently on screen.
 */
object Pieces {

    /** id -> base shape (rotations are generated on demand). */
    val catalogue: List<Pair<String, Shape>> = listOf(
        // 1 cell
        "dot" to Shape.of("#"),
        // 2 cells
        "domino" to Shape.of("##"),
        // 3 cells
        "trio-i" to Shape.of("###"),
        "trio-l" to Shape.of("##", "#."),
        // 4 cells
        "quad-i" to Shape.of("####"),
        "quad-o" to Shape.of("##", "##"),
        "quad-l" to Shape.of("###", "#.."),
        "quad-j" to Shape.of("###", "..#"),
        "quad-s" to Shape.of(".##", "##."),
        "quad-z" to Shape.of("##.", ".##"),
        "quad-t" to Shape.of("###", ".#."),
        // 5 cells
        "penta-i" to Shape.of("#####"),
        "penta-l" to Shape.of("####", "#..."),
        "penta-plus" to Shape.of(".#.", "###", ".#."),
        "penta-t" to Shape.of("###", ".#.", ".#."),
        "penta-u" to Shape.of("#.#", "###"),
        "penta-v" to Shape.of("#..", "#..", "###"),
        "penta-w" to Shape.of("#..", "##.", ".##"),
        "penta-z" to Shape.of("##.", ".#.", ".##"),
        "penta-s" to Shape.of(".##", "##.", "#.."),
        "penta-y" to Shape.of(".#", "##", ".#", ".#"),
        // 3x3 blocks
        "block-3x3" to Shape.of("###", "###", "###"),
        "block-2x3" to Shape.of("###", "###"),
        "block-3x2" to Shape.of("##", "##", "##"),
        "corner-3" to Shape.of("###", "#..", "#.."),
        "corner-3b" to Shape.of("###", "..#", "..#"),
        "l-3x3" to Shape.of("###", "#..", "###"),
        "t-3x3" to Shape.of("###", ".#.", ".#."),
        "s-3x3" to Shape.of(".##", "##.", "#.."),
        "z-3x3" to Shape.of("##.", ".##", "..#"),
        "diag-3" to Shape.of("#..", ".#.", "..#"),
        "diag-3b" to Shape.of("..#", ".#.", "#..")
    )

    private val byId: Map<String, Shape> = catalogue.toMap()

    fun shape(id: String): Shape? = byId[id]

    fun label(id: String): String = when (id) {
        "dot" -> "1"
        "domino" -> "2"
        "trio-i" -> "3 I"
        "trio-l" -> "3 L"
        "quad-i" -> "4 I"
        "quad-o" -> "4 O"
        "quad-l" -> "4 L"
        "quad-j" -> "4 J"
        "quad-s" -> "4 S"
        "quad-z" -> "4 Z"
        "quad-t" -> "4 T"
        "penta-i" -> "5 I"
        "penta-l" -> "5 L"
        "penta-plus" -> "5 +"
        "penta-t" -> "5 T"
        "penta-u" -> "5 U"
        "penta-v" -> "5 V"
        "penta-w" -> "5 W"
        "penta-z" -> "5 Z"
        "penta-s" -> "5 S"
        "penta-y" -> "5 Y"
        "block-3x3" -> "3x3"
        "block-2x3" -> "2x3"
        "block-3x2" -> "3x2"
        "corner-3" -> "corner"
        "corner-3b" -> "corner b"
        "l-3x3" -> "L big"
        "t-3x3" -> "T big"
        "s-3x3" -> "S big"
        "z-3x3" -> "Z big"
        "diag-3" -> "diag"
        "diag-3b" -> "diag b"
        else -> id
    }
}
