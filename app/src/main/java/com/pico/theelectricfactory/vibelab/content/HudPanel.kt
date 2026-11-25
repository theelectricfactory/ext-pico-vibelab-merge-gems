package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R
import java.util.Locale

/**
 * The in-play HUD: the score, centred under its caption.
 *
 * Laid out in the design kit's own pixels (the panel is 484 × 240 of them). There is no timer, because the game has
 * none; going back to the menu is the [MenuButtonPanel] under it. Content only: the look of every piece is in
 * `PanelStyle.kt`.
 */
@Composable
internal fun HudPanel(score: Int) {
    CandyCanvas(
        width = HUD_WIDTH,
        height = HUD_HEIGHT,
        // Room for the extrusion and glow that spill past the panel's edge.
        marginLeft = 90,
        marginTop = 70,
        marginRight = 90,
        marginBottom = 100,
    ) {
        // The artwork, back to front.
        CandyLayer(R.drawable.hud2_extrusion, x = -80, y = CANDY_EXTRUSION_Y, width = 644, height = 400)
        CandyLayer(R.drawable.hud2_bg, x = -10, y = -10, width = 504, height = 260)
        CandyLayer(R.drawable.hud2_bezel, x = 12, y = 21, width = 460, height = 198)
        CandyLayer(R.drawable.hud2_sheen, x = 144, y = 8, width = 290, height = 67)
        CandyLayer(R.drawable.hud_specular, x = 42, y = 55, width = 220, height = 36, rotation = 8f)
        CandyLayer(R.drawable.hud_specular_dot, x = 276, y = 44, width = 18, height = 18)

        CandyCaption(tr(R.string.score), x = 0, y = 40, size = 37, spacing = 4.44f, width = HUD_WIDTH, maxWidth = 400)
        CandyScore(formatted(score), x = 0, y = 81, width = HUD_WIDTH)
    }
}

/**
 * BACK TO MENU, under the HUD: the kit's gem-cut button in the restart icon's orange, ending the run and going
 * back to the start screen.
 */
@Composable
internal fun MenuButtonPanel(onBackToMenu: () -> Unit) {
    CandyCanvas(width = 560, height = 184, marginLeft = 10, marginTop = 10, marginRight = 10, marginBottom = 30) {
        CandyButton(
            label = tr(R.string.back_to_menu),
            onClick = onBackToMenu,
            x = 0,
            y = 0,
            edge = R.drawable.menu_edge,
            face = R.drawable.menu_face,
            shine = R.drawable.btn_facet_shine,
            labelLip = CANDY_MENU_LIP,
            // The kit's label size: the button shrinks a label to fit, so BACK TO MENU comes out smaller, and a
            // shorter one, such as the Chinese, keeps it.
        )
    }
}

/** 14820 as "14,820", whatever the device's language. */
private fun formatted(value: Int): String = String.format(Locale.US, "%,d", value)

private const val HUD_WIDTH = 484
private const val HUD_HEIGHT = 240
