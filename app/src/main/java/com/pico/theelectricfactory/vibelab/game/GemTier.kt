package com.pico.theelectricfactory.vibelab.game

/**
 * The eight gems on the merge ladder, smallest first. Two gems of one tier merge into the next.
 *
 * Pure data with no Spatial SDK dependency, so game rules built on it can be unit tested on the JVM.
 * [colorHex] is the gem's colour in the design kit: the middle tone of its artwork. [sizeMeters] is the
 * gem's width in the room, sized against the 50 cm bowl as the design's mockup shows them: from a quarter of
 * the pedestal's flower, to a third of the bowl, each tier about a tenth bigger than the one before.
 */
enum class GemTier(val displayName: String, val points: Int, val colorHex: String, val sizeMeters: Float) {
    ROSE_QUARTZ("Rose quartz", 2, "E491C2", 0.084f),
    CITRINE("Citrine", 5, "E4CD6B", 0.092f),
    TOPAZ("Topaz", 10, "E4A26B", 0.102f),
    SAPPHIRE("Sapphire", 20, "5486E4", 0.111f),
    EMERALD("Emerald", 40, "47CB9B", 0.123f),
    RUBY("Ruby", 80, "E45E80", 0.134f),
    AMETHYST("Amethyst", 160, "A77EE4", 0.148f),
    DIAMOND("Diamond", 320, "C8DDE3", 0.163f);

    /** The tier a merge of two of these produces, or `null` for [DIAMOND], which has no next tier. */
    val next: GemTier?
        get() = entries.getOrNull(ordinal + 1)
}
