package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.GemTier
import java.util.Locale

/**
 * The end of a run: GAME OVER, the run's score, the best score, the best gem reached, and REPLAY.
 *
 * Laid out in the design kit's own pixels (1000 × 1020 of them), in two variants: the plain one has a ruby in the crest; a new record puts a diamond there, adds the tilted
 * NEW RECORD! tag over the score and scatters three sparkles, and nudges the score down to make room.
 * Content only: the look of every piece is in `PanelStyle.kt`.
 */
@Composable
internal fun GameOverPanel(
    score: Int,
    bestScore: Int,
    topGem: GemTier,
    isNewRecord: Boolean,
    onReplay: () -> Unit,
) {
    CandyCanvas(
        width = 1000,
        height = 1020,
        // Room for the crest above, and the extrusion, glow and button that spill past the edges.
        marginLeft = 80,
        marginTop = 100,
        marginRight = 80,
        marginBottom = 110,
    ) {
        // The panel itself, back to front.
        CandyLayer(R.drawable.gameover_extrusion, x = -80, y = CANDY_EXTRUSION_Y, width = 1160, height = 1180)
        CandyLayer(R.drawable.gameover_bg, x = -10, y = -10, width = 1020, height = 1040)
        CandyLayer(R.drawable.gameover_bezel, x = 21, y = 21, width = 958, height = 978)
        CandyLayer(R.drawable.start_sheen, x = 78, y = 8, width = 844, height = 313.6f)
        CandyLayer(R.drawable.start_specular, x = 42.6f, y = 52.4f, width = 180, height = 36, rotation = 8f)
        CandyLayer(R.drawable.hud_specular_dot, x = 236, y = 44, width = 18, height = 18)

        // The crest.
        CandyLayer(R.drawable.start_setting, x = 395, y = -90, width = 210, height = 210)
        CandyLayer(R.drawable.start_setting_inner, x = 432, y = -63, width = 136, height = 136)
        CandyGem(if (isNewRecord) GemTier.DIAMOND else GemTier.RUBY, x = 440, y = -58, size = 120)

        CandyTitle(tr(R.string.game_over), x = 0, y = 118, size = 110, spacing = 6.6f, lip = 11, outline = 8, width = 1000, maxWidth = 820)
        CandyDivider(x = 220, y = 268, width = 560)
        CandyLayer(R.drawable.start_divider_diamond, x = 488, y = 258, width = 24, height = 24)

        // The run's score, centred in its card.
        Card(x = 120, y = 322, width = 760, height = 270) {
            CandyLayer(R.drawable.gameover_score_bg, x = 0, y = 0, width = 760, height = 272)
            CandyCaption(tr(R.string.your_score), x = 0, y = if (isNewRecord) 66 else 40, size = 30, spacing = 3.6f, width = 760, maxWidth = 640)
            CandyInkNumber(formatted(score), x = 0, y = if (isNewRecord) 96 else 76, size = 130, width = 760)
        }

        // The best score ever, and the best gem this run reached.
        Card(x = 120, y = 622, width = 760, height = 170) {
            CandyLayer(R.drawable.gameover_best_bg, x = 0, y = 0, width = 760, height = 172)
            CandyGem(GemTier.CITRINE, x = 50, y = 45, size = 80)
            CandyCaption(tr(R.string.best_score), x = 160, y = 40, size = 30, spacing = 3.6f, maxWidth = 260)
            CandyScore(formatted(bestScore), x = 160, y = 70, size = 72)
            CandyTopGemChip(topGem, rightX = 712, y = 44)
        }

        if (isNewRecord) {
            CandyNewRecordTag(x = 306.6f, y = 293.2f)
            CandyLayer(R.drawable.fx_sparkle_gold, x = 702, y = 212, width = 126, height = 126)
            CandyLayer(R.drawable.fx_sparkle_white, x = 100, y = 290, width = 70, height = 70)
            CandyLayer(R.drawable.fx_sparkle_pink, x = 58, y = 588, width = 84, height = 84)
        }

        CandyButton(
            label = tr(R.string.replay),
            onClick = onReplay,
            x = 220,
            y = 900,
            edge = R.drawable.replay_edge,
            face = R.drawable.replay_face,
            shine = R.drawable.btn_facet_shine,
            labelLip = CANDY_REPLAY_LIP,
        )
    }
}

/** A card on the panel, [width] × [height] design pixels at ([x], [y]); its [content] is placed inside it. */
@Composable
private fun Card(x: Number, y: Number, width: Number, height: Number, content: @Composable BoxScope.() -> Unit) {
    Box(modifier = Modifier.offset(x.designDp, y.designDp).size(width.designDp, height.designDp), content = content)
}

/** 14820 as "14,820", whatever the device's language. */
private fun formatted(value: Int): String = String.format(Locale.US, "%,d", value)
