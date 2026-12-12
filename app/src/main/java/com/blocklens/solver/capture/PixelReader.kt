package com.blocklens.solver.capture

import android.graphics.Bitmap
import com.blocklens.solver.core.Board
import com.blocklens.solver.core.SIZE
import kotlin.math.abs

/**
 * Turns a screenshot into an 8x8 board.
 *
 * For every cell we average a small patch at its centre (the middle 50% of the cell,
 * which avoids rounded corners and the gaps between blocks). We then split the 64
 * samples into two colour clusters:
 *
 *   - the cluster closest to the colour just OUTSIDE the grid is "empty"
 *     (the board's own background),
 *   - the other cluster is "filled".
 *
 * If the outside sample is unusable we fall back to "the bigger cluster is empty",
 * which is right for the early and middle game. Either way the user can correct the
 * result by tapping cells in the app, so a mis-read is never fatal.
 */
object PixelReader {

    /** Result of a read, including the raw samples so the UI can show what it saw. */
    data class ReadResult(
        val board: Board,
        val emptyColour: Int,
        val filledColour: Int,
        val confidence: Float
    )

    fun read(bitmap: Bitmap, geo: GridGeometry, threshold: Int = 40): ReadResult {
        val samples = IntArray(SIZE * SIZE)
        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) {
                samples[r * SIZE + c] = patchColour(bitmap, geo, r, c)
            }
        }
        return classify(samples, outsideColour(bitmap, geo), threshold)
    }

    /**
     * Pure classification step: 64 cell colours + the board background colour in,
     * a board out. Kept free of Android types so it can be unit-tested on a desktop JVM.
     */
    fun classify(samples: IntArray, outside: Int?, threshold: Int = 40): ReadResult {
        require(samples.size == SIZE * SIZE)

        // Two-cluster split on the samples.
        val (ca, cb) = kMeans2(samples)
        val na = samples.count { dist(it, ca) <= dist(it, cb) }
        val nb = samples.size - na

        val empty: Int
        val filled: Int
        if (outside != null) {
            empty = if (dist(outside, ca) <= dist(outside, cb)) ca else cb
            filled = if (empty == ca) cb else ca
        } else {
            empty = if (na >= nb) ca else cb
            filled = if (empty == ca) cb else ca
        }

        // If the two clusters are too close together the board has no visible contrast:
        // either it is completely empty or completely full. The background colour
        // outside the grid tells us which.
        val separable = dist(empty, filled) > threshold
        if (!separable) {
            val uniform = samples[0]
            val isFull = outside != null && dist(uniform, outside) > threshold
            val b = Board()
            if (isFull) for (i in b.cells.indices) b.cells[i] = 1
            return ReadResult(b, if (isFull) outside!! else uniform, uniform, 1f)
        }

        val board = Board()
        var confident = 0
        for (i in samples.indices) {
            val s = samples[i]
            val dEmpty = dist(s, empty)
            val dFilled = dist(s, filled)
            val isFilled = separable && dFilled < dEmpty
            if (isFilled) board.cells[i] = 1
            // A sample that sits clearly in one cluster is a confident read.
            if (abs(dEmpty - dFilled) > threshold) confident++
        }

        return ReadResult(board, empty, filled, confident / 64f)
    }

    /** Average colour of the middle 50% of a cell. */
    private fun patchColour(bitmap: Bitmap, geo: GridGeometry, row: Int, col: Int): Int {
        val rect = geo.cellRect(row, col)
        val insetX = (rect.width() * 0.25f).toInt().coerceAtLeast(1)
        val insetY = (rect.height() * 0.25f).toInt().coerceAtLeast(1)
        val x0 = (rect.left + insetX).coerceIn(0, bitmap.width - 1)
        val x1 = (rect.right - insetX).coerceIn(x0 + 1, bitmap.width)
        val y0 = (rect.top + insetY).coerceIn(0, bitmap.height - 1)
        val y1 = (rect.bottom - insetY).coerceIn(y0 + 1, bitmap.height)

        var rs = 0L
        var gs = 0L
        var bs = 0L
        var n = 0
        val stepX = ((x1 - x0) / 4).coerceAtLeast(1)
        val stepY = ((y1 - y0) / 4).coerceAtLeast(1)
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                val p = bitmap.getPixel(x, y)
                rs += (p shr 16) and 0xFF
                gs += (p shr 8) and 0xFF
                bs += p and 0xFF
                n++
                x += stepX
            }
            y += stepY
        }
        if (n == 0) return 0
        return ((rs / n).toInt() shl 16) or ((gs / n).toInt() shl 8) or (bs / n).toInt()
    }

    /** Colour a few pixels outside the grid's top-left corner, or null if off-screen. */
    private fun outsideColour(bitmap: Bitmap, geo: GridGeometry): Int? {
        val pad = (geo.cell * 0.5f).toInt().coerceAtLeast(3)
        val candidates = listOf(
            geo.left - pad to geo.top - pad,
            geo.left + geo.size + pad to geo.top - pad,
            geo.left - pad to geo.top + geo.size + pad,
            geo.left + geo.size + pad to geo.top + geo.size + pad
        )
        for ((x, y) in candidates) {
            if (x in 0 until bitmap.width && y in 0 until bitmap.height) {
                return bitmap.getPixel(x, y)
            }
        }
        return null
    }

    /** One pass of 2-means, seeded on the darkest and lightest samples. */
    private fun kMeans2(samples: IntArray): Pair<Int, Int> {
        var minI = 0
        var maxI = 0
        var minL = Int.MAX_VALUE
        var maxL = Int.MIN_VALUE
        for (i in samples.indices) {
            val l = lum(samples[i])
            if (l < minL) { minL = l; minI = i }
            if (l > maxL) { maxL = l; maxI = i }
        }
        var ca = samples[minI]
        var cb = samples[maxI]
        if (ca == cb) {
            // Uniform board: everything is empty.
            return ca to cb
        }
        repeat(8) {
            var ar = 0L; var ag = 0L; var ab = 0L; var an = 0
            var br = 0L; var bg = 0L; var bb = 0L; var bn = 0
            for (s in samples) {
                if (dist(s, ca) <= dist(s, cb)) {
                    ar += (s shr 16) and 0xFF; ag += (s shr 8) and 0xFF; ab += s and 0xFF; an++
                } else {
                    br += (s shr 16) and 0xFF; bg += (s shr 8) and 0xFF; bb += s and 0xFF; bn++
                }
            }
            if (an > 0) ca = (((ar / an).toInt()) shl 16) or (((ag / an).toInt()) shl 8) or ((ab / an).toInt())
            if (bn > 0) cb = (((br / bn).toInt()) shl 16) or (((bg / bn).toInt()) shl 8) or ((bb / bn).toInt())
        }
        return ca to cb
    }

    private fun lum(c: Int): Int {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    /** Chebyshev-ish RGB distance, 0..~441. */
    fun dist(a: Int, b: Int): Int {
        val dr = abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
        val dg = abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
        val db = abs((a and 0xFF) - (b and 0xFF))
        return maxOf(dr, dg, db)
    }
}
