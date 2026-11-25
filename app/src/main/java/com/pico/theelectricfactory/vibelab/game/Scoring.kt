package com.pico.theelectricfactory.vibelab.game

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The score of one run, and the combo that multiplies it.
 *
 * A fusion scores the points of the gem it creates (see [GemTier.points]), times a multiplier that grows
 * while fusions keep landing close together: a fusion within [CHAIN_WINDOW_MILLIS] of the last one chains,
 * and each link adds half a point of multiplier, from ×1 up to a cap of ×3. A pause longer than the window
 * starts the chain over. Two diamonds can't make anything bigger, so they are worth a flat
 * [DIAMOND_BONUS], with no multiplier.
 *
 * Pure data with no Spatial SDK dependency, so it can be unit tested on the JVM. Time is passed in rather
 * than read, so a test can say exactly how long passed between two fusions.
 */
class Scoring {
    /** What one fusion was worth. [chain] counts the fusion itself, so the first of a run is 1. */
    class Award(val points: Int, val multiplier: Float, val chain: Int)

    var score: Int = 0
        private set

    /** Fusions chained so far; 0 before any, and back to 1 after a pause. */
    var chain: Int = 0
        private set

    /** The biggest gem a fusion has made this run, or `null` if none has yet. */
    var highest: GemTier? = null
        private set

    private var lastFusionMillis = Long.MIN_VALUE

    /** Whether [finishedLongChain] has already reported the current chain. */
    private var chainReported = false

    /**
     * Scores two gems of tier [from] fusing at [nowMillis], and returns what that was worth.
     * [nowMillis] must come from a clock that only goes forward.
     */
    fun onFusion(from: GemTier, nowMillis: Long): Award {
        val created = from.next
        if (created == null) {
            score += DIAMOND_BONUS
            return Award(DIAMOND_BONUS, 1f, chain)
        }

        val chained = lastFusionMillis != Long.MIN_VALUE && nowMillis - lastFusionMillis <= CHAIN_WINDOW_MILLIS
        chain = if (chained) chain + 1 else 1
        if (!chained) chainReported = false
        lastFusionMillis = nowMillis

        val multiplier = multiplierFor(chain)
        val points = (created.points * multiplier).roundToInt()
        score += points
        if (highest == null || created > highest!!) highest = created
        return Award(points, multiplier, chain)
    }

    /**
     * Takes away what a gem of [tier] is worth, for one that left the bowl, and returns how much was actually
     * taken: the score never goes below zero.
     */
    fun penalize(tier: GemTier): Int {
        val taken = minOf(tier.points, score)
        score -= taken
        return taken
    }

    /**
     * If a chain of [LONG_CHAIN] or more fusions has just run out (no fusion for the window since its last one),
     * returns its length, once; otherwise `null`. Called often; [nowMillis] from the same clock as [onFusion].
     */
    fun finishedLongChain(nowMillis: Long): Int? {
        if (chain < LONG_CHAIN || chainReported) return null
        if (nowMillis - lastFusionMillis <= CHAIN_WINDOW_MILLIS) return null
        chainReported = true
        return chain
    }

    /** Starts a new run. */
    fun reset() {
        score = 0
        chain = 0
        highest = null
        lastFusionMillis = Long.MIN_VALUE
        chainReported = false
    }

    companion object {
        /** A fusion this soon after the last one, in milliseconds, chains with it. */
        const val CHAIN_WINDOW_MILLIS = 1500L

        /** Diamond with diamond: a flat bonus, never multiplied. */
        const val DIAMOND_BONUS = 1000

        /** A chain at least this long earns the "brilliant" card when it ends. */
        const val LONG_CHAIN = 3

        private const val MAX_MULTIPLIER = 3f

        /** ×1 for the first link, then half a point more for each, up to ×3. */
        fun multiplierFor(chain: Int): Float = min(1f + 0.5f * (chain - 1), MAX_MULTIPLIER)
    }
}
