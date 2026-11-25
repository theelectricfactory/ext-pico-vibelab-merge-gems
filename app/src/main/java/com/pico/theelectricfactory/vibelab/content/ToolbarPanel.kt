package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R

/**
 * The round buttons that are always there, under whichever panel is showing: the gear opens the settings, the
 * power symbol asks before closing the app, and after a wider gap the two arrows move the whole game down or up, for
 * playing seated. Mounts of 210 design pixels; an arrow at the end of the game's range fades and does nothing.
 * Content only: the look of every piece is in `PanelStyle.kt`.
 */
@Composable
internal fun ToolbarPanel(
    onSettings: () -> Unit,
    onExit: () -> Unit,
    onRaise: () -> Unit,
    onLower: () -> Unit,
    canRaise: Boolean,
    canLower: Boolean,
) {
    CandyCanvas(width = 1040, height = 210, marginLeft = 10, marginTop = 10, marginRight = 10, marginBottom = 20) {
        CandyRoundButton(CandyIconKind.LOWER, contentDescription = tr(R.string.lower_game), onClick = onLower, x = 0, y = 0, enabled = canLower)
        CandyRoundButton(CandyIconKind.GEAR, contentDescription = tr(R.string.open_settings), onClick = onSettings, x = 285, y = 0)
        CandyRoundButton(CandyIconKind.POWER, contentDescription = tr(R.string.open_exit), onClick = onExit, x = 545, y = 0)
        CandyRoundButton(CandyIconKind.RAISE, contentDescription = tr(R.string.raise_game), onClick = onRaise, x = 830, y = 0, enabled = canRaise)
    }
}
