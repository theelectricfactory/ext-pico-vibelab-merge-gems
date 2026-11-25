package com.pico.theelectricfactory.vibelab.game

/**
 * Which gems the player has met in this run, so each one gets its "new gem" card the first time it turns
 * up: on the platform, ready to throw, or out of a merge, whichever comes first. Every gem is new at the
 * start of a run; nothing carries over to the next.
 *
 * Cards never crowd each other on screen because [Notices] shows them one at a time.
 *
 * Pure data with no Spatial SDK dependency, so it can be unit tested on the JVM.
 */
class Discoveries {
    private val met = mutableSetOf<GemTier>()

    /** [tier] has turned up. Returns `true` the first time in this run, when its card is due. */
    fun discover(tier: GemTier): Boolean = met.add(tier)

    /** Starts a new run with nothing met. */
    fun reset() {
        met.clear()
    }
}
