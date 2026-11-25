package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.GemTier
import com.pico.theelectricfactory.vibelab.game.Notices

/*
 * The cards and pop-ups of in-game feedback: praise words, combo
 * counts, new gem cards, the new-record banner, the out-of-the-bowl warning, and the hint card. All are the
 * kit's own artwork, each rendered on its own on a transparent background, with the glows and flames that spill past it, and shown whole. The cards are shown as effect
 * sprites by [Fx.showCard], so they hide nothing behind them; the floating scores are drawn by [PointsArt].
 * Where each one is placed in the room is the Stage's job.
 */

/**
 * A card's artwork. Its size is the picture's own, one pixel to one of the kit's: a language's version, in
 * `res/drawable-zh-rCN-nodpi`, may be cut wider or narrower than the English one.
 */
@DrawableRes
internal fun artFor(notice: Notices.Notice): Int =
    when (notice) {
        Notices.Notice.Merge -> R.drawable.notice_merge
        Notices.Notice.Brilliant -> R.drawable.notice_brilliant
        Notices.Notice.Sparkling -> R.drawable.notice_sparkling
        is Notices.Notice.Combo ->
            when (notice.count.coerceAtMost(5)) {
                2 -> R.drawable.notice_combo_2
                3 -> R.drawable.notice_combo_3
                4 -> R.drawable.notice_combo_4
                // The kit stops at ×5; longer chains keep showing it.
                else -> R.drawable.notice_combo_5
            }
        is Notices.Notice.NewGem ->
            when (notice.tier) {
                // The kit has no card for it; this one is made in the kit's style from the ruby card.
                GemTier.ROSE_QUARTZ -> R.drawable.notice_new_rose_quartz
                GemTier.CITRINE -> R.drawable.notice_new_citrine
                GemTier.TOPAZ -> R.drawable.notice_new_topaz
                GemTier.SAPPHIRE -> R.drawable.notice_new_sapphire
                GemTier.EMERALD -> R.drawable.notice_new_emerald
                GemTier.RUBY -> R.drawable.notice_new_ruby
                GemTier.AMETHYST -> R.drawable.notice_new_amethyst
                GemTier.DIAMOND -> R.drawable.notice_new_diamond
            }
        Notices.Notice.NewRecord -> R.drawable.notice_new_record
        Notices.Notice.OutOfBowl -> R.drawable.notice_out_of_bowl
    }

/**
 * The hint card: PINCH THE GEM & PULL FOR FORCE & DIRECTION (in English). Shown at the start of every run, it fades away
 * with the first throw.
 */
@Composable
internal fun HintCard(visible: Boolean) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(HINT_FADE_MILLIS), label = "hint")
    if (alpha == 0f) return
    // The card's words are part of its artwork, so it is read in the app's language, as its own version if the
    // language has one; its size is the picture's own.
    val strings = LocalStrings.current
    val card = remember(strings) { BitmapFactory.decodeResource(strings, R.drawable.hint_card).asImageBitmap() }
    Image(
        bitmap = card,
        contentDescription = tr(R.string.hint_description),
        contentScale = ContentScale.FillBounds,
        modifier = Modifier.size((card.width * HINT_SCALE).designDp, (card.height * HINT_SCALE).designDp).graphicsLayer { this.alpha = alpha },
    )
}

/** The hint card is drawn a bit smaller than the kit's 1170 pixels, so it doesn't crowd the HUD above it. */
private const val HINT_SCALE = 0.8f

private const val HINT_FADE_MILLIS = 450
