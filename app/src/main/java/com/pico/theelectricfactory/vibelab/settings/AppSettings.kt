package com.pico.theelectricfactory.vibelab.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The languages the panels can be shown in. English is the default. */
enum class AppLanguage(val tag: String, val locale: Locale) {
    ENGLISH("en", Locale.US),
    CHINESE_SIMPLIFIED("zh-CN", Locale.SIMPLIFIED_CHINESE);

    companion object {
        /** Chinese on a device set to any Chinese, English otherwise. */
        fun forDevice(locale: Locale): AppLanguage = if (locale.language == "zh") CHINESE_SIMPLIFIED else ENGLISH

        fun fromTag(tag: String?): AppLanguage? = entries.find { it.tag == tag }
    }
}

/**
 * The player's settings: the language, whether the sound effects and the music play, and whether the gradient sky
 * hides the room. Kept between launches.
 *
 * The language is chosen once, on the first launch, from the device's, and saved: from then on only the player
 * changes it, in the settings panel. Each value is Compose state, so the panels that show it, and the sounds that
 * follow it, change the moment it is set.
 */
internal class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var language: AppLanguage by mutableStateOf(firstLanguage(context))
        private set

    var soundsOn: Boolean by mutableStateOf(prefs.getBoolean(KEY_SOUNDS, true))
        private set

    var musicOn: Boolean by mutableStateOf(prefs.getBoolean(KEY_MUSIC, true))
        private set

    /** The gradient sky round the player; off until turned on, so the game starts in the player's own room. */
    var skyOn: Boolean by mutableStateOf(prefs.getBoolean(KEY_SKY, false))
        private set

    /**
     * How far the player has moved the game up (+) or down (−) from where it stands for someone standing, in
     * meters: seated, the bowl and the flower sit too high. Kept between [LIFT_LOWEST] and [LIFT_HIGHEST].
     */
    var gameLift: Float by mutableStateOf(prefs.getFloat(KEY_LIFT, 0f).coerceIn(LIFT_LOWEST, LIFT_HIGHEST))
        private set

    /** Moves the game a step up ([steps] > 0) or down, within its range. */
    fun changeGameLift(steps: Int) {
        val next = Math.round((gameLift + steps * LIFT_STEP) * 100f) / 100f
        gameLift = next.coerceIn(LIFT_LOWEST, LIFT_HIGHEST)
        prefs.edit().putFloat(KEY_LIFT, gameLift).apply()
    }

    fun changeLanguage(value: AppLanguage) {
        language = value
        prefs.edit().putString(KEY_LANGUAGE, value.tag).apply()
    }

    fun changeSounds(on: Boolean) {
        soundsOn = on
        prefs.edit().putBoolean(KEY_SOUNDS, on).apply()
    }

    fun changeMusic(on: Boolean) {
        musicOn = on
        prefs.edit().putBoolean(KEY_MUSIC, on).apply()
    }

    fun changeSky(on: Boolean) {
        skyOn = on
        prefs.edit().putBoolean(KEY_SKY, on).apply()
    }

    /** The saved language; on the very first launch, the device's, saved so it stays the same from then on. */
    private fun firstLanguage(context: Context): AppLanguage {
        AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, null))?.let { return it }
        val fromDevice = AppLanguage.forDevice(context.resources.configuration.locales[0])
        prefs.edit().putString(KEY_LANGUAGE, fromDevice.tag).apply()
        return fromDevice
    }
}

private const val PREFS_NAME = "settings"
private const val KEY_LANGUAGE = "language"
private const val KEY_SOUNDS = "sounds_on"
private const val KEY_MUSIC = "music_on"
private const val KEY_SKY = "sky_on"
private const val KEY_LIFT = "game_lift"

/** The game's height range and step, in meters: down far enough for a low chair, up a little for a tall player. */
internal const val LIFT_LOWEST = -0.45f
internal const val LIFT_HIGHEST = 0.2f
internal const val LIFT_STEP = 0.05f
