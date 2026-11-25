package com.pico.theelectricfactory.vibelab.game

/**
 * Which gem comes next to the platform, and which gems can come at all.
 *
 * A run starts with only the smallest gem to throw. Reaching [UNLOCK_SCORES] opens the next of the first four
 * tiers, one at a time, each with its "new gem" card; past the fourth, bigger gems only come from merging.
 * Among the gems that are open, the next one is picked with the weights 40/30/20/10, smallest first, so the
 * small ones stay the most common.
 *
 * Pure data with no Spatial SDK dependency, so it can be unit tested on the JVM.
 */
object NextGem {
    /**
     * The score at which each of the first four tiers can be thrown: pink quartz from the start, then citrine,
     * topaz and sapphire. Far enough apart that their cards never crowd each other.
     */
    val UNLOCK_SCORES = intArrayOf(0, 40, 150, 400)

    /** Chance of each of the first four tiers, in order, before leaving out the ones not open yet. */
    private val WEIGHTS = floatArrayOf(0.4f, 0.3f, 0.2f, 0.1f)

    /** How many of the first four tiers can be thrown at [score]: 1 to 4. */
    fun throwableTiers(score: Int): Int = UNLOCK_SCORES.count { score >= it }

    /**
     * The next gem, among the first [throwable] tiers.
     *
     * @param roll a random number in `[0, 1)`
     */
    fun pick(roll: Float, throwable: Int): GemTier {
        val count = throwable.coerceIn(1, WEIGHTS.size)
        val total = (0 until count).sumOf { WEIGHTS[it].toDouble() }.toFloat()
        var cumulative = 0f
        for (index in 0 until count) {
            cumulative += WEIGHTS[index] / total
            if (roll < cumulative) return GemTier.entries[index]
        }
        return GemTier.entries[count - 1]
    }
}
