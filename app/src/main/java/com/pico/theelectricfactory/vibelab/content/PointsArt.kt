package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.pico.theelectricfactory.vibelab.R

/**
 * Draws floating scores such as +20 or -10 into pictures, for [Fx.playImage].
 *
 * They are effect sprites, not panels: a panel hides the see-through things behind it (the bowl's glass, the
 * other effects) across its whole rectangle, even where it is blank, and a picture on an effect sprite
 * doesn't. The look is the kit's floating points, the same as [CandyPoints]: Fredoka in the step's
 * colours, outlined, on a hard lip that carries a soft glow, and a sparkle at the top right for a gain.
 */
internal class PointsArt(private val context: Context) {
    private val typeface = ResourcesCompat.getFont(context, R.font.fredoka_bold)

    private val sparkleGold by lazy { BitmapFactory.decodeResource(context.resources, R.drawable.fx_sparkle_gold) }
    private val sparkleCyan by lazy { BitmapFactory.decodeResource(context.resources, R.drawable.fx_sparkle_cyan) }

    /** The picture for a change of [points], and how tall to show it, in meters. */
    fun draw(points: Int): Pair<Bitmap, Float> {
        val style = CandyPointsStyle.of(points)
        val text = if (points < 0) "$points" else "+$points"
        val size = style.size * PX_PER_DESIGN_PX
        // As in the kit: the lip a twelfth of the type size deep, the outline a fifteenth wide.
        val lip = size / 12f
        val outline = size / 15f

        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = this@PointsArt.typeface
                textSize = size
            }
        val metrics = paint.fontMetrics
        val textWidth = paint.measureText(text)
        val sparkle = if (points > 0) size / 2f else 0f
        val pad = outline + GLOW_RADIUS
        val width = (textWidth + pad * 2 + sparkle * 0.6f).toInt()
        val height = (-metrics.ascent + metrics.descent + lip + pad * 2 + sparkle * 0.2f).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val x = pad
        val baseline = pad + sparkle * 0.2f - metrics.ascent

        // Back to front: the lip, outlined and carrying the glow; the outline; the gradient fill.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = outline * 2
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = style.lip.toArgb()
        paint.setShadowLayer(GLOW_RADIUS, 0f, lip * 0.7f, GLOW_COLOR)
        canvas.drawText(text, x, baseline + lip, paint)
        paint.clearShadowLayer()
        canvas.drawText(text, x, baseline, paint)

        paint.style = Paint.Style.FILL
        paint.shader =
            LinearGradient(
                0f, baseline + metrics.ascent * 0.75f, 0f, baseline,
                style.top.toArgb(), style.bottom.toArgb(), Shader.TileMode.CLAMP,
            )
        canvas.drawText(text, x, baseline, paint)
        paint.shader = null

        if (points > 0) {
            val art = if (style == CandyPointsStyle.CYAN) sparkleCyan else sparkleGold
            val left = x + textWidth - sparkle * 0.4f
            val top = baseline + metrics.ascent - sparkle * 0.2f
            canvas.drawBitmap(art, null, RectF(left, top, left + sparkle, top + sparkle), null)
        }
        return Pair(bitmap, height * METERS_PER_PX)
    }

    private companion object {
        /** The picture's resolution: this many of its pixels for each of the kit's design pixels. */
        const val PX_PER_DESIGN_PX = 1.25f

        /** One design pixel is half a dp, about 0.37 mm in the room; the picture is drawn finer than that. */
        const val METERS_PER_PX = 0.000375f / PX_PER_DESIGN_PX

        const val GLOW_RADIUS = 18f

        /** The kit's soft dark glow under a floating score. */
        const val GLOW_COLOR = 0x73060C1E
    }
}
