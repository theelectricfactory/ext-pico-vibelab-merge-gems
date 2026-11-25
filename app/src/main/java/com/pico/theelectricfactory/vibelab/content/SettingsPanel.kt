package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.settings.AppLanguage
import com.pico.theelectricfactory.vibelab.theme.FredokaFontFamily
import com.pico.theelectricfactory.vibelab.theme.NotoSansScFontFamily

/**
 * The settings: the language, the sound effects, the music and the gradient sky, each on its own row, and DONE.
 * Every change applies at once and is kept; DONE only closes the panel.
 *
 * Built like the start panel, in the kit's own pixels (1000 × 1120 of them) and on the same artwork: a crest
 * with the gear over the top edge, the title, four rows a little shorter than the start panel's three, and the
 * button overlapping the bottom bezel. Content only: the look of every piece is in `PanelStyle.kt`.
 */
@Composable
internal fun SettingsPanel(
    language: AppLanguage,
    soundsOn: Boolean,
    musicOn: Boolean,
    skyOn: Boolean,
    onLanguage: (AppLanguage) -> Unit,
    onSounds: (Boolean) -> Unit,
    onMusic: (Boolean) -> Unit,
    onSky: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    CandyCanvas(width = 1000, height = 1120, marginLeft = 80, marginTop = 100, marginRight = 80, marginBottom = 110) {
        CandyLayer(R.drawable.start_extrusion, x = -80, y = CANDY_EXTRUSION_Y, width = 1160, height = 1280)
        CandyLayer(R.drawable.start_bg, x = -10, y = -10, width = 1020, height = 1140)
        CandyLayer(R.drawable.start_bezel, x = 21, y = 21, width = 958, height = 1078)
        CandyLayer(R.drawable.start_sheen, x = 78, y = 8, width = 844, height = 313.6f)
        CandyLayer(R.drawable.start_specular, x = 42.6f, y = 52.4f, width = 180, height = 36, rotation = 8f)
        CandyLayer(R.drawable.hud_specular_dot, x = 236, y = 44, width = 18, height = 18)

        // The crest: the gear in the round mount.
        CandyLayer(R.drawable.start_setting, x = 395, y = -90, width = 210, height = 210)
        CandyLayer(R.drawable.start_setting_inner, x = 432, y = -63, width = 136, height = 136)
        CandyIcon(CandyIconKind.GEAR, x = 452, y = -46, size = 96)

        CandyTitle(tr(R.string.settings), x = 0, y = 120, width = 1000, maxWidth = 760)
        CandyDivider(x = 220, y = 226, width = 560)
        CandyLayer(R.drawable.start_divider_diamond, x = 488, y = 216, width = 24, height = 24)

        // The language: each named in its own language, so it can be found whichever is showing.
        SettingRow(y = rowY(0), badge = R.drawable.badge_pink, label = tr(R.string.language), labelRoom = 320) {
            CandyBadgeGlyph("文", x = 0, y = 25, width = BADGE, lip = CANDY_BADGE_PINK_LIP, size = 51)
        }
        CandySegments(
            options =
                listOf(
                    CandySegment("English", FredokaFontFamily, FontWeight.Bold),
                    CandySegment("中文", NotoSansScFontFamily, FontWeight.Black),
                ),
            selected = AppLanguage.entries.indexOf(language),
            onSelect = { onLanguage(AppLanguage.entries[it]) },
            x = 70 + 520,
            y = rowY(0) + CONTROL_Y,
            segmentWidth = 160,
        )

        // The sounds, the music and the sky: the whole row is the switch.
        CandyPressableRow(onClick = { onSounds(!soundsOn) }, x = 70, y = rowY(1), width = 860, height = ROW) {
            SettingRow(y = 0, x = 0, badge = R.drawable.badge_blue, label = tr(R.string.sounds), labelRoom = 400) {
                CandyIcon(CandyIconKind.SPEAKER, x = 29, y = 22, size = 74, color = CANDY_BADGE_ICON, lip = CANDY_BADGE_BLUE_LIP, lipDepth = 4)
            }
            CandySwitch(soundsOn, tr(R.string.on), tr(R.string.off), x = 620, y = CONTROL_Y)
        }
        CandyPressableRow(onClick = { onMusic(!musicOn) }, x = 70, y = rowY(2), width = 860, height = ROW) {
            SettingRow(y = 0, x = 0, badge = R.drawable.badge_orange, label = tr(R.string.music), labelRoom = 400) {
                CandyIcon(CandyIconKind.NOTE, x = 31, y = 24, size = 71, color = CANDY_BADGE_ICON, lip = CANDY_BADGE_ORANGE_LIP, lipDepth = 4)
            }
            CandySwitch(musicOn, tr(R.string.on), tr(R.string.off), x = 620, y = CONTROL_Y)
        }
        CandyPressableRow(onClick = { onSky(!skyOn) }, x = 70, y = rowY(3), width = 860, height = ROW) {
            SettingRow(
                y = 0,
                x = 0,
                badge = R.drawable.badge_blue,
                badgeTint = CANDY_BADGE_VIOLET,
                label = tr(R.string.sky),
                labelRoom = 400,
            ) {
                CandyIcon(CandyIconKind.SKY, x = 29, y = 22, size = 74, color = CANDY_BADGE_ICON, lip = CANDY_BADGE_VIOLET_LIP, lipDepth = 4)
            }
            CandySwitch(skyOn, tr(R.string.on), tr(R.string.off), x = 620, y = CONTROL_Y)
        }

        CandyButton(
            label = tr(R.string.done),
            onClick = onDone,
            x = 220,
            y = 1000,
            edge = R.drawable.btn_edge,
            face = R.drawable.btn_face,
            shine = R.drawable.btn_facet_shine,
            labelLip = CANDY_START_LIP,
        )
    }
}

/** The rows: [ROW] design pixels tall, one every [ROW_STEP], from under the title's divider to clear of DONE. */
private const val ROW = 170
private const val ROW_STEP = 182
private const val FIRST_ROW_Y = 252

private fun rowY(index: Int): Int = FIRST_ROW_Y + index * ROW_STEP

/** The badge, centred down its row, and a switch's or the language pill's top, centred too. */
private const val BADGE = 132
private const val CONTROL_Y = (ROW - 96) / 2

/**
 * A setting's row: the start panel's card, 860 × [ROW] design pixels at ([x], [y]), a gem-cut badge carrying the
 * [symbol] (in [badgeTint]'s colours if given), and the setting's [label] centred down the row, fitted into
 * [labelRoom] pixels. The control goes on its right.
 */
@Composable
private fun SettingRow(
    y: Number,
    @DrawableRes badge: Int,
    label: String,
    labelRoom: Number,
    x: Number = 70,
    badgeTint: ColorFilter? = null,
    symbol: @Composable BoxScope.() -> Unit,
) {
    val badgeX = 14
    val badgeY = (ROW - BADGE) / 2
    val scale = BADGE / 156f
    Box(modifier = Modifier.offset(x.designDp, y.designDp).size(860.designDp, ROW.designDp)) {
        CandyLayer(R.drawable.start_row_bg, x = 0, y = 0, width = 860, height = ROW + 2)
        CandyLayer(badge, x = badgeX, y = badgeY, width = BADGE, height = BADGE, colorFilter = badgeTint)
        CandyLayer(R.drawable.badge_facet, x = badgeX + 54 * scale, y = badgeY + 28 * scale, width = 48 * scale, height = 34 * scale)
        // The symbol is placed inside the badge's square.
        Box(modifier = Modifier.offset(badgeX.designDp, badgeY.designDp).size(BADGE.designDp), content = symbol)
        CandyRowLabel(label, x = badgeX + BADGE + 22, y = 0, maxWidth = labelRoom, height = ROW)
    }
}
