package com.pico.theelectricfactory.vibelab.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.theelectricfactory.vibelab.R

private val OnestFontFamily =
    FontFamily(
        weightVariant(FontWeight.Thin, 100),
        weightVariant(FontWeight.ExtraLight, 200),
        weightVariant(FontWeight.Light, 300),
        weightVariant(FontWeight.Normal, 400),
        weightVariant(FontWeight.Medium, 500),
        weightVariant(FontWeight.SemiBold, 600),
        weightVariant(FontWeight.Bold, 700),
        weightVariant(FontWeight.ExtraBold, 800),
        weightVariant(FontWeight.Black, 900),
    )

@OptIn(ExperimentalTextApi::class)
private fun weightVariant(weight: FontWeight, wght: Int): Font =
    Font(
        resId = R.font.onest,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
    )

/*
 * The kit's two faces come as static fonts, one file per weight, cut from the variable fonts at the weights
 * the design uses: PICO OS ignores a variable font's weight setting, and would draw the file's default
 * weight, Fredoka Light and Nunito ExtraLight, with a fake bold on top. Both under the SIL Open Font License.
 */

/** Fredoka Bold, the rounded face the game's big numbers and titles are drawn in. */
internal val FredokaFontFamily = FontFamily(Font(R.font.fredoka_bold, FontWeight.Bold))

/** Nunito, Black for the small capitals that label the numbers and ExtraBold for body text. */
internal val NunitoFontFamily =
    FontFamily(Font(R.font.nunito_black, FontWeight.Black), Font(R.font.nunito_extrabold, FontWeight.ExtraBold))

/**
 * Noto Sans SC, for the Chinese texts: Black where Fredoka and Nunito Black go, Bold for body text. Cut down to
 * the characters the app draws, so a new Chinese text needs its characters added to the font files. Static
 * weights, for the same reason as above. Under the SIL Open Font License.
 */
internal val NotoSansScFontFamily =
    FontFamily(Font(R.font.noto_sans_sc_black, FontWeight.Black), Font(R.font.noto_sans_sc_bold, FontWeight.Bold))

@Composable
fun VibeLabTheme(content: @Composable () -> Unit) {
    PicoTheme(
        colorScheme =
            PicoTheme.colorScheme.copy(
                labelPrimary = PicoTheme.colorScheme.labelPrimaryLight,
                labelSecondary = PicoTheme.colorScheme.labelPrimaryLight.copy(alpha = 0.80f),
            ),
        typography = PicoTheme.typography.withFontFamily(OnestFontFamily),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )
