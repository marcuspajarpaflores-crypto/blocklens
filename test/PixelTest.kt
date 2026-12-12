import com.blocklens.solver.capture.PixelReader
import com.blocklens.solver.core.Board
import com.blocklens.solver.core.SIZE

var fails = 0
fun ck(name: String, cond: Boolean, d: String = "") {
    if (cond) println("PASS  $name") else { println("FAIL  $name  $d"); fails++ }
}

fun rgb(r: Int, g: Int, b: Int) = (r shl 16) or (g shl 8) or b

fun main() {
    val emptyCol = rgb(24, 28, 40)     // dark board background
    val blockCol = rgb(220, 90, 90)    // red block

    // ---- empty board --------------------------------------------------------
    val allEmpty = IntArray(64) { emptyCol }
    val r1 = PixelReader.classify(allEmpty, emptyCol, 40)
    ck("empty board reads empty", r1.board.filledCount() == 0, "${r1.board.filledCount()}")

    // ---- a known pattern ----------------------------------------------------
    val pattern = Board.parse(
        """
        ##......
        ##......
        ........
        ........
        ........
        ........
        ........
        ....####
        """
    )
    val samples = IntArray(64) { i -> if (pattern.cells[i] != 0) blockCol else emptyCol }
    val r2 = PixelReader.classify(samples, emptyCol, 40)
    ck("pattern read exactly", r2.board.sameAs(pattern), "\n${r2.board.toAscii()}")
    ck("pattern confidence high", r2.confidence > 0.9f, "${r2.confidence}")

    // ---- noisy blocks (anti-aliasing / gradients) ---------------------------
    var seed = 7L
    fun jitter(base: Int, amount: Int): Int {
        seed = seed * 6364136223846793005L + 1442695040888963407L
        val d = (((seed ushr 33) % (amount * 2 + 1)) - amount).toInt()
        val r = (((base shr 16) and 0xFF) + d).coerceIn(0, 255)
        val g = (((base shr 8) and 0xFF) + d).coerceIn(0, 255)
        val b = ((base and 0xFF) + d).coerceIn(0, 255)
        return rgb(r, g, b)
    }
    val noisy = IntArray(64) { i ->
        if (pattern.cells[i] != 0) jitter(blockCol, 18) else jitter(emptyCol, 10)
    }
    val r3 = PixelReader.classify(noisy, emptyCol, 40)
    ck("noisy read still exact", r3.board.sameAs(pattern), "\n${r3.board.toAscii()}")

    // ---- multi-colour blocks (game uses several block colours) --------------
    val colours = intArrayOf(
        rgb(220, 90, 90), rgb(90, 200, 120), rgb(90, 140, 230),
        rgb(240, 200, 80), rgb(180, 100, 220)
    )
    val multi = IntArray(64) { i ->
        if (pattern.cells[i] != 0) colours[i % colours.size] else emptyCol
    }
    val r4 = PixelReader.classify(multi, emptyCol, 40)
    ck("multi-colour read exact", r4.board.sameAs(pattern), "\n${r4.board.toAscii()}")

    // ---- light theme board --------------------------------------------------
    val lightEmpty = rgb(245, 245, 250)
    val lightBlock = rgb(60, 60, 80)
    val lightSamples = IntArray(64) { i -> if (pattern.cells[i] != 0) lightBlock else lightEmpty }
    val r5 = PixelReader.classify(lightSamples, lightEmpty, 40)
    ck("light theme read exact", r5.board.sameAs(pattern), "\n${r5.board.toAscii()}")

    // ---- no outside sample: majority-cluster fallback -----------------------
    val r6 = PixelReader.classify(samples, null, 40)
    ck("no outside colour still works", r6.board.sameAs(pattern), "\n${r6.board.toAscii()}")

    // ---- full board ---------------------------------------------------------
    val full = IntArray(64) { blockCol }
    val r7 = PixelReader.classify(full, emptyCol, 40)
    ck("full board reads full", r7.board.filledCount() == 64, "${r7.board.filledCount()}")

    // ---- one cell only ------------------------------------------------------
    val one = IntArray(64) { emptyCol }
    one[3 * SIZE + 5] = blockCol
    val r8 = PixelReader.classify(one, emptyCol, 40)
    ck("single cell read", r8.board.filledCount() == 1 && r8.board[3, 5] != 0,
        "\n${r8.board.toAscii()}")

    println()
    if (fails == 0) println("ALL PIXEL TESTS PASSED") else println("$fails PIXEL TEST(S) FAILED")
}
