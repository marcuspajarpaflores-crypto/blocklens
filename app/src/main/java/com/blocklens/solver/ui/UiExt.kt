package com.blocklens.solver.ui

import android.view.View
import android.widget.LinearLayout

/** Adds [v] to a horizontal row, sharing the width by [weight]. */
fun LinearLayout.addWeighted(v: View, weight: Float) {
    addView(
        v,
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
    )
}
