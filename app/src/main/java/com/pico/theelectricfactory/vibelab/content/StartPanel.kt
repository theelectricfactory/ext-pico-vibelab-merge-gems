package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.theme.NunitoFontFamily

/**
 * The start screen's panel: HOW TO PLAY in three steps, and START.
 *
 * Laid out in the design kit's own pixels (1000 × 1120 of them).
 * The diamond crest sits above the top edge and the START button overlaps the bottom bezel, as designed.
 * Content only: the look of every piece is in `PanelStyle.kt`.
 */
@Composable
internal fun StartPanel(onStart: () -> Unit) {
    CandyCanvas(
        width = 1000,
        height = 1120,
        // Room for the crest above, and the extrusion, glow and button that spill past the edges.
        marginLeft = 80,
        marginTop = 100,
        marginRight = 80,
        marginBottom = 110,
    ) {
        // The panel itself, back to front.
        CandyLayer(R.drawable.start_extrusion, x = -80, y = CANDY_EXTRUSION_Y, width = 1160, height = 1280)
        CandyLayer(R.drawable.start_bg, x = -10, y = -10, width = 1020, height = 1140)
        CandyLayer(R.drawable.start_bezel, x = 21, y = 21, width = 958, height = 1078)
        CandyLayer(R.drawable.start_sheen, x = 78, y = 8, width = 844, height = 313.6f)
        CandyLayer(R.drawable.start_specular, x = 42.6f, y = 52.4f, width = 180, height = 36, rotation = 8f)
        CandyLayer(R.drawable.hud_specular_dot, x = 236, y = 44, width = 18, height = 18)

        // The crest: a diamond, the top of the ladder, set in a round mount over the top edge.
        CandyLayer(R.drawable.start_setting, x = 395, y = -90, width = 210, height = 210)
        CandyLayer(R.drawable.start_setting_inner, x = 432, y = -63, width = 136, height = 136)
        CandyLayer(R.drawable.gem_diamond, x = 429.4f, y = -64, width = 141.4f, height = 136.5f)

        CandyTitle(tr(R.string.how_to_play), x = 0, y = 120, width = 1000, maxWidth = 760)
        CandyDivider(x = 220, y = 226, width = 560)
        CandyLayer(R.drawable.start_divider_diamond, x = 488, y = 216, width = 24, height = 24)

        StartStep(
            y = 286,
            badge = R.drawable.badge_pink,
            number = "1",
            numberX = 43.5f,
            lip = CANDY_BADGE_PINK_LIP,
            text = tr(R.string.step_throw),
        ) {
            // A citrine on its way up a dotted arc.
            CandyLayer(R.drawable.start_arc, x = 13.1f, y = 54, width = 167.6f, height = 75.9f)
            CandyLayer(R.drawable.gem_citrine, x = -1.4f, y = 91.8f, width = 98.9f, height = 95.6f)
            CandyLayer(R.drawable.fx_sparkle_white, x = 162, y = 32, width = 56, height = 56)
        }

        StartStep(
            y = 512,
            badge = R.drawable.badge_blue,
            number = "2",
            numberX = 37.5f,
            lip = CANDY_BADGE_BLUE_LIP,
            text = tr(R.string.step_merge),
        ) {
            // Sapphire + sapphire → emerald.
            CandyLayer(R.drawable.gem_sapphire, x = -5.5f, y = 62.9f, width = 73, height = 70.6f)
            CandyGlyph("+", x = 60, y = 74, color = CANDY_LABEL_COLOR)
            CandyLayer(R.drawable.gem_sapphire, x = 78.5f, y = 62.9f, width = 73, height = 70.6f)
            // The design draws the arrow in Nunito Black, the plus in Fredoka.
            CandyGlyph("→", x = 146, y = 70, color = CANDY_PINK, font = NunitoFontFamily)
            CandyLayer(R.drawable.gem_emerald, x = 169.1f, y = 54.1f, width = 91.8f, height = 88.8f)
        }

        StartStep(
            y = 738,
            badge = R.drawable.badge_orange,
            number = "3",
            numberX = 37.5f,
            lip = CANDY_BADGE_ORANGE_LIP,
            text = tr(R.string.step_score),
        ) {
            // A flame and two sparkles.
            CandyLayer(R.drawable.fx_flame, x = 29.9f, y = 35.1f, width = 125.7f, height = 150.9f)
            CandyLayer(R.drawable.fx_sparkle_gold, x = 107.2f, y = 31.2f, width = 89.6f, height = 89.6f)
            CandyLayer(R.drawable.fx_sparkle_pink, x = 142, y = 106, width = 56, height = 56)
        }

        CandyButton(
            label = tr(R.string.start),
            onClick = onStart,
            x = 220,
            y = 1000,
            edge = R.drawable.btn_edge,
            face = R.drawable.btn_face,
            shine = R.drawable.btn_facet_shine,
            labelLip = CANDY_START_LIP,
        )
    }
}

/**
 * One numbered step: a card 860 × 200 design pixels at [y] on the panel, with a gem-cut badge carrying
 * [number], the [text] centred down it, and an [illustration] in the right-hand 220 pixels.
 */
@Composable
private fun StartStep(
    y: Number,
    @DrawableRes badge: Int,
    number: String,
    numberX: Number,
    lip: Color,
    text: String,
    illustration: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = Modifier.offset(70.designDp, y.designDp).size(860.designDp, 200.designDp)) {
        CandyLayer(R.drawable.start_row_bg, x = 0, y = 0, width = 860, height = 202)
        CandyLayer(badge, x = 10, y = 22, width = 156, height = 156)
        CandyLayer(R.drawable.badge_facet, x = 64, y = 50, width = 48, height = 34)
        CandyBadgeNumber(number, x = 32f + numberX.toFloat(), y = 59.5f, lip = lip)
        // Centred down the card, however many lines the language takes.
        CandyBody(text, x = 172, y = 0, width = 430, height = 200)
        Box(modifier = Modifier.offset(624.designDp, 0.designDp).size(220.designDp, 200.designDp), content = illustration)
    }
}
