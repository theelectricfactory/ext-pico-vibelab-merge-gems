package com.pico.theelectricfactory.vibelab.game

/**
 * The cards that tell the player what just happened: one at a time, never two together.
 *
 * Each card shows for [SHOW_MILLIS]. What arrives meanwhile waits in line, most important first. Praise words
 * are only filler: they are shown when nothing else is showing or waiting, and dropped otherwise. A new combo
 * count replaces one still waiting, so the line never shows a stale count. The line is short; when it is full
 * the least important card gives way.
 *
 * Pure data with no Spatial SDK dependency, so it can be unit tested on the JVM. Time is passed in.
 */
class Notices {
    /** One card. [priority] orders the line: higher goes first. */
    sealed class Notice(val priority: Int) {
        data object Merge : Notice(0)
        data object Sparkling : Notice(1)
        data object Brilliant : Notice(2)
        data class Combo(val count: Int) : Notice(3)
        data object OutOfBowl : Notice(4)
        data class NewGem(val tier: GemTier) : Notice(5)
        data object NewRecord : Notice(6)

        val isFiller: Boolean
            get() = this == Merge || this == Sparkling
    }

    private val line = mutableListOf<Notice>()
    private var showing: Notice? = null
    private var shownAtMillis = 0L

    /** Goes up each time a card starts showing, so two of the same card in a row can be told apart. */
    var serial: Int = 0
        private set

    /** Adds [notice] to the line, following the rules above. */
    fun post(notice: Notice) {
        if (notice.isFiller) {
            if (showing == null && line.isEmpty()) line += notice
            return
        }
        if (notice is Notice.Combo) line.removeAll { it is Notice.Combo }
        line += notice
        line.sortByDescending { it.priority }
        while (line.size > MAX_WAITING) line.removeAt(line.lastIndex)
    }

    /**
     * The card that should be on screen at [nowMillis], moving the line along when the current one has had its
     * time. `null` when there is nothing to show.
     */
    fun current(nowMillis: Long): Notice? {
        if (showing != null && nowMillis - shownAtMillis >= SHOW_MILLIS) showing = null
        if (showing == null && line.isNotEmpty()) {
            showing = line.removeAt(0)
            shownAtMillis = nowMillis
            serial++
        }
        return showing
    }

    fun clear() {
        line.clear()
        showing = null
    }

    companion object {
        /** How long each card stays. */
        const val SHOW_MILLIS = 1300L

        /** How many cards may wait behind the one showing. */
        const val MAX_WAITING = 3
    }
}

/**
 * The card a fusion earns: a combo count from the second chained fusion on, otherwise a praise word, a special
 * one when the fusion makes a ruby or better.
 */
fun noticeForFusion(chain: Int, created: GemTier?): Notices.Notice =
    when {
        chain >= 2 -> Notices.Notice.Combo(chain)
        created == null || created >= GemTier.RUBY -> Notices.Notice.Sparkling
        else -> Notices.Notice.Merge
    }
