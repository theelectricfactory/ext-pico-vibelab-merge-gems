package com.pico.theelectricfactory.vibelab.game

import android.content.Context

/**
 * What survives between runs: the best score and the highest gem ever reached. A run in progress is
 * never saved — leaving the app loses it, by design.
 */
internal class Records(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val bestScore: Int
        get() = prefs.getInt(KEY_BEST_SCORE, 0)

    /** `null` until the first run has merged anything. */
    val highestTier: GemTier?
        get() = prefs.getString(KEY_HIGHEST_TIER, null)?.let { saved ->
            val name = RENAMED_TIERS[saved] ?: saved
            GemTier.entries.find { it.name == name }
        }

    /** Keeps the higher of each stored value and the run's. Returns whether the score is a new record. */
    fun recordRun(score: Int, highest: GemTier): Boolean {
        val isRecord = score > bestScore
        val editor = prefs.edit()
        if (isRecord) editor.putInt(KEY_BEST_SCORE, score)
        if (highest > (highestTier ?: GemTier.ROSE_QUARTZ)) editor.putString(KEY_HIGHEST_TIER, highest.name)
        editor.apply()
        return isRecord
    }
}

private const val PREFS_NAME = "records"
private const val KEY_BEST_SCORE = "best_score"
private const val KEY_HIGHEST_TIER = "highest_tier"

/**
 * Tiers saved under an earlier name, and what they are called now: the gems were renamed to match their artwork,
 * and a record saved before still reads as the same gem.
 */
private val RENAMED_TIERS = mapOf("AMBER" to GemTier.TOPAZ.name, "PINK_QUARTZ" to GemTier.ROSE_QUARTZ.name)
