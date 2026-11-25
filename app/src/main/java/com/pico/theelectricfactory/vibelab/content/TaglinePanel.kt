package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R

/**
 * The title's tagline, "Match. Merge. Make it shine.", on its glass plate (820 × 110 of the kit's pixels). It sits under the 3D title, over the start panel.
 * Content only: the look of every piece is in `PanelStyle.kt`.
 */
@Composable
internal fun TaglinePanel() {
    CandyCanvas(
        width = 820,
        height = 110,
        // Room for the plate's glow all round, and the sparkle over its right end.
        marginLeft = 30,
        marginTop = 40,
        marginRight = 60,
        marginBottom = 30,
    ) {
        CandyLayer(R.drawable.tagline_plate, x = -30, y = -30, width = 880, height = 170)
        CandyTagline(text = tr(R.string.tagline_lead), highlight = tr(R.string.tagline_highlight), y = 20.5f, width = 820)
        CandyLayer(R.drawable.fx_sparkle_gold, x = 748, y = -36, width = 84, height = 84)
    }
}
