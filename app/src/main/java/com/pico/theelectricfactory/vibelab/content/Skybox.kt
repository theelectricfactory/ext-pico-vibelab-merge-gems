package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.math.Color3
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The gradient sky: a sphere [RADIUS] across round the player, seen from inside, in the game's own colours, from the
 * title's deep violet overhead, through its pinks to a pale glow at the horizon, down to the score's blues underfoot.
 *
 * The Stage is mixed, so the room shows through wherever there is nothing; the sky, when it is on, is something
 * everywhere, and hides the room. It is turned on and off in the settings, and is off until the player turns it on.
 *
 * It is drawn by the `SkyReveal` shader graph, authored in Spatial Editor (`editor-asset`, material
 * [MATERIAL_PATH]): unlit, so its colours are exactly the ones drawn, whatever the room's light. It doesn't fade: it
 * paints itself across the sphere from the direction the player faces ([origin]), behind a glowing, wavering edge,
 * as [reveal] goes from 0 to 1, and wipes itself away the same way back. Only what the edge has passed is drawn.
 *
 * Its colours are this file's: the gradient below, handed to the shader as its `SkyGradient` texture. The colour
 * changes only from overhead to underfoot, so the sphere's seam and its poles can't show, and the stops run into each
 * other smoothly, with no band where one meets the next. The SDK's sphere lays its texture's width from pole to pole,
 * underfoot on the left, and its height round the horizon: so the gradient runs across the texture, reversed.
 *
 * The shader is costly: it runs on every pixel of the view, noise and all. So it draws the sky only while it paints
 * itself in or wipes itself away; once it is all there, a plain unlit material showing the same texture takes over,
 * the same picture at a fraction of the cost.
 *
 * [entity] starts disabled; add it to the scene once. [release] frees the texture and the mesh.
 */
internal class Skybox(private val material: ShaderGraphMaterial) {
    private val texture = TextureResource.create(gradientBitmap()).apply { toGlobal() }
    private val mesh = MeshResource.createSphere(RADIUS).apply { toGlobal() }

    init {
        // Both materials take turns on the sphere, and one taken off is closed unless it is global.
        material.toGlobal()
        material.setParameter(GRADIENT, texture)
        material.setParameter(REVEAL, 0f)
        // The edge: a thin line of the title's hot pink, wavering with fine noise as it sweeps round.
        material.setParameter(GLOW_COLOR, EDGE_COLOR)
        material.setParameter(GLOW_WIDTH, EDGE_WIDTH)
        material.setParameter(GLOW_INTENSITY, EDGE_INTENSITY)
        material.setParameter(EDGE_NOISE, EDGE_WAVER)
        material.setParameter(NOISE_SCALE, EDGE_GRAIN)
    }

    /** The finished sky: the same gradient, unlit, seen from inside, with nothing to compute. */
    private val plain =
        UnlitMaterial.create().apply {
            setBaseColorTexture(texture)
            setCullingMode(MaterialCullingMode.FRONT)
            setApplyToneMapping(false)
            toGlobal()
        }

    /** Whether the plain material is on, rather than the shader. */
    private var showingPlain = false

    val entity: Entity =
        ModelEntity(mesh, material).apply {
            setName(NAME)
            enabled = false
        }

    /**
     * How much of the sky is drawn: none at 0, all of it at 1. The edge goes round the sphere evenly: at half way it
     * has gone a quarter of the way round in every direction, and so on. (The shader measures how far a point is from
     * the start as (1 - cos θ) / 2, which grows slowly near the start and the far side; left as it is, the edge would
     * rush out at first and crawl at the end.)
     */
    var reveal: Float = 0f
        set(value) {
            field = value
            usePlain(value >= 1f)
            val farOut = (1f - cos(PI.toFloat() * value)) / 2f
            // Just short of the first point at 0, just past the last at 1, whatever the edge's waver.
            val front = farOut * (1f + 2 * EDGE_REACH) - EDGE_REACH * (1f - value)
            material.setParameter(REVEAL, (front + SHADER_FRONT_OFFSET) / SHADER_FRONT_SCALE)
        }

    private fun usePlain(plainNow: Boolean) {
        if (plainNow == showingPlain) return
        showingPlain = plainNow
        entity.components[ModelComponent::class.java]?.materials?.set(0, if (plainNow) plain else material)
    }

    /** Where on the sphere the sky starts painting, and where it wipes back to: a direction from its centre. */
    fun origin(direction: Vector3) {
        material.setParameter(ORIGIN, direction)
    }

    fun release() {
        texture.close()
        mesh.close()
    }

    companion object {
        const val NAME = "GradientSky"

        /** Far beyond everything in the game, and near enough to be well inside what the headset draws. */
        const val RADIUS = 40f

        /** Where the shader graph lives in the Editor's bundle. */
        private const val BUNDLE = "asset://editor-asset.bundle"
        private const val MATERIAL_PATH = "Scenes/SkyReveal/Root/Cube/DefaultMaterial"

        /** The shader's parameters, named as in the graph. */
        private const val REVEAL = "Reveal"
        private const val ORIGIN = "Origin"
        private const val GRADIENT = "SkyGradient"
        private const val GLOW_COLOR = "GlowColor"
        private const val GLOW_WIDTH = "GlowWidth"
        private const val GLOW_INTENSITY = "GlowIntensity"
        private const val EDGE_NOISE = "EdgeNoise"
        private const val NOISE_SCALE = "NoiseScale"

        /**
         * The edge's look. Its width and waver are shares of the way round from where the sky starts (0) to the far
         * side (1); its grain is how many waves fit round the sphere. The colour is the title outline's hot pink,
         * added onto the sky, so it glows brightest where the sky is darkest.
         */
        private val EDGE_COLOR = Color3(0.94f, 0.29f, 0.84f)
        private const val EDGE_WIDTH = 0.018f
        private const val EDGE_INTENSITY = 1.1f
        private const val EDGE_WAVER = 0.035f
        private const val EDGE_GRAIN = 9f

        /** How far beyond the edge's waver the front starts and ends, so nothing shows at 0 and nothing's missing at 1. */
        private const val EDGE_REACH = 0.06f

        /** The graph's own mapping of `Reveal` to its front: front = Reveal × 1.2 − 0.1. */
        private const val SHADER_FRONT_SCALE = 1.2f
        private const val SHADER_FRONT_OFFSET = 0.1f

        /** Loads the sky's shader graph from the Editor's bundle, off the main thread. */
        suspend fun loadMaterial(): ShaderGraphMaterial {
            val bundle = withContext(Dispatchers.IO) { AssetBundle.load(BUNDLE) }
            return ShaderGraphMaterial.loadFromAssetBundle(bundle, MATERIAL_PATH).also { bundle.close() }
        }
    }
}

/**
 * The sky's colours, overhead (0) to underfoot (1), from the design kit: the title's ink and violets, the outline's
 * hot pink, the panels' pink and blush at the horizon, then the ice, sky blue and deep blue of the score.
 */
private val SKY_STOPS =
    listOf(
        0.00f to 0xFF2A1866.toInt(), // CANDY_INK, a shade deeper overhead
        0.18f to 0xFF3B2380.toInt(), // CANDY_INK
        0.33f to 0xFF6A25D6.toInt(), // the title's violet lip
        0.43f to 0xFFB23BEA.toInt(), // the title outline's violet
        0.48f to 0xFFF04BD6.toInt(), // the title outline's hot pink
        0.50f to 0xFFFFB8E8.toInt(), // CANDY_PINK, at the horizon
        0.52f to 0xFFFFE6F6.toInt(), // the title's blush, just under it
        0.58f to 0xFFDDF8FF.toInt(), // the title's ice
        0.72f to 0xFF4CC4F5.toInt(), // the score's sky blue
        1.00f to 0xFF2A7FDE.toInt(), // the score's deep blue
    )

/** The gradient across [SKY_STEPS] pixels, underfoot to overhead, repeated on [SKY_REPEATS] identical rows. */
private fun gradientBitmap(): Bitmap {
    val line = smoothColumn(SKY_STEPS).reversedArray().map { it.dimmed(SKY_BRIGHTNESS) }.toIntArray()
    val pixels = IntArray(SKY_STEPS * SKY_REPEATS) { line[it % SKY_STEPS] }
    return Bitmap.createBitmap(pixels, SKY_STEPS, SKY_REPEATS, Bitmap.Config.ARGB_8888)
}

/**
 * The stops interpolated row by row, then softened along the column so each stop's corner rounds into the next
 * instead of showing as a line across the sky. Ends are held at their colours, so the poles stay even.
 */
private fun smoothColumn(rows: Int): IntArray {
    val channels = Array(3) { FloatArray(rows) }
    for (row in 0 until rows) {
        val t = row / (rows - 1f)
        val upper = SKY_STOPS.indexOfLast { it.first <= t }.coerceAtMost(SKY_STOPS.size - 2)
        val (t0, c0) = SKY_STOPS[upper]
        val (t1, c1) = SKY_STOPS[upper + 1]
        val share = ((t - t0) / (t1 - t0)).coerceIn(0f, 1f)
        for (k in 0..2) {
            val shift = 16 - 8 * k
            val a = (c0 shr shift and 0xFF).toFloat()
            val b = (c1 shr shift and 0xFF).toFloat()
            channels[k][row] = a + (b - a) * share
        }
    }
    val sigma = rows * SKY_SOFTNESS
    val radius = (sigma * 3).roundToInt()
    val weights = FloatArray(2 * radius + 1) { exp(-((it - radius) * (it - radius)) / (2 * sigma * sigma)) }
    return IntArray(rows) { row ->
        var r = 0f
        var g = 0f
        var b = 0f
        var total = 0f
        for (i in -radius..radius) {
            val at = (row + i).coerceIn(0, rows - 1)
            val w = weights[i + radius]
            r += channels[0][at] * w
            g += channels[1][at] * w
            b += channels[2][at] * w
            total += w
        }
        (0xFF shl 24) or ((r / total).roundToInt() shl 16) or ((g / total).roundToInt() shl 8) or (b / total).roundToInt()
    }
}

/** How bright the sky is drawn, as a share of the kit's colours: a touch dimmer, so it doesn't glare all round. */
private const val SKY_BRIGHTNESS = 0.88f

/** This opaque colour with each channel scaled by [factor]. */
private fun Int.dimmed(factor: Float): Int {
    val r = ((this shr 16 and 0xFF) * factor).roundToInt()
    val g = ((this shr 8 and 0xFF) * factor).roundToInt()
    val b = ((this and 0xFF) * factor).roundToInt()
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/** Fine enough that no step between two pixels shows across a 40 m sphere. */
private const val SKY_STEPS = 1024

/** The rows are all alike; a few, so the texture isn't a single-pixel strip. */
private const val SKY_REPEATS = 8

/** How far each stop's corner is softened, as a share of the sky's height. */
private const val SKY_SOFTNESS = 0.02f
