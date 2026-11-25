package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.GemTier
import com.pico.theelectricfactory.vibelab.theme.FredokaFontFamily
import com.pico.theelectricfactory.vibelab.theme.NotoSansScFontFamily

/*
 * The single place the panels' look is defined: the candy kit below, which every panel is built from. Panel
 * files hold content and nothing else.
 */

// ---------------------------------------------------------------------------------------------
// The candy kit
//
// The game's panels (HUD, game over, start, settings) are the illustrated design kit: layered artwork with
// bevels, extrusions and glows, with the live text drawn over it. The artwork is PNG layers in
// `res/drawable-nodpi`, because Android's vector
// drawables can't draw the blurs the kit is built from. Everything is placed in the kit's own pixels
// and scaled once, here, by [CANDY_DP_PER_PX].
// ---------------------------------------------------------------------------------------------

/**
 * One pixel of the design kit, in dp. At 0.5 the 820-pixel HUD is about 31 cm wide in the room
 * (a dp is roughly 0.75 mm), which reads comfortably at arm's length and a bit more.
 */
internal const val CANDY_DP_PER_PX = 0.5f

/**
 * Where every panel's extrusion layer goes, the violet slab behind it, in design pixels. Each extrusion
 * image has 70 pixels of glow round its slab, so at -64 the slab is hidden at the top and shows 26 pixels
 * below the panel, the same as the hint card's. One value for all panels keeps their depth matching.
 */
internal const val CANDY_EXTRUSION_Y = -64

/** A length from the design kit, in dp. */
internal val Number.designDp: Dp
    get() = (toFloat() * CANDY_DP_PER_PX).dp

/** A type size from the design kit, in sp. */
internal val Number.designSp: TextUnit
    get() = (toFloat() * CANDY_DP_PER_PX).sp

internal val CANDY_LABEL_COLOR = Color(0xFF6C7CC4)
internal val CANDY_SCORE_TOP = Color(0xFF4CC4F5)
internal val CANDY_SCORE_BOTTOM = Color(0xFF2A7FDE)
internal val CANDY_CHIP_FILL = Color.White.copy(alpha = 0.75f)

/** The shadow under the big score digits: a hard white lip, as in the design. */
private val CANDY_SCORE_SHADOW = Shadow(color = Color.White.copy(alpha = 0.9f), offset = Offset(0f, 3f), blurRadius = 0f)

/**
 * The area a candy panel is drawn in. The artwork's glows and extrusion spill past the panel's
 * edges, and a panel is only as big as its content, so the spill needs room of its own or it would be
 * cut off. Children are placed in the design's pixels relative to the panel's top-left corner, which
 * sits [marginLeft] and [marginTop] inside this area.
 */
@Composable
internal fun CandyCanvas(
    width: Int,
    height: Int,
    marginLeft: Int,
    marginTop: Int,
    marginRight: Int,
    marginBottom: Int,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier.size((width + marginLeft + marginRight).designDp, (height + marginTop + marginBottom).designDp)
                .padding(start = marginLeft.designDp, top = marginTop.designDp),
        content = content,
    )
}

/**
 * How bright the kit's artwork is drawn, from 0 to 1. Full, as in the design: toned down, the panels' white and
 * pink went grey over the room. Kept as a knob to tune on device. Text is not affected.
 */
internal const val CANDY_ART_BRIGHTNESS = 1f

private val CANDY_ART_DIMMING: ColorFilter =
    ColorFilter.tint(Color(CANDY_ART_BRIGHTNESS, CANDY_ART_BRIGHTNESS, CANDY_ART_BRIGHTNESS), BlendMode.Modulate)

/**
 * One piece of the panel's artwork, at ([x], [y]) and [width] × [height] design pixels. Drawn at
 * [CANDY_ART_BRIGHTNESS] unless a [colorFilter] of its own is given.
 */
@Composable
internal fun CandyLayer(
    @DrawableRes image: Int,
    x: Number,
    y: Number,
    width: Number,
    height: Number,
    rotation: Float = 0f,
    colorFilter: ColorFilter? = null,
    alpha: Float = 1f,
) {
    Image(
        painter = painterResource(image),
        contentDescription = null,
        modifier =
            Modifier.offset(x.designDp, y.designDp)
                // Artwork often runs past the box it is drawn in (a shadow, a glow, a ribbon's spill), and a
                // child can't normally measure bigger than its parent: it would be squeezed to fit and land off
                // its mark. Measured unbounded from the top-left corner, it keeps its true size and place.
                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                .size(width.designDp, height.designDp)
                .rotate(rotation),
        contentScale = ContentScale.FillBounds,
        colorFilter = colorFilter ?: CANDY_ART_DIMMING,
        alpha = alpha,
    )
}

/** The kit's picture of each gem on the ladder. */
@DrawableRes
internal fun gemArtwork(tier: GemTier): Int =
    when (tier) {
        GemTier.ROSE_QUARTZ -> R.drawable.gem_rose_quartz
        GemTier.CITRINE -> R.drawable.gem_citrine
        GemTier.TOPAZ -> R.drawable.gem_topaz
        GemTier.SAPPHIRE -> R.drawable.gem_sapphire
        GemTier.EMERALD -> R.drawable.gem_emerald
        GemTier.RUBY -> R.drawable.gem_ruby
        GemTier.AMETHYST -> R.drawable.gem_amethyst
        GemTier.DIAMOND -> R.drawable.gem_diamond
    }

/** A gem's name in the app's language. */
@Composable
@ReadOnlyComposable
internal fun gemName(tier: GemTier): String =
    tr(
        when (tier) {
            GemTier.ROSE_QUARTZ -> R.string.gem_rose_quartz
            GemTier.CITRINE -> R.string.gem_citrine
            GemTier.TOPAZ -> R.string.gem_topaz
            GemTier.SAPPHIRE -> R.string.gem_sapphire
            GemTier.EMERALD -> R.string.gem_emerald
            GemTier.RUBY -> R.string.gem_ruby
            GemTier.AMETHYST -> R.string.gem_amethyst
            GemTier.DIAMOND -> R.string.gem_diamond
        }
    )

/**
 * A gem from the kit, as [size] × [size] design pixels at ([x], [y]). Its picture runs past that square,
 * by the same proportions as in the design, for the sparkle and the shadow under it.
 */
@Composable
internal fun CandyGem(
    tier: GemTier,
    x: Number,
    y: Number,
    size: Number,
    colorFilter: ColorFilter? = null,
    alpha: Float = 1f,
) {
    val side = size.toFloat()
    CandyLayer(
        image = gemArtwork(tier),
        x = x.toFloat() - side * GEM_ART_SIDE_SPILL,
        y = y.toFloat() - side * GEM_ART_TOP_SPILL,
        width = side * (1 + 2 * GEM_ART_SIDE_SPILL),
        height = side * (1 + GEM_ART_TOP_SPILL + GEM_ART_SIDE_SPILL),
        colorFilter = colorFilter,
        alpha = alpha,
    )
}

/** How far a gem's picture runs past its square, as a fraction of the square: on each side, and on top. */
private const val GEM_ART_SIDE_SPILL = 0.0884f
private const val GEM_ART_TOP_SPILL = 0.05f

/**
 * Lays a text out at ([x], [y]); with a [width], it is centred across that width instead of starting at
 * [x], for numbers whose length changes.
 */
private fun Modifier.candyTextPlacement(x: Number, y: Number, width: Number?): Modifier =
    offset(x.designDp, y.designDp).let { if (width != null) it.width(width.designDp) else it }

/** A small caps label such as SCORE or YOUR SCORE. */
@Composable
internal fun CandyCaption(
    text: String,
    x: Number,
    y: Number,
    size: Number = 26,
    spacing: Number = 3.12f,
    width: Number? = null,
    maxWidth: Number? = width,
) {
    val type = LocalCandyType.current
    val style =
        TextStyle(
            fontFamily = type.caption,
            fontWeight = type.captionWeight,
            fontSize = size.designSp,
            letterSpacing = (spacing.toFloat() * type.spacingShare).designSp,
            textAlign = if (width != null) TextAlign.Center else TextAlign.Start,
        )
    Text(
        text = text,
        style = style.fittedTo(text, maxWidth),
        color = CANDY_LABEL_COLOR,
        modifier = Modifier.candyTextPlacement(x, y, width),
        maxLines = 1,
    )
}

/**
 * This style, its type and letter spacing shrunk together just enough for [text] to fit on one line within
 * [maxWidth] design pixels; unchanged if it already fits, or with no [maxWidth]. What keeps a label written for
 * one language inside its artwork in the other.
 */
@Composable
internal fun TextStyle.fittedTo(text: String, maxWidth: Number?): TextStyle {
    if (maxWidth == null) return this
    val measurer = rememberTextMeasurer()
    val limit = with(LocalDensity.current) { maxWidth.designDp.toPx() }
    val natural = remember(text, this) { measurer.measure(text, this, softWrap = false, maxLines = 1).size.width }
    if (natural <= limit || natural == 0) return this
    val share = limit / natural
    // A style may leave its letter spacing unspecified, which can't be scaled.
    return copy(fontSize = fontSize * share, letterSpacing = if (letterSpacing.isSpecified) letterSpacing * share else letterSpacing)
}

/** Score digits: Fredoka, blue from light to deep, with a white lip underneath. */
@Composable
internal fun CandyScore(text: String, x: Number, y: Number, size: Number = 96, width: Number? = null) {
    Text(
        text = text,
        style =
            TextStyle(
                brush = Brush.verticalGradient(listOf(CANDY_SCORE_TOP, CANDY_SCORE_BOTTOM)),
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = size.designSp,
                shadow = CANDY_SCORE_SHADOW,
                textAlign = if (width != null) TextAlign.Center else TextAlign.Start,
            ),
        // The gradient above wins; this is only what shows if a brush can't be drawn.
        color = CANDY_SCORE_BOTTOM,
        modifier = Modifier.candyTextPlacement(x, y, width),
    )
}

/** A big number in the kit's violet ink with a white lip, such as the score on the game-over panel. */
@Composable
internal fun CandyInkNumber(text: String, x: Number, y: Number, size: Number, width: Number? = null) {
    Text(
        text = text,
        style =
            TextStyle(
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = size.designSp,
                shadow = CANDY_SCORE_SHADOW,
                textAlign = if (width != null) TextAlign.Center else TextAlign.Start,
            ),
        color = CANDY_INK,
        modifier = Modifier.candyTextPlacement(x, y, width),
    )
}

/** How faint a button with nothing to do is drawn. */
private const val CANDY_DISABLED_ALPHA = 0.35f

/** How much a pressed button shrinks. */
private const val CANDY_GEM_BUTTON_PRESSED_SCALE = 0.93f

/** The deep violet the kit writes body text in. */
internal val CANDY_INK = Color(0xFF3B2380)
internal val CANDY_PINK = Color(0xFFFFB8E8)
private val CANDY_TITLE_TOP = Color.White
private val CANDY_TITLE_MIDDLE = Color(0xFFFFE6F6)
private val CANDY_TITLE_BOTTOM = Color(0xFFDDF8FF)
private val CANDY_TITLE_LIP = Color(0xFF6A25D6)

/** The title's outline runs from hot pink at the top, through violet, to the lip's violet at the bottom. */
private val CANDY_TITLE_OUTLINE_TOP = Color(0xFFF04BD6)
private val CANDY_TITLE_OUTLINE_MIDDLE = Color(0xFFB23BEA)
private val CANDY_TITLE_GLOW = Color(0xFF3A0E8A).copy(alpha = 0.35f)

/** The dark lip under each numbered badge's digit, one per badge colour. */
internal val CANDY_BADGE_PINK_LIP = Color(0xFFA8236E)
internal val CANDY_BADGE_BLUE_LIP = Color(0xFF0E6E9A)
internal val CANDY_BADGE_ORANGE_LIP = Color(0xFFB04A16)

/** The dark lip under the START button's label. */
internal val CANDY_START_LIP = Color(0xFF0B7A6E)

/**
 * A panel title such as HOW TO PLAY: Fredoka, white through pink to ice blue, outlined [outline] design pixels
 * deep in pink through violet, standing on a hard violet lip [lip] deep with a soft violet glow under it. The
 * defaults are the start panel's title; GAME OVER is bigger.
 */
@Composable
internal fun CandyTitle(
    text: String,
    x: Number,
    y: Number,
    size: Number = 72,
    spacing: Number = 4.32f,
    lip: Number = 7,
    outline: Number = 5,
    width: Number? = null,
    maxWidth: Number? = width,
) {
    val type = LocalCandyType.current
    CandyOutlinedText(
        text = text,
        style =
            TextStyle(
                    fontFamily = type.display,
                    fontWeight = type.displayWeight,
                    fontSize = size.designSp,
                    letterSpacing = (spacing.toFloat() * type.spacingShare).designSp,
                )
                .fittedTo(text, maxWidth),
        fill = Brush.verticalGradient(listOf(CANDY_TITLE_TOP, CANDY_TITLE_MIDDLE, CANDY_TITLE_BOTTOM)),
        outline = Brush.verticalGradient(listOf(CANDY_TITLE_OUTLINE_TOP, CANDY_TITLE_OUTLINE_MIDDLE, CANDY_TITLE_LIP)),
        outlineWidth = outline,
        lip = CANDY_TITLE_LIP,
        lipDepth = lip,
        // In the design the glow sits a little lower than the lip, about 0.7 of its depth again.
        glow = Shadow(color = CANDY_TITLE_GLOW, offset = Offset(0f, lip.toFloat() * 0.7f), blurRadius = 14f),
        x = x,
        y = y,
        width = width,
    )
}

/**
 * Text drawn the way the kit draws its candy lettering: an outline [outlineWidth] design pixels wide all round
 * the outside of the letters, and under it all a hard lip [lipDepth] deep in [lip], the outlined letters'
 * shape dropped straight down, optionally with a soft [glow] beneath. Compose text takes one shadow and has no
 * outside stroke, so it is built from copies: the lip (outline and fill in the lip colour), then the outline,
 * a stroke twice as wide centred on the letters' edge, whose inner half the fill then covers.
 */
@Composable
internal fun CandyOutlinedText(
    text: String,
    style: TextStyle,
    fill: Brush,
    outline: Brush,
    outlineWidth: Number,
    lip: Color,
    lipDepth: Number,
    x: Number,
    y: Number,
    glow: Shadow? = null,
    width: Number? = null,
) {
    val strokeWidth = with(LocalDensity.current) { (outlineWidth.toFloat() * 2).designDp.toPx() }
    val stroke = Stroke(width = strokeWidth, join = StrokeJoin.Round)
    val lipY = y.toFloat() + lipDepth.toFloat()
    // With a width, every copy is centred across it, so they still stack exactly.
    val placed = if (width != null) style.copy(textAlign = TextAlign.Center) else style
    val atLip = Modifier.candyTextPlacement(x, lipY, width)
    val atFace = Modifier.candyTextPlacement(x, y, width)
    Text(text, style = placed.copy(color = lip, drawStyle = stroke), modifier = atLip, maxLines = 1)
    Text(text, style = placed.copy(color = lip, shadow = glow), modifier = atLip, maxLines = 1)
    Text(text, style = placed.copy(brush = outline, drawStyle = stroke), modifier = atFace, maxLines = 1)
    Text(text, style = placed.copy(brush = fill), modifier = atFace, maxLines = 1)
}

/**
 * The title's tagline: Fredoka Bold in white, its last words in pale gold, on a hard blue lip, centred across
 * [width] design pixels at [y].
 */
@Composable
internal fun CandyTagline(text: String, highlight: String, y: Number, width: Number) {
    Text(
        text =
            buildAnnotatedString {
                append(text)
                withStyle(SpanStyle(color = CANDY_TAGLINE_HIGHLIGHT)) { append(highlight) }
            },
        style =
            TextStyle(
                fontFamily = LocalCandyType.current.display,
                fontWeight = LocalCandyType.current.displayWeight,
                fontSize = 54.designSp,
                textAlign = TextAlign.Center,
                shadow = CANDY_TAGLINE_LIP,
            )
                .fittedTo(text + highlight, width.toFloat() - CANDY_TAGLINE_INSET),
        color = Color.White,
        maxLines = 1,
        modifier = Modifier.offset(0.designDp, y.designDp).width(width.designDp),
    )
}

/** How far in from the plate's ends the tagline keeps, in design pixels. */
private const val CANDY_TAGLINE_INSET = 60

private val CANDY_TAGLINE_HIGHLIGHT = Color(0xFFFFF1A8)
private val CANDY_TAGLINE_LIP = Shadow(color = Color(0xFF1E5CB0).copy(alpha = 0.9f), offset = Offset(0f, 4f), blurRadius = 0f)

/** The thin pink rule under a title, fading out at both ends. */
@Composable
internal fun CandyDivider(x: Number, y: Number, width: Number) {
    Box(
        modifier =
            Modifier.offset(x.designDp, y.designDp)
                .size(width.designDp, 4.designDp)
                .clip(RoundedCornerShape(2.designDp))
                .background(Brush.horizontalGradient(listOf(CANDY_PINK.copy(alpha = 0f), CANDY_PINK, CANDY_PINK.copy(alpha = 0f))))
    )
}

/**
 * Body text on a panel: Nunito ExtraBold (Noto Sans SC Bold in Chinese) in the kit's violet ink, wrapping within
 * [width]. With a [height], it is centred vertically in that box however many lines it takes, and with
 * [centered], across it too.
 */
@Composable
internal fun CandyBody(
    text: String,
    x: Number,
    y: Number,
    width: Number,
    height: Number? = null,
    centered: Boolean = false,
    size: Number = 40,
) {
    val type = LocalCandyType.current
    val box = Modifier.offset(x.designDp, y.designDp).let { if (height != null) it.size(width.designDp, height.designDp) else it.width(width.designDp) }
    Box(modifier = box, contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
        Text(
            text = text,
            style =
                TextStyle(
                    fontFamily = type.body,
                    fontWeight = type.bodyWeight,
                    fontSize = size.designSp,
                    lineHeight = (size.toFloat() * 1.18f).designSp,
                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                ),
            color = CANDY_INK,
        )
    }
}

/** The white digit on a numbered badge, outlined and standing on a lip in the badge's own darker colour. */
@Composable
internal fun CandyBadgeNumber(text: String, x: Number, y: Number, lip: Color) {
    CandyOutlinedText(
        text = text,
        style = TextStyle(fontFamily = FredokaFontFamily, fontWeight = FontWeight.Bold, fontSize = 64.designSp),
        fill = SolidColor(Color.White),
        outline = SolidColor(lip),
        outlineWidth = 4,
        lip = lip,
        lipDepth = 4,
        x = x,
        y = y,
    )
}

/** A loose symbol between illustrations, such as the + and → of "gem + gem → gem". */
@Composable
internal fun CandyGlyph(text: String, x: Number, y: Number, color: Color, font: FontFamily = FredokaFontFamily) {
    Text(
        text = text,
        // Each family has one weight, so asking for Bold gets Fredoka Bold or Nunito's nearest, Black.
        style = TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 40.designSp),
        color = color,
        modifier = Modifier.offset(x.designDp, y.designDp),
    )
}

/**
 * The kit's gem-cut button, 560 × 184 design pixels: a coloured face on a darker edge, with a sheen and a
 * white label. Pressing it drops the face onto the edge, as the design asks; the hover highlight, press
 * glow and controller rumble are the same as every other tappable thing in the app.
 *
 * PICO OS draws the hover highlight itself and never tells the app where the player is looking, so the
 * kit's brighter "hover" face can't be swapped in; the system highlight stands in for it.
 */
@Composable
internal fun CandyButton(
    label: String,
    onClick: () -> Unit,
    x: Number,
    y: Number,
    @DrawableRes edge: Int,
    @DrawableRes face: Int,
    @DrawableRes shine: Int,
    labelLip: Color,
    labelSize: Number = CANDY_BUTTON_LABEL_SIZE,
    labelY: Number = 37,
) {
    // The label, centred and shrunk if needed to fit the face, whatever the language.
    val type = LocalCandyType.current
    val labelStyle =
        TextStyle(
                fontFamily = type.display,
                fontWeight = type.displayWeight,
                fontSize = labelSize.designSp,
                letterSpacing = (3.04f * labelSize.toFloat() / CANDY_BUTTON_LABEL_SIZE * type.spacingShare).designSp,
            )
            .fittedTo(label, CANDY_BUTTON_LABEL_ROOM)
    // A smaller label for a longer word, with its outline, lip and spacing shrunk to match.
    val labelScale = labelStyle.fontSize.value / CANDY_BUTTON_LABEL_SIZE.designSp.value
    // Shrunk to fit, it is lowered by half what it lost, to stay centred on the face.
    val labelDrop = (labelSize.toFloat() - labelScale * CANDY_BUTTON_LABEL_SIZE) / 2
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // How far the face sinks when pressed: all the way down onto the edge.
    val drop = if (pressed) CANDY_BUTTON_DROP else 0
    Box(
        modifier =
            Modifier.offset(x.designDp, y.designDp)
                .size(CANDY_BUTTON_WIDTH.designDp, CANDY_BUTTON_HEIGHT.designDp)
                // The gem cut: the hover highlight and the press glow follow this outline, so they take the
                // button's shape. The face's top corners and the edge's bottom ones meet it exactly.
                .clip(CutCornerShape(CANDY_BUTTON_CUT.designDp))
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .semantics { contentDescription = label }
    ) {
        CandyLayer(edge, x = 0, y = CANDY_BUTTON_DROP, width = CANDY_BUTTON_WIDTH, height = 170)
        CandyLayer(face, x = 0, y = drop, width = CANDY_BUTTON_WIDTH, height = 170)
        CandyLayer(shine, x = 44, y = 8 + drop, width = 472, height = 57.4f)
        // White, outlined and standing on a lip in the button's edge colour.
        CandyOutlinedText(
            text = label,
            style = labelStyle,
            fill = SolidColor(Color.White),
            outline = SolidColor(labelLip),
            outlineWidth = 5 * labelScale,
            lip = labelLip,
            lipDepth = 5 * labelScale,
            x = 0,
            y = labelY.toFloat() + labelDrop + drop,
            width = CANDY_BUTTON_WIDTH,
        )
    }
}

/** The kit's button label size, in design pixels. */
private const val CANDY_BUTTON_LABEL_SIZE = 76f

/** The widest a button's label gets, clear of the face's cut corners. */
private const val CANDY_BUTTON_LABEL_ROOM = 440

/** The dark lip under the REPLAY button's label. */
internal val CANDY_REPLAY_LIP = Color(0xFF9E1F66)

/** The dark lip under the BACK TO MENU button's label: the edge of the restart icon's orange. */
internal val CANDY_MENU_LIP = Color(0xFFC2571F)

/**
 * The little pill naming the best gem reached: the gem, then TOP GEM over its name. Its width follows the
 * name, so it is placed by its right edge, [rightX].
 */
@Composable
internal fun CandyTopGemChip(tier: GemTier, rightX: Number, y: Number) {
    Box(modifier = Modifier.offset(0.designDp, y.designDp).width(rightX.designDp), contentAlignment = Alignment.TopEnd) {
        Row(
            modifier =
                Modifier.clip(RoundedCornerShape(30.designDp))
                    .background(CANDY_CHIP_FILL)
                    .padding(start = 16.designDp, end = 22.designDp, top = 8.designDp, bottom = 8.designDp),
            horizontalArrangement = Arrangement.spacedBy(12.designDp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(56.designDp)) { CandyGem(tier, x = 0, y = 0, size = 56) }
            Column {
                val type = LocalCandyType.current
                Text(
                    text = tr(R.string.top_gem),
                    style = TextStyle(fontFamily = type.caption, fontWeight = type.captionWeight, fontSize = 20.designSp),
                    color = CANDY_LABEL_COLOR,
                    maxLines = 1,
                )
                Text(
                    text = gemName(tier),
                    style = TextStyle(fontFamily = type.display, fontWeight = type.displayWeight, fontSize = 32.designSp),
                    color = CANDY_INK,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The NEW RECORD! tag, tilted a few degrees, 380 × 84 design pixels at ([x], [y]). Its ribbon artwork
 * spills 30 pixels past the tag on every side.
 */
@Composable
internal fun CandyNewRecordTag(x: Number, y: Number) {
    Box(modifier = Modifier.offset(x.designDp, y.designDp).size(380.designDp, 84.designDp).rotate(4f)) {
        CandyLayer(R.drawable.gameover_record_tag, x = -30, y = -30, width = 440, height = 144)
        val text = tr(R.string.new_record)
        val type = LocalCandyType.current
        Text(
            text = text,
            style =
                TextStyle(
                        fontFamily = type.display,
                        fontWeight = type.displayWeight,
                        fontSize = 48.designSp,
                        shadow = CANDY_SCORE_SHADOW,
                        textAlign = TextAlign.Center,
                    )
                    .fittedTo(text, 320),
            color = CANDY_INK,
            maxLines = 1,
            modifier = Modifier.offset(0.designDp, 10.designDp).width(380.designDp),
        )
    }
}

private const val CANDY_BUTTON_WIDTH = 560
private const val CANDY_BUTTON_HEIGHT = 184
private const val CANDY_BUTTON_DROP = 14

/** How far the button's corners are cut, at 45°, measured from the artwork. */
private const val CANDY_BUTTON_CUT = 40

/**
 * The colour steps of a floating score, from the design kit: the bigger the number, the warmer and
 * then the cooler it gets (ice, gold, pink, cyan), and a loss is red. Each has a top and bottom colour for the
 * digits, the hard lip under them, and a type size in design pixels. [PointsArt] draws them.
 */
internal enum class CandyPointsStyle(val top: Color, val bottom: Color, val lip: Color, val size: Int) {
    ICE(Color.White, Color(0xFFE6D4FF), Color(0xFF3E7FD6), 120),
    GOLD(Color.White, Color(0xFFFFA95C), Color(0xFF8A3A12), 120),
    PINK(Color(0xFFFFE3F1), Color(0xFFE07BFF), Color(0xFF8A2E6E), 130),
    CYAN(Color(0xFFE9FFFF), Color(0xFF4FE0C0), Color(0xFF1F6E66), 150),
    LOSS(Color(0xFFFFE0D6), Color(0xFFFF6A4D), Color(0xFF5A160A), 120);

    companion object {
        /** The step a score change of [points] belongs to. */
        fun of(points: Int): CandyPointsStyle =
            when {
                points < 0 -> LOSS
                points < 40 -> ICE
                points < 100 -> GOLD
                points < 500 -> PINK
                else -> CYAN
            }
    }
}


// ---------------------------------------------------------------------------------------------
// Settings and exit
//
// The round buttons that are always there, and the controls of the settings panel, in the kit's style. The
// icons are drawn rather than exported: they are simple shapes, and drawn they stay sharp at any size.
// ---------------------------------------------------------------------------------------------

/** The icons the kit's round buttons and setting rows carry. */
internal enum class CandyIconKind { GEAR, POWER, SPEAKER, NOTE, SKY, RAISE, LOWER }

/** An icon in a round mount: violet on a deeper violet lip, as white wouldn't show on the mount's pale blue. */
internal val CANDY_MOUNT_ICON = Color(0xFF8A4BEA)
internal val CANDY_MOUNT_ICON_LIP = Color(0xFF4B1D9E)

/** An icon on a coloured badge: white, on the badge's own lip. */
internal val CANDY_BADGE_ICON = Color.White

/**
 * A violet badge, for the sky's setting: the kit's blue badge turned on the colour wheel from its cyan to the title's
 * violet, which keeps its shading and its lip; and the lip colour for what stands on it.
 */
internal val CANDY_BADGE_VIOLET: ColorFilter = ColorFilter.colorMatrix(hueRotation(78f))
internal val CANDY_BADGE_VIOLET_LIP = Color(0xFF4B1D9E)

/** The standard hue rotation by [degrees], keeping each colour's lightness. */
private fun hueRotation(degrees: Float): ColorMatrix {
    val c = cos(Math.toRadians(degrees.toDouble())).toFloat()
    val s = sin(Math.toRadians(degrees.toDouble())).toFloat()
    return ColorMatrix(
        floatArrayOf(
            0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
}

/**
 * A [kind] icon, [size] design pixels square at ([x], [y]), standing on a hard lip [lipDepth] deep in [lip], the
 * way the kit's lettering stands on its own. Violet by default, for the round mounts.
 */
@Composable
internal fun CandyIcon(
    kind: CandyIconKind,
    x: Number,
    y: Number,
    size: Number,
    color: Color = CANDY_MOUNT_ICON,
    lip: Color = CANDY_MOUNT_ICON_LIP,
    lipDepth: Number = 5,
) {
    val lipPx = with(LocalDensity.current) { lipDepth.designDp.toPx() }
    Box(
        modifier =
            Modifier.offset(x.designDp, y.designDp).size(size.designDp).drawBehind {
                translate(top = lipPx) { drawCandyIcon(kind, lip) }
                drawCandyIcon(kind, color)
            }
    )
}

private fun DrawScope.drawCandyIcon(kind: CandyIconKind, color: Color) {
    val s = size.minDimension
    fun at(x: Float, y: Float) = Offset(x * s, y * s)
    when (kind) {
        CandyIconKind.GEAR -> {
            val center = at(0.5f, 0.5f)
            val path = Path().apply {
                fillType = PathFillType.EvenOdd
                val teeth = 8
                for (i in 0 until teeth) {
                    val a = i * 360f / teeth
                    fun point(degrees: Float, radius: Float) =
                        Offset(
                            center.x + radius * s * cos(Math.toRadians(degrees.toDouble())).toFloat(),
                            center.y + radius * s * sin(Math.toRadians(degrees.toDouble())).toFloat(),
                        )
                    val rootIn = point(a - 15f, 0.36f)
                    if (i == 0) moveTo(rootIn.x, rootIn.y) else lineTo(rootIn.x, rootIn.y)
                    point(a - 9f, 0.49f).let { lineTo(it.x, it.y) }
                    point(a + 9f, 0.49f).let { lineTo(it.x, it.y) }
                    point(a + 15f, 0.36f).let { lineTo(it.x, it.y) }
                }
                close()
                addOval(Rect(center, 0.15f * s))
            }
            drawPath(path, color)
        }
        CandyIconKind.RAISE, CandyIconKind.LOWER -> {
            // A bold chevron over a bar: the game going up, or (turned over) down.
            val up = kind == CandyIconKind.RAISE
            fun y(v: Float) = if (up) v else 1f - v
            val chevron = Path().apply {
                moveTo(0.2f * s, y(0.58f) * s)
                lineTo(0.5f * s, y(0.28f) * s)
                lineTo(0.8f * s, y(0.58f) * s)
            }
            drawPath(chevron, color, style = Stroke(width = 0.14f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(color, at(0.28f, y(0.8f)), at(0.72f, y(0.8f)), strokeWidth = 0.12f * s, cap = StrokeCap.Round)
        }
        CandyIconKind.POWER -> {
            val stroke = Stroke(width = 0.12f * s, cap = StrokeCap.Round)
            val radius = 0.34f * s
            drawArc(
                color = color,
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(0.5f * s - radius, 0.54f * s - radius),
                size = Size(radius * 2, radius * 2),
                style = stroke,
            )
            drawLine(color, at(0.5f, 0.1f), at(0.5f, 0.46f), strokeWidth = 0.12f * s, cap = StrokeCap.Round)
        }
        CandyIconKind.SPEAKER -> {
            val body = Path().apply {
                moveTo(0.1f * s, 0.37f * s)
                lineTo(0.27f * s, 0.37f * s)
                lineTo(0.5f * s, 0.16f * s)
                lineTo(0.5f * s, 0.84f * s)
                lineTo(0.27f * s, 0.63f * s)
                lineTo(0.1f * s, 0.63f * s)
                close()
            }
            drawPath(body, color)
            val stroke = Stroke(width = 0.08f * s, cap = StrokeCap.Round)
            for (radius in listOf(0.16f, 0.32f)) {
                drawArc(
                    color = color,
                    startAngle = -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset((0.52f - radius) * s, (0.5f - radius) * s),
                    size = Size(radius * 2 * s, radius * 2 * s),
                    style = stroke,
                )
            }
        }
        CandyIconKind.SKY -> {
            // A crescent moon, and a sparkle beside it.
            val moon = Path().apply { addOval(Rect(at(0.42f, 0.56f), 0.33f * s)) }
            val bite = Path().apply { addOval(Rect(at(0.6f, 0.42f), 0.28f * s)) }
            drawPath(Path().apply { op(moon, bite, PathOperation.Difference) }, color)
            val c = at(0.74f, 0.27f)
            val r = 0.17f * s
            val sparkle = Path().apply {
                moveTo(c.x, c.y - r)
                quadraticTo(c.x, c.y, c.x + r, c.y)
                quadraticTo(c.x, c.y, c.x, c.y + r)
                quadraticTo(c.x, c.y, c.x - r, c.y)
                quadraticTo(c.x, c.y, c.x, c.y - r)
                close()
            }
            drawPath(sparkle, color)
        }
        CandyIconKind.NOTE -> {
            drawOval(color, topLeft = at(0.14f, 0.64f), size = Size(0.3f * s, 0.22f * s))
            drawOval(color, topLeft = at(0.54f, 0.56f), size = Size(0.3f * s, 0.22f * s))
            drawLine(color, at(0.4f, 0.74f), at(0.4f, 0.2f), strokeWidth = 0.08f * s, cap = StrokeCap.Round)
            drawLine(color, at(0.8f, 0.66f), at(0.8f, 0.12f), strokeWidth = 0.08f * s, cap = StrokeCap.Round)
            val beam = Path().apply {
                moveTo(0.36f * s, 0.16f * s)
                lineTo(0.84f * s, 0.08f * s)
                lineTo(0.84f * s, 0.24f * s)
                lineTo(0.36f * s, 0.32f * s)
                close()
            }
            drawPath(beam, color)
        }
    }
}

/**
 * The round button that is always there beside the game's panels: the kit's round mount, as the crests sit in,
 * with an icon in its middle, 210 design pixels across at ([x], [y]). Hover highlight, press glow and rumble as
 * every other button, all following the circle, and it sinks a little while pressed.
 */
@Composable
internal fun CandyRoundButton(
    icon: CandyIconKind,
    contentDescription: String,
    onClick: () -> Unit,
    x: Number,
    y: Number,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier =
            Modifier.offset(x.designDp, y.designDp).size(210.designDp).graphicsLayer {
                val scale = if (pressed) CANDY_GEM_BUTTON_PRESSED_SCALE else 1f
                scaleX = scale
                scaleY = scale
                // A button with nothing to do, such as an arrow at the end of its range, fades and stops responding.
                alpha = if (enabled) 1f else CANDY_DISABLED_ALPHA
            }
    ) {
        CandyLayer(R.drawable.start_setting, x = 0, y = 0, width = 210, height = 210)
        CandyLayer(R.drawable.start_setting_inner, x = 37, y = 27, width = 136, height = 136)
        CandyIcon(icon, x = 57, y = 44, size = 96)
        // The mount's disc, without the shadow round it, is what responds.
        Box(
            modifier =
                Modifier.offset(20.designDp, 10.designDp)
                    .size(170.designDp)
                    .clip(CircleShape)
                    .spatialHoverEffect()
                    .clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = contentDescription,
                        onClick = onClick,
                    )
                    .controllerHapticFeedback(interactionSource = interactionSource)
                    .semantics { this.contentDescription = contentDescription }
        )
    }
}

/**
 * A whole setting row of the settings panel that responds to a tap, [width] × [height] design pixels at
 * ([x], [y]), with its [content] drawn inside. A big target, as a setting needs to be at arm's length.
 */
@Composable
internal fun CandyPressableRow(
    onClick: () -> Unit,
    x: Number,
    y: Number,
    width: Number,
    height: Number,
    role: Role = Role.Switch,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier.offset(x.designDp, y.designDp)
                .size(width.designDp, height.designDp)
                .clip(RoundedCornerShape(CANDY_ROW_CORNER.designDp))
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = role,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource),
        content = content,
    )
}

/** The kit's setting rows' corner radius, in design pixels. */
private const val CANDY_ROW_CORNER = 40

/**
 * A setting's name on its row: the kit's display face in its violet ink, fitted to [maxWidth], and centred down
 * [height] design pixels from ([x], [y]).
 */
@Composable
internal fun CandyRowLabel(text: String, x: Number, y: Number, maxWidth: Number, height: Number) {
    val type = LocalCandyType.current
    Box(
        modifier = Modifier.offset(x.designDp, y.designDp).size(maxWidth.designDp, height.designDp),
        contentAlignment = Alignment.CenterStart,
    ) {
    Text(
        text = text,
        style =
            TextStyle(
                    fontFamily = type.display,
                    fontWeight = type.displayWeight,
                    fontSize = 52.designSp,
                    letterSpacing = (2f * type.spacingShare).designSp,
                )
                .fittedTo(text, maxWidth),
        color = CANDY_INK,
        maxLines = 1,
    )
    }
}

/** A single character on a numbered badge in place of its number, such as the language row's 文: white, outlined and on a lip in the badge's colour, centred across [width]. */
@Composable
internal fun CandyBadgeGlyph(glyph: String, x: Number, y: Number, width: Number, lip: Color, size: Number = 60) {
    CandyOutlinedText(
        text = glyph,
        style = TextStyle(fontFamily = NotoSansScFontFamily, fontWeight = FontWeight.Black, fontSize = size.designSp),
        fill = SolidColor(Color.White),
        outline = SolidColor(lip),
        outlineWidth = 4,
        lip = lip,
        lipDepth = 4,
        x = x,
        y = y,
        width = width,
    )
}

/**
 * An on/off switch, 200 × 96 design pixels at ([x], [y]): a pill, mint with ON while on and lilac with OFF
 * while off, the white knob at the right or the left. It only shows the state; the row it is on takes the tap.
 * The knob jumps rather than slides: an attachment panel doesn't run animations of its own reliably, and a knob
 * caught half-way would show the wrong state.
 */
@Composable
internal fun CandySwitch(on: Boolean, onText: String, offText: String, x: Number, y: Number) {
    val progress = if (on) 1f else 0f
    val shape = RoundedCornerShape(48.designDp)
    val type = LocalCandyType.current
    Box(
        modifier =
            Modifier.offset(x.designDp, y.designDp)
                .size(200.designDp, 96.designDp)
                .clip(shape)
                .background(Brush.verticalGradient(if (on) CANDY_SWITCH_ON else CANDY_SWITCH_OFF))
                .border(4.designDp, Color.White.copy(alpha = 0.9f), shape)
    ) {
        // The state in words, on the side the knob has left.
        Text(
            text = if (on) onText else offText,
            style =
                TextStyle(
                        fontFamily = type.caption,
                        fontWeight = type.captionWeight,
                        fontSize = 34.designSp,
                        letterSpacing = (2f * type.spacingShare).designSp,
                        textAlign = TextAlign.Center,
                    )
                    .fittedTo(if (on) onText else offText, 96),
            color = if (on) Color.White else CANDY_LABEL_COLOR,
            maxLines = 1,
            modifier = Modifier.offset((if (on) 6 else 90).designDp, 0.designDp).size(104.designDp, 96.designDp).wrapContentSize(),
        )
        Box(
            modifier =
                Modifier.offset((10 + 96 * progress).designDp, 10.designDp)
                    .size(76.designDp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEDE6FF))))
        )
    }
}

private val CANDY_SWITCH_ON = listOf(Color(0xFF6BE3C8), Color(0xFF1FB59B))
private val CANDY_SWITCH_OFF = listOf(Color(0xFFE6E0F7), Color(0xFFC8BEEA))

/** One option of a [CandySegments]: its text, and the face to draw it in when not the app language's. */
internal class CandySegment(val text: String, val font: FontFamily? = null, val weight: FontWeight? = null)

/**
 * A choice of one among [options], as a pill split into segments [segmentWidth] × 96 design pixels at
 * ([x], [y]). The [selected] one is filled and white-lettered; each takes its own tap.
 */
@Composable
internal fun CandySegments(options: List<CandySegment>, selected: Int, onSelect: (Int) -> Unit, x: Number, y: Number, segmentWidth: Number) {
    val shape = RoundedCornerShape(48.designDp)
    val type = LocalCandyType.current
    val width = segmentWidth.toFloat() * options.size
    Row(
        modifier =
            Modifier.offset(x.designDp, y.designDp)
                .size(width.designDp, 96.designDp)
                .clip(shape)
                .background(Brush.verticalGradient(CANDY_SWITCH_OFF))
                .border(4.designDp, Color.White.copy(alpha = 0.9f), shape)
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selected
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                modifier =
                    Modifier.size(segmentWidth.designDp, 96.designDp)
                        .padding(8.designDp)
                        .clip(RoundedCornerShape(40.designDp))
                        .background(if (isSelected) Brush.verticalGradient(CANDY_SWITCH_ON) else SolidColor(Color.Transparent))
                        .spatialHoverEffect()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.RadioButton,
                            onClick = { onSelect(index) },
                        )
                        .controllerHapticFeedback(interactionSource = interactionSource),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.text,
                    style =
                        TextStyle(
                                fontFamily = option.font ?: type.display,
                                fontWeight = option.weight ?: type.displayWeight,
                                fontSize = 38.designSp,
                            )
                            .fittedTo(option.text, segmentWidth.toFloat() - 40),
                    color = if (isSelected) Color.White else CANDY_INK,
                    maxLines = 1,
                )
            }
        }
    }
}
