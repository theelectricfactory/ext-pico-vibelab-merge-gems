package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.PI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The game's effects: the flat, glowing sprites from the design kit's FX sheet (sparkles, flame, burst, merge
 * ring, shards, glow orb), shown as billboards that turn to face the player.
 *
 * The kit says it plainly: flat vectors with one glow each, spawned as billboards, no lighting. Each sprite is
 * a plane with the kit's picture on an unlit, see-through material. [play] spawns one, animates it (grow, rise,
 * fade) and removes it; [sprite] makes one to keep, which the throw's arc and landing ring are built from, so
 * everything the player sees in the air belongs to the same family.
 *
 * Everything runs on the main thread. Textures and planes are loaded once per Stage, here, and shared.
 *
 * @param viewer where the player's head is, in the Stage's coordinates, or `null` before the first reading
 */
internal class Fx(
    private val scope: CoroutineScope,
    private val addEntity: (Entity) -> Unit,
    private val removeEntity: (Entity) -> Unit,
    private val viewer: () -> Vector3?,
) {
    /** One picture from the FX sheet: where it lives in `assets/`, and its width over its height. */
    enum class Sprite(val path: String, val aspect: Float) {
        SPARKLE_GOLD("fx/sparkle_gold.png", 1f),
        SPARKLE_WHITE("fx/sparkle_white.png", 1f),
        SPARKLE_PINK("fx/sparkle_pink.png", 1f),
        SPARKLE_CYAN("fx/sparkle_cyan.png", 1f),
        FLAME("fx/flame.png", 400f / 480f),
        BURST("fx/burst.png", 1f),
        MERGE_RING("fx/merge_ring.png", 1f),
        SHARDS("fx/gem_shards.png", 480f / 400f),
        GLOW_ORB("fx/glow_orb.png", 1f),
    }

    // Shared by every sprite, so they are made global: otherwise the SDK releases them along with the first
    // sprite that is destroyed, and the next one finds them closed. [release] closes them with the Stage.
    private val textures = Sprite.entries.associateWith { TextureResource.load(it.path).apply { toGlobal() } }

    /** One plane per picture, a unit tall and as wide as the picture's aspect; an entity's scale sizes it. */
    private val meshes = Sprite.entries.associateWith { MeshResource.createPlane(it.aspect, 1f).apply { toGlobal() } }

    /** Frees the shared textures and planes. Call once, when the Stage closes; no sprite may be made after. */
    fun release() {
        textures.values.forEach { it.close() }
        meshes.values.forEach { it.close() }
        glowTextures.values.forEach { it.close() }
        square.close()
    }

    /** A light drawn in code rather than taken from the FX sheet, in any colour: a dot, or a ring. */
    enum class Glow { DOT, RING }

    /** The glows drawn so far, by shape and colour, kept for the Stage like the sheet's pictures. */
    private val glowTextures = mutableMapOf<Pair<Glow, Int>, TextureResource>()

    /** A unit square, for the glows. */
    private val square = MeshResource.createPlane(1f, 1f).apply { toGlobal() }

    /**
     * A glow to keep, [height] meters across, in [color] (packed ARGB), not yet in the scene. It looks switched
     * on: a near-white core, the colour around it, and a short halo. Turn it toward the player with [face];
     * change its colour with [recolor].
     */
    fun glow(shape: Glow, color: Int, height: Float): Entity {
        val material =
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColorTexture(glowTexture(shape, color))
                setOpacity(1f)
                setDepthWrite(false)
            }
        return ModelEntity(square, material).apply {
            setName("Glow${shape.name}")
            components[TransformComponent::class.java]?.setScaleVector(Vector3(height))
        }
    }

    /** Gives a glow from [glow] another colour. */
    fun recolor(glow: Entity, shape: Glow, color: Int) {
        (glow.components[ModelComponent::class.java]?.materials?.firstOrNull() as? UnlitMaterial)
            ?.setBaseColorTexture(glowTexture(shape, color))
    }

    private fun glowTexture(shape: Glow, color: Int): TextureResource =
        glowTextures.getOrPut(shape to color) {
            TextureResource.create(drawGlow(shape, color)).apply { toGlobal() }
        }

    /**
     * Draws a glow: for a dot, a disc; for a ring, a band round the middle. Across it, from the centre line out:
     * near white, then the colour at full strength, then a halo fading to nothing, kept short so the shape stays
     * crisp rather than blurred.
     */
    private fun drawGlow(shape: Glow, color: Int): Bitmap {
        val size = if (shape == Glow.DOT) GLOW_DOT_PIXELS else GLOW_RING_PIXELS
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val core = AndroidColor.argb(255, mix(AndroidColor.red(color)), mix(AndroidColor.green(color)), mix(AndroidColor.blue(color)))
        val clear = color and 0x00FFFFFF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val c = size / 2f
        val canvas = Canvas(bitmap)
        if (shape == Glow.DOT) {
            // A solid disc with a crisp edge, the colour lightening a touch toward the middle.
            val radius = c * GLOW_DOT_RADIUS
            paint.shader = RadialGradient(c, c, radius, intArrayOf(core, color, color), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(c, c, radius, paint)
        } else {
            // The band's middle is at [GLOW_RING_RADIUS] of the half-width; it fades out on both sides.
            val r = c * GLOW_RING_RADIUS
            val half = c - r
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = half * 2f
            val stops = floatArrayOf(0f, 0.4f, 0.47f, 0.5f, 0.53f, 0.6f, 1f)
            val halo = AndroidColor.argb(120, AndroidColor.red(color), AndroidColor.green(color), AndroidColor.blue(color))
            paint.shader =
                RadialGradient(
                    c, c, c,
                    intArrayOf(clear, halo, color, core, color, halo, clear),
                    stops.map { 1f - 2f * half / c + it * 2f * half / c }.toFloatArray(),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawCircle(c, c, r, paint)
        }
        // An Android bitmap keeps its colours premultiplied by their alpha; the engine reads them as they are,
        // so the faint edge of the halo came out dark. Handed over unpremultiplied, it fades to the colour.
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
            setPremultiplied(false)
            setPixels(pixels, 0, size, 0, 0, size, size)
        }
    }

    /** A channel of a colour taken most of the way to white: the hot core of a light. */
    private fun mix(channel: Int) = channel + ((255 - channel) * GLOW_CORE_WHITENESS).toInt()

    /**
     * A sprite to keep, [height] meters tall, not yet in the scene. It has its own material, so its opacity can
     * be set alone with [setOpacity]. Turn it toward the player with [face].
     */
    fun sprite(kind: Sprite, height: Float): Entity {
        val material =
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColorTexture(textures.getValue(kind))
                setOpacity(1f)
                // A sprite is mostly empty halo. Writing depth would make that halo hide the bowl's glass
                // behind it, cutting a dark square round every ring and spark.
                setDepthWrite(false)
            }
        return ModelEntity(meshes.getValue(kind), material).apply {
            setName("Fx${kind.name}")
            components[TransformComponent::class.java]?.setScaleVector(Vector3(height))
        }
    }

    fun setOpacity(sprite: Entity, opacity: Float) {
        (sprite.components[ModelComponent::class.java]?.materials?.firstOrNull() as? UnlitMaterial)?.setOpacity(opacity)
    }

    /** Turns [sprite] to face the player, upright: a turn round the vertical, then a tilt up or down. */
    fun face(sprite: Entity) {
        val head = viewer() ?: return
        val transform = sprite.components[TransformComponent::class.java] ?: return
        val at = transform.position
        val dx = head.x - at.x
        val dy = head.y - at.y
        val dz = head.z - at.z
        val yaw = Quat(Vector3(0f, 1f, 0f), atan2(dx, dz))
        // Tilting +Z up toward +Y is a negative turn about +X.
        val pitch = Quat(Vector3(1f, 0f, 0f), -atan2(dy, hypot(dx, dz)))
        transform.setQuaternion(yaw * pitch)
    }

    /**
     * Shows [kind] at [at] for [millis]: it grows from [fromHeight] to [toHeight] meters, rises [rise] meters,
     * and fades out over its last [fadeFraction] of the time, then is removed. [spin] turns it in its own plane
     * that many full turns over its life.
     */
    fun play(
        kind: Sprite,
        at: Vector3,
        fromHeight: Float,
        toHeight: Float,
        millis: Long,
        rise: Float = 0f,
        fadeFraction: Float = 0.5f,
        spin: Float = 0f,
    ) {
        animate(sprite(kind, fromHeight), at, fromHeight, toHeight, millis, rise, fadeFraction, spin) {}
    }

    /**
     * Shows a picture drawn on the spot, such as a floating score, as a sprite like the others: [image] at
     * [at], [height] meters tall, popping in, rising [rise] meters and fading over [millis]. Its texture and
     * plane are its own, and are freed when it is done.
     */
    fun playImage(image: Bitmap, at: Vector3, height: Float, millis: Long, rise: Float) {
        val texture = TextureResource.create(image)
        val mesh = MeshResource.createPlane(image.width.toFloat() / image.height, 1f)
        val material =
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColorTexture(texture)
                setDepthWrite(false)
            }
        val sprite = ModelEntity(mesh, material).apply { setName("FxImage") }
        // A quick pop from 70% of its size, then it holds it while rising.
        animate(sprite, at, height * 0.7f, height, millis, rise, fadeFraction = 0.5f, spin = 0f, growFraction = 0.15f) {
            texture.close()
        }
    }

    /**
     * Shows a feedback card, [image] at [at], [height] meters tall, for [millis]: it pops in with a little
     * overshoot, holds, and fades out at the end. A sprite and not a panel, because a panel hides the bowl's
     * glass behind its whole rectangle, transparent corners and all. Returns a way to take it down early.
     */
    fun showCard(image: Bitmap, at: Vector3, height: Float, millis: Long): () -> Unit {
        val texture = TextureResource.create(image)
        val mesh = MeshResource.createPlane(image.width.toFloat() / image.height, 1f)
        val material =
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColorTexture(texture)
                setDepthWrite(false)
            }
        val card = ModelEntity(mesh, material).apply { setName("FxCard") }
        val transform = card.components[TransformComponent::class.java]
        transform?.setPosition(at)
        transform?.setScaleVector(Vector3(height * CARD_POP_FROM))
        setOpacity(card, 0f)
        addEntity(card)
        face(card)
        val job =
            scope.launch {
                try {
                    val start = System.nanoTime()
                    while (true) {
                        val elapsed = (System.nanoTime() - start) / 1_000_000f
                        // Ease out with an overshoot: past full size, then back.
                        val p = (elapsed / CARD_POP_MILLIS).coerceAtMost(1f) - 1f
                        val popped = 1f + CARD_OVERSHOOT_C3 * p * p * p + CARD_OVERSHOOT_C1 * p * p
                        transform?.setScaleVector(Vector3(height * (CARD_POP_FROM + (1f - CARD_POP_FROM) * popped)))
                        val fading = ((millis - elapsed) / CARD_FADE_MILLIS).coerceIn(0f, 1f)
                        setOpacity(card, minOf(popped.coerceIn(0f, 1f), fading))
                        face(card)
                        if (elapsed >= millis) break
                        delay(FRAME_MILLIS)
                    }
                } finally {
                    removeEntity(card)
                    card.destroy()
                    texture.close()
                }
            }
        return { job.cancel() }
    }

    /**
     * Runs one effect: puts [sprite] at [at] and, over [millis], grows it from [fromHeight] to [toHeight] in
     * the first [growFraction] of the time, rises it [rise], spins it [spin] turns and fades it over the last
     * [fadeFraction], then removes it and calls [onDone].
     */
    private fun animate(
        sprite: Entity,
        at: Vector3,
        fromHeight: Float,
        toHeight: Float,
        millis: Long,
        rise: Float,
        fadeFraction: Float,
        spin: Float,
        growFraction: Float = 1f,
        onDone: () -> Unit,
    ) {
        val transform = sprite.components[TransformComponent::class.java] ?: return
        transform.setPosition(at)
        transform.setScaleVector(Vector3(fromHeight))
        addEntity(sprite)
        face(sprite)
        scope.launch {
            val start = System.nanoTime()
            while (true) {
                val t = ((System.nanoTime() - start) / 1_000_000f / millis).coerceAtMost(1f)
                // Ease out: quick at first, settling at the end.
                val eased = sin(t * PI.toFloat() / 2)
                transform.setPosition(Vector3(at.x, at.y + rise * eased, at.z))
                val grown = sin((t / growFraction).coerceAtMost(1f) * PI.toFloat() / 2)
                transform.setScaleVector(Vector3(fromHeight + (toHeight - fromHeight) * grown))
                face(sprite)
                if (spin != 0f) {
                    val turned = transform.quaternion * Quat(Vector3(0f, 0f, 1f), spin * 2 * PI.toFloat() * t)
                    transform.setQuaternion(turned)
                }
                val fadeStart = 1f - fadeFraction
                setOpacity(sprite, if (t < fadeStart) 1f else 1f - (t - fadeStart) / fadeFraction)
                if (t >= 1f) break
                delay(FRAME_MILLIS)
            }
            removeEntity(sprite)
            sprite.destroy()
            onDone()
        }
    }

    /** Two gems became one at [at]: the ring spreads out from where they met, with a sparkle. */
    fun merge(at: Vector3) {
        play(Sprite.MERGE_RING, at, fromHeight = 0.04f, toHeight = 0.16f, millis = 550, fadeFraction = 0.6f)
        play(Sprite.SPARKLE_WHITE, lift(at, 0.04f), fromHeight = 0.02f, toHeight = 0.06f, millis = 500, rise = 0.04f)
    }

    /** A combo is on fire. */
    fun flame(at: Vector3) {
        play(Sprite.FLAME, lift(at, 0.03f), fromHeight = 0.03f, toHeight = 0.08f, millis = 700, rise = 0.08f)
    }

    /** Something big: two diamonds, a new record. */
    fun burst(at: Vector3) {
        play(Sprite.BURST, at, fromHeight = 0.05f, toHeight = 0.26f, millis = 800, fadeFraction = 0.55f, spin = 0.15f)
        play(Sprite.SPARKLE_GOLD, lift(at, 0.06f), fromHeight = 0.03f, toHeight = 0.08f, millis = 700, rise = 0.06f)
        play(Sprite.SPARKLE_PINK, lift(at, -0.03f), fromHeight = 0.02f, toHeight = 0.06f, millis = 650, rise = 0.05f)
    }

    /** A new gem has turned up. */
    fun sparkles(at: Vector3) {
        play(Sprite.SPARKLE_CYAN, lift(at, 0.03f), fromHeight = 0.02f, toHeight = 0.07f, millis = 650, rise = 0.05f)
        play(Sprite.SPARKLE_GOLD, lift(at, -0.02f), fromHeight = 0.02f, toHeight = 0.05f, millis = 600, rise = 0.04f)
    }

    /**
     * A glint on a gem [width] meters wide centred at [at]: a small white sparkle popping up and out on its
     * surface, quick, as light catches a facet.
     */
    fun glint(at: Vector3, width: Float, random: kotlin.random.Random) {
        val spread = width * GLINT_SPREAD
        val spot = Vector3(
            at.x + (random.nextFloat() - 0.5f) * spread,
            at.y + width * GLINT_LIFT + (random.nextFloat() - 0.5f) * spread * 0.5f,
            at.z + (random.nextFloat() - 0.5f) * spread,
        )
        val size = width * GLINT_SIZE
        play(Sprite.SPARKLE_WHITE, spot, fromHeight = size * 0.3f, toHeight = size, millis = GLINT_MILLIS, fadeFraction = 0.6f, spin = 0.25f)
    }

    /** A gem left the bowl and broke. */
    fun shards(at: Vector3) {
        play(Sprite.SHARDS, at, fromHeight = 0.06f, toHeight = 0.16f, millis = 650, rise = 0.03f, fadeFraction = 0.6f)
    }

    private fun lift(at: Vector3, by: Float) = Vector3(at.x, at.y + by, at.z)

    private companion object {
        /** About one frame at the headset's rate. */
        const val FRAME_MILLIS = 16L

        /** The glows' pictures, in pixels across, and where a ring's band runs, as a share of the half-width. */
        const val GLOW_DOT_PIXELS = 64
        const val GLOW_RING_PIXELS = 256
        const val GLOW_RING_RADIUS = 0.86f

        /** A dot's disc fills its picture but for an anti-aliased pixel or two at the edge. */
        const val GLOW_DOT_RADIUS = 0.94f

        /**
         * How far toward white a glow's core goes: a touch, so the light reads as lit but keeps the same colour
         * from its middle to its edge, the colour of the flower's ring.
         */
        const val GLOW_CORE_WHITENESS = 0.2f

        /** A glint: its size and how far it strays from the gem's centre, as shares of the gem's width; and how long it lasts. */
        const val GLINT_SIZE = 0.6f
        const val GLINT_SPREAD = 0.6f
        const val GLINT_LIFT = 0.2f
        const val GLINT_MILLIS = 420L

        /** A card pops in from this share of its size, over this long, and fades out over its last stretch. */
        const val CARD_POP_FROM = 0.6f
        const val CARD_POP_MILLIS = 350f
        const val CARD_FADE_MILLIS = 220f

        /** The usual "back" easing's constants: how far past full size the pop goes. */
        const val CARD_OVERSHOOT_C1 = 1.70158f
        const val CARD_OVERSHOOT_C3 = CARD_OVERSHOOT_C1 + 1f
    }
}
