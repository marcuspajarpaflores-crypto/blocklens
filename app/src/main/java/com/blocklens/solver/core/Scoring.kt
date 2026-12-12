package com.blocklens.solver.core

/**
 * The scoring model, in one place so it can be tuned without touching the search.
 *
 * Rules implemented (as specified):
 *  - A completed column and a completed row each score, and the blocks in it are deleted.
 *  - Clearing more rows/columns in a single move scores more (super-linear bonus).
 *  - Scoring at least once per 3-block cycle builds the combo. The combo is a multiplier
 *    on top of the normal score, starts at x1 and goes up by 1 for every scoring move.
 *  - The combo breaks (back to x1) when a whole 3-block cycle passes with no scoring move.
 */
object ScoringRules {

    /** Points for a single cleared line, before the multi-line bonus. */
    const val POINTS_PER_LINE = 10

    /** How many placements make one "3-block cycle". */
    const val CYCLE = 3

    /**
     * Base score for clearing [lines] lines at once.
     *
     * 1 -> 10, 2 -> 40, 3 -> 90, 4 -> 160, 5 -> 250, 6 -> 360, 7 -> 490, 8 -> 640
     *
     * The quadratic term is what makes "more lines in one move" worth much more than
     * the same lines spread over several moves.
     */
    fun baseFor(lines: Int): Long {
        if (lines <= 0) return 0L
        return (POINTS_PER_LINE * lines + POINTS_PER_LINE * lines * (lines - 1)).toLong()
    }

    /** Score actually added for a move that clears [lines] lines at [combo]. */
    fun gained(lines: Int, combo: Int): Long = baseFor(lines) * combo.coerceAtLeast(1)
}

/**
 * The combo state carried between moves.
 *
 * @param combo current multiplier (>= 1)
 * @param stale number of consecutive non-scoring placements since the last score
 */
data class ComboState(val combo: Int = 1, val stale: Int = 0) {

    /** Applies one move that cleared [lines] lines and returns the next state. */
    fun afterMove(lines: Int): ComboState {
        return if (lines > 0) {
            ComboState(combo + 1, 0)
        } else {
            val nextStale = stale + 1
            if (nextStale >= ScoringRules.CYCLE) ComboState(1, 0) else ComboState(combo, nextStale)
        }
    }

    /** True when the next non-scoring move would break the combo. */
    fun isOnTheEdge(): Boolean = stale >= ScoringRules.CYCLE - 1
}
