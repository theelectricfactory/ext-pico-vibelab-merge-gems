package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.platform.LocalAudioEffectPlayer
import com.pico.spatial.ui.platform.SpatialAudioEffectPlayer
import com.pico.spatial.ui.platform.SpatialSoundEffect
import com.pico.theelectricfactory.vibelab.settings.AppLanguage
import com.pico.theelectricfactory.vibelab.theme.FredokaFontFamily
import com.pico.theelectricfactory.vibelab.theme.NotoSansScFontFamily
import com.pico.theelectricfactory.vibelab.theme.NunitoFontFamily

/*
 * The panels' language, chosen in the app rather than by the device, and changed live.
 *
 * Texts are ordinary string resources (res/values, res/values-zh-rCN). The app's language is not the system's,
 * so they are read from the app's resources re-configured for that language, provided here as
 * [LocalStrings] next to the language's fonts: changing the language recomposes every panel in place, with no
 * restart. Images, the 3D title and the sounds are the same in every language.
 */

/** The faces the candy kit's texts are drawn in, in one language. Numbers are always Fredoka; see [CandyScore]. */
internal class CandyType(
    /** Titles and button labels. */
    val display: FontFamily,
    val displayWeight: FontWeight,
    /** Small capitals such as SCORE. */
    val caption: FontFamily,
    val captionWeight: FontWeight,
    /** Body text. */
    val body: FontFamily,
    val bodyWeight: FontWeight,
    /**
     * How much of a Latin text's letter spacing to keep. Chinese is set solid: spaced the way the capitals are,
     * its characters drift apart.
     */
    val spacingShare: Float,
)

private val LATIN_TYPE =
    CandyType(
        display = FredokaFontFamily,
        displayWeight = FontWeight.Bold,
        caption = NunitoFontFamily,
        captionWeight = FontWeight.Black,
        body = NunitoFontFamily,
        bodyWeight = FontWeight.ExtraBold,
        spacingShare = 1f,
    )

private val CHINESE_TYPE =
    CandyType(
        display = NotoSansScFontFamily,
        displayWeight = FontWeight.Black,
        caption = NotoSansScFontFamily,
        captionWeight = FontWeight.Black,
        body = NotoSansScFontFamily,
        bodyWeight = FontWeight.Bold,
        spacingShare = 0.35f,
    )

internal fun AppLanguage.candyType(): CandyType =
    when (this) {
        AppLanguage.ENGLISH -> LATIN_TYPE
        AppLanguage.CHINESE_SIMPLIFIED -> CHINESE_TYPE
    }

internal val LocalStrings = staticCompositionLocalOf<Resources> { error("No app language provided") }
internal val LocalCandyType = staticCompositionLocalOf { LATIN_TYPE }

/**
 * The app's resources in [language]: its texts, and its images where a language has its own, such as the
 * feedback cards with words in them (`res/drawable-zh-rCN-nodpi`). An image a language doesn't have falls back
 * to the default one.
 */
internal fun Context.resourcesFor(language: AppLanguage): Resources {
    val configuration = Configuration(resources.configuration).apply { setLocale(language.locale) }
    return createConfigurationContext(configuration).resources
}

/** A text in the app's language. */
@Composable
@ReadOnlyComposable
internal fun tr(@StringRes id: Int): String = LocalStrings.current.getString(id)

/**
 * Provides [language]'s texts and fonts, and the sound setting, to [content]. Each panel is wrapped in it,
 * since attachment panels are composed apart from the Stage's own content.
 *
 * With the sound effects off, the UI's sounds go too: SpatialUI plays every one of them, its components' and the
 * click our own buttons make, through [LocalAudioEffectPlayer], which is given a player that plays nothing.
 */
@Composable
internal fun ProvideAppUi(language: AppLanguage, soundsOn: Boolean, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val strings = remember(base, language) { base.resourcesFor(language) }
    val systemSounds = LocalAudioEffectPlayer.current
    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalCandyType provides language.candyType(),
        LocalAudioEffectPlayer provides if (soundsOn) systemSounds else SilentAudioEffectPlayer,
        content = content,
    )
}

/** The UI's sound player while the sound effects are off. */
private object SilentAudioEffectPlayer : SpatialAudioEffectPlayer {
    override fun playSystem(soundEffect: SpatialSoundEffect) = Unit
}
