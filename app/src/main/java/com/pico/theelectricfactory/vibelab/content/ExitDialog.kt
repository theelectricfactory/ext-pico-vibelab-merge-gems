package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R

/**
 * The question before leaving: EXIT GAME?, what leaving means, and EXIT or CANCEL. EXIT closes the app; the run
 * in progress is lost, as it is whenever the app closes.
 *
 * Built on the game-over panel's artwork, in the kit's own pixels (1000 × 1020 of them): the power symbol in
 * the crest, the title, the message in the score's card, and the two buttons stacked, CANCEL overlapping the
 * bottom bezel as the kit's buttons do. Content only: the look of every piece is in `PanelStyle.kt`.
 */
@Composable
internal fun ExitDialog(onExit: () -> Unit, onCancel: () -> Unit) {
    CandyCanvas(width = 1000, height = 1020, marginLeft = 80, marginTop = 100, marginRight = 80, marginBottom = 110) {
        CandyLayer(R.drawable.gameover_extrusion, x = -80, y = CANDY_EXTRUSION_Y, width = 1160, height = 1180)
        CandyLayer(R.drawable.gameover_bg, x = -10, y = -10, width = 1020, height = 1040)
        CandyLayer(R.drawable.gameover_bezel, x = 21, y = 21, width = 958, height = 978)
        CandyLayer(R.drawable.start_sheen, x = 78, y = 8, width = 844, height = 313.6f)
        CandyLayer(R.drawable.start_specular, x = 42.6f, y = 52.4f, width = 180, height = 36, rotation = 8f)
        CandyLayer(R.drawable.hud_specular_dot, x = 236, y = 44, width = 18, height = 18)

        // The crest: the power symbol in the round mount.
        CandyLayer(R.drawable.start_setting, x = 395, y = -90, width = 210, height = 210)
        CandyLayer(R.drawable.start_setting_inner, x = 432, y = -63, width = 136, height = 136)
        CandyIcon(CandyIconKind.POWER, x = 452, y = -46, size = 96)

        CandyTitle(tr(R.string.exit_title), x = 0, y = 118, size = 100, spacing = 6f, lip = 10, outline = 7, width = 1000, maxWidth = 820)
        CandyDivider(x = 220, y = 258, width = 560)
        CandyLayer(R.drawable.start_divider_diamond, x = 488, y = 248, width = 24, height = 24)

        // The message, centred in the card however many lines it takes.
        CandyLayer(R.drawable.gameover_score_bg, x = 120, y = 304, width = 760, height = 272)
        CandyBody(tr(R.string.exit_message), x = 160, y = 304, width = 680, height = 272, centered = true, size = 54)

        CandyButton(
            label = tr(R.string.exit_confirm),
            onClick = onExit,
            x = 220,
            y = 620,
            edge = R.drawable.menu_edge,
            face = R.drawable.menu_face,
            shine = R.drawable.btn_facet_shine,
            labelLip = CANDY_MENU_LIP,
        )
        CandyButton(
            label = tr(R.string.exit_cancel),
            onClick = onCancel,
            x = 220,
            y = 880,
            edge = R.drawable.btn_edge,
            face = R.drawable.btn_face,
            shine = R.drawable.btn_facet_shine,
            labelLip = CANDY_START_LIP,
        )
    }
}
