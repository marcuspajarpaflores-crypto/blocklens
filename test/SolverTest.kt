import com.blocklens.solver.core.*

fun check(name: String, cond: Boolean, detail: String = "") {
    if (cond) println("PASS  $name") else { println("FAIL  $name  $detail"); failures++ }
}
var failures = 0

fun main() {
    // ---- Board basics -------------------------------------------------------
    val b = Board.parse(
        """
        ........
        ........
        ........
        ........
        ........
        ........
        ........
        ........
        """
    )
    check("empty board", b.isEmptyBoard() && b.filledCount() == 0)

    // ---- Line clearing ------------------------------------------------------
    // Fill row 7 except column 0, then drop a dot at (7,0): one row clears.
    val almost = Board()
    for (c in 1 until 8) almost[7, c] = 1
    val dot = Pieces.shape("dot")!!
    val pls = Solver.placements(almost, dot, "dot")
    check("dot has 57 placements", pls.size == 57, "got ${pls.size}")
    val atCorner = pls.first { it.row == 7 && it.col == 0 }
    val (afterRow, linesRow) = Solver.apply(almost, atCorner)
    check("row clear detected", linesRow == 1, "lines=$linesRow")
    check("row cleared to empty", afterRow.isEmptyBoard())

    // Column clear
    val almostCol = Board()
    for (r in 0 until 7) almostCol[r, 3] = 1
    val p2 = Solver.placements(almostCol, dot, "dot").first { it.row == 7 && it.col == 3 }
    val (afterCol, linesCol) = Solver.apply(almostCol, p2)
    check("col clear detected", linesCol == 1, "lines=$linesCol")

    // Row + column in one move = 2 lines
    val cross = Board()
    for (c in 1 until 8) cross[7, c] = 1
    for (r in 0 until 7) cross[r, 0] = 1
    val p3 = Solver.placements(cross, dot, "dot").first { it.row == 7 && it.col == 0 }
    val (_, linesCross) = Solver.apply(cross, p3)
    check("row+col = 2 lines", linesCross == 2, "lines=$linesCross")

    // ---- Scoring curve ------------------------------------------------------
    check("1 line = 10", ScoringRules.baseFor(1) == 10L, "${ScoringRules.baseFor(1)}")
    check("2 lines = 40", ScoringRules.baseFor(2) == 40L, "${ScoringRules.baseFor(2)}")
    check("3 lines = 90", ScoringRules.baseFor(3) == 90L, "${ScoringRules.baseFor(3)}")
    check("4 lines = 160", ScoringRules.baseFor(4) == 160L, "${ScoringRules.baseFor(4)}")
    check("multi-line beats spread", ScoringRules.baseFor(2) > 2 * ScoringRules.baseFor(1))
    check("combo multiplies", ScoringRules.gained(2, 3) == 120L, "${ScoringRules.gained(2, 3)}")

    // ---- Combo lifecycle ----------------------------------------------------
    var cs = ComboState()
    check("combo starts x1", cs.combo == 1)
    cs = cs.afterMove(1)
    check("score -> x2", cs.combo == 2, "combo=${cs.combo}")
    cs = cs.afterMove(0)
    check("one miss keeps combo", cs.combo == 2 && cs.stale == 1, "$cs")
    cs = cs.afterMove(0)
    check("two misses keep combo", cs.combo == 2 && cs.stale == 2, "$cs")
    cs = cs.afterMove(0)
    check("three misses break combo", cs.combo == 1 && cs.stale == 0, "$cs")

    var cs2 = ComboState(combo = 5, stale = 2)
    cs2 = cs2.afterMove(2)
    check("score resets stale", cs2.combo == 6 && cs2.stale == 0, "$cs2")

    // ---- Shape rotations ----------------------------------------------------
    val l = Pieces.shape("trio-l")!!
    check("L has 4 rotations", l.rotations().size == 4, "${l.rotations().size}")
    val o = Pieces.shape("quad-o")!!
    check("O has 1 rotation", o.rotations().size == 1, "${o.rotations().size}")
    val i4 = Pieces.shape("quad-i")!!
    check("I4 has 2 rotations", i4.rotations().size == 2, "${i4.rotations().size}")
    val dotR = Pieces.shape("dot")!!
    check("dot has 1 rotation", dotR.rotations().size == 1)

    // ---- Placement counts ---------------------------------------------------
    val empty = Board()
    check("dot on empty = 64", Solver.placements(empty, dot, "dot").size == 64)
    check("O on empty = 49", Solver.placements(empty, o, "quad-o").size == 49,
        "${Solver.placements(empty, o, "quad-o").size}")
    check("I4 on empty = 80", Solver.placements(empty, i4, "quad-i").size == 80,
        "${Solver.placements(empty, i4, "quad-i").size}")

    // ---- Solver picks the scoring move --------------------------------------
    // Board where a vertical I4 at column 0 completes column 0 (rows 4..7 filled).
    val setup = Board()
    for (r in 0 until 4) setup[r, 0] = 1
    val sol = Solver.solve(setup, listOf(i4), listOf("quad-i"), ComboState())
    check("solver finds a move", !sol.isEmpty)
    check("solver scores the column", sol.totalScore == 10L, "score=${sol.totalScore}")
    check("solver cleared 1 line", sol.linesCleared == 1, "lines=${sol.linesCleared}")
    check("solver move is vertical col 0",
        sol.moves[0].placement.cells.all { it[1] == 0 }, "${sol.moves[0].placement.cells.map { it.toList() }}")

    // ---- Solver prefers 2 lines over 1 --------------------------------------
    // Row 7 filled except col 0; column 0 filled except row 7. A dot at (7,0) = 2 lines.
    val cross2 = Board()
    for (c in 1 until 8) cross2[7, c] = 1
    for (r in 0 until 7) cross2[r, 0] = 1
    val sol2 = Solver.solve(cross2, listOf(dot), listOf("dot"), ComboState())
    check("solver takes the double", sol2.linesCleared == 2, "lines=${sol2.linesCleared}")
    check("solver double scores 40", sol2.totalScore == 40L, "score=${sol2.totalScore}")

    // ---- Multi-piece: 3 pieces, all placed ----------------------------------
    val tray = listOf(dot, dot, dot)
    val sol3 = Solver.solve(empty, tray, listOf("dot", "dot", "dot"), ComboState(), beamWidth = 24)
    check("3 pieces -> 3 moves", sol3.moves.size == 3, "moves=${sol3.moves.size}")
    check("3 pieces use distinct slots",
        sol3.moves.map { it.pieceIndex }.toSet().size == 3, "${sol3.moves.map { it.pieceIndex }}")
    check("3 pieces fill 3 cells", sol3.finalBoard.filledCount() == 3,
        "${sol3.finalBoard.filledCount()}")

    // ---- Multi-piece: prefers the ordering that scores ----------------------
    // Two dots: one completes a row, the other completes a column, but only if
    // placed in the right order (they share the corner cell).
    val tricky = Board()
    for (c in 1 until 8) tricky[7, c] = 1   // row 7 needs (7,0)
    for (r in 0 until 7) tricky[r, 0] = 1   // col 0 needs (7,0)
    val sol4 = Solver.solve(tricky, listOf(dot, dot), listOf("dot", "dot"), ComboState(), beamWidth = 32)
    check("tricky: 2 moves", sol4.moves.size == 2, "${sol4.moves.size}")
    check("tricky: first move scores 2 lines", sol4.linesCleared >= 2, "lines=${sol4.linesCleared}")

    // ---- Combo affects the reported score -----------------------------------
    val sol5 = Solver.solve(cross2, listOf(dot), listOf("dot"), ComboState(combo = 4))
    check("combo x4 applied", sol5.totalScore == 160L, "score=${sol5.totalScore}")

    // ---- No legal placement -------------------------------------------------
    val full = Board()
    for (i in 0 until 64) full.cells[i] = 1
    val sol6 = Solver.solve(full, listOf(o), listOf("quad-o"), ComboState())
    check("full board -> no move", sol6.isEmpty)

    // ---- Performance: 3 big pieces on a busy board --------------------------
    val busy = Board()
    var seed = 12345L
    for (i in 0 until 64) {
        seed = seed * 6364136223846793005L + 1442695040888963407L
        if ((seed ushr 33) % 100 < 45) busy.cells[i] = 1
    }
    val big = listOf(Pieces.shape("block-3x3")!!, Pieces.shape("penta-plus")!!, Pieces.shape("quad-l")!!)
    val t0 = System.nanoTime()
    val sol7 = Solver.solve(busy, big, listOf("block-3x3", "penta-plus", "quad-l"), ComboState(), beamWidth = 40)
    val ms = (System.nanoTime() - t0) / 1_000_000
    check("busy board solved", sol7.moves.isNotEmpty(), "moves=${sol7.moves.size}")
    check("busy board under 1500ms", ms < 1500, "${ms}ms")
    println("      (3-piece search took ${ms}ms)")

    // ---- Heuristic sanity ---------------------------------------------------
    val nearLine = Board()
    for (c in 0 until 7) nearLine[0, c] = 1
    check("heuristic likes near-complete line", Solver.heuristic(nearLine) > Solver.heuristic(Board()))

    println()
    if (failures == 0) println("ALL TESTS PASSED") else println("$failures TEST(S) FAILED")
}
