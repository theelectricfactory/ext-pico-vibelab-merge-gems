package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Lives in `app/src/main/assets/models/`: the 3D "Merge Gems" title, letters, gems and sparkles, with one
 * animation, `Intro`, that builds it up from nothing in about 5.4 s. Before the animation every piece is at
 * scale 0, so the title only shows once it plays. Finished, it is about 1.7 units across and 1 tall.
 *
 * The file is the artist's export with two changes. The shine sweep's morph targets are taken out: the SDK
 * can't bind them (they took 3.3 MB and only logged errors). And every node is given an explicit identity
 * rotation: glTF lets a node leave it out, but in an animated model the SDK then fills in an unnormalised
 * quaternion, which drew the letters, the only pieces with no rotation keys, at half their width and height.
 */
private const val TITLE_MODEL = "asset://models/MergeGems_Logo_v17_anim.glb"

/** The finished title's width in the file's units, measured from its last frame. */
private const val TITLE_MODEL_WIDTH = 1.7f

/** How far the finished title's centre sits above the file's origin, in the file's units. */
private const val TITLE_MODEL_CENTRE_Y = 0.045f

/** Loads the title, [width] meters across. Its position is the centre of the finished title. */
internal suspend fun loadTitle(width: Float): Entity {
    val scale = width / TITLE_MODEL_WIDTH
    val model =
        Entity.loadSuspend(TITLE_MODEL).apply {
            components[TransformComponent::class.java]?.apply {
                setScaleVector(Vector3(scale))
                setPosition(Vector3(0f, -TITLE_MODEL_CENTRE_Y * scale, 0f))
            }
        }
    return Entity().apply {
        setName("Title")
        addChild(model)
    }
}

/**
 * Plays the title's `Intro` once and returns once it is built, holding it on its last frame, since the engine
 * would loop it. Close the returned controller when the title goes away; `null` if the model carried no
 * animation.
 */
internal suspend fun Entity.playIntro(): AnimationPlaybackController? {
    val holder = findAnimated()
    if (holder == null) {
        Log.w(TAG, "the title has no animation; it stays hidden")
        return null
    }
    val intro = holder.getAnimationResources().first()
    val controller = holder.playAnimation(intro)
    val duration = controller.getDuration()
    while (controller.valid && controller.getTime() < duration - INTRO_HOLD_BEFORE_END) delay(FRAME_MILLIS)
    if (controller.valid) {
        // The intro loops, and this loop can be late by seconds while the rest of the scene loads on the main
        // thread; by then it may be well into another pass, every piece caught mid-pop. So it is put back on
        // its last frame, whenever the end was noticed, and held there at speed 0: a paused animation ignores
        // a new time and stays on the frame it was paused at.
        controller.setSpeed(0f)
        controller.setTime(duration - INTRO_HOLD_BEFORE_END)
    }
    return controller
}

/**
 * The title, made of the gems' stuff: the `TitleShine` shader graph (Spatial Editor, `editor-asset`, material
 * [MATERIAL_PATH]) on its gems, letter faces and sparkles. It is the gems' stone with the title's own painted colours
 * (its atlas) for a body: fire inside, the sky and the studio lights mirrored at the edges, sharp glints. All of it is
 * looked up along the view, so it shifts as the player moves; and the lights also follow where the head looks
 * ([lookAt]), so turning the head slides the highlights over the title. The letters' sides keep their own material: a
 * plain extrusion.
 *
 * One material per kind of piece, shared by every piece of that kind: the gems are the most mirror-like and fiery,
 * the letters the least, so the word stays easy to read. [dress] puts them on the title.
 */
internal class TitleShine private constructor(private val looks: Map<String, ShaderGraphMaterial>) {
    private val artSet = mutableSetOf<ShaderGraphMaterial>()

    /** Swaps the shine onto every piece of [title] whose artist's material is one of [LOOKS]; returns how many. */
    fun dress(title: Entity): Int {
        var dressed = 0
        title.forEachModel { model ->
            for (i in 0 until model.materials.size) {
                val original = model.materials[i] as? PhysicallyBasedMaterial ?: continue
                val shine = looks[original.getName()] ?: continue
                // The atlas is the same image on every kind of piece; each look takes it from the first one it meets.
                if (artSet.add(shine)) shine.setParameter(ART, original.getEmissiveTexture().apply { toGlobal() })
                model.materials[i] = shine
                dressed++
            }
        }
        if (dressed == 0) Log.w(TAG, "no title material matched the shine; the title keeps its own look")
        return dressed
    }

    /** Where the head looks, a unit direction in the Stage's space; the lights in the title follow it. */
    fun lookAt(forward: Vector3) {
        for (material in looks.values) material.setParameter(HEAD_FORWARD, forward)
    }

    private class Look(val reflect: Float, val fire: Float, val glintGrain: Float, val glintThreshold: Float, val glint: Float)

    companion object {
        private const val BUNDLE = "asset://editor-asset.bundle"
        private const val MATERIAL_PATH = "Scenes/TitleShine/Root/Cube/DefaultMaterial"

        /** The shader's parameters, named as in the graph. */
        private const val ART = "Art"
        private const val HEAD_FORWARD = "HeadForward"

        /**
         * Each kind of piece, by the artist's material name: how much it mirrors at the edges, how much fire, and its
         * glints (grain per meter, threshold: higher is fewer, brightness).
         */
        private val LOOKS =
            mapOf(
                "Logo_Gem" to Look(reflect = 0.5f, fire = 0.9f, glintGrain = 90f, glintThreshold = 0.5f, glint = 2.4f),
                "Logo_Face" to Look(reflect = 0.4f, fire = 0.35f, glintGrain = 70f, glintThreshold = 0.62f, glint = 1.4f),
                "Logo_Sparkle" to Look(reflect = 0.5f, fire = 0.8f, glintGrain = 55f, glintThreshold = 0.48f, glint = 2.4f),
            )

        /** Loads one shine per kind of piece from the Editor's bundle, or null if the graph can't be loaded. */
        suspend fun load(): TitleShine? =
            try {
                val bundle = withContext(Dispatchers.IO) { AssetBundle.load(BUNDLE) }
                val looks =
                    LOOKS.mapValues { (_, look) ->
                        ShaderGraphMaterial.loadFromAssetBundle(bundle, MATERIAL_PATH).apply {
                            toGlobal() // shared by every piece of its kind, for as long as the title is shown
                            setParameter("ReflectStrength", look.reflect)
                            setParameter("FireStrength", look.fire)
                            setParameter("GlintScale", look.glintGrain)
                            setParameter("GlintThreshold", look.glintThreshold)
                            setParameter("GlintStrength", look.glint)
                        }
                    }
                bundle.close()
                TitleShine(looks)
            } catch (e: Exception) {
                Log.w(TAG, "TitleShine shader unavailable; the title keeps its own look", e)
                null
            }
    }
}

/** Every model component on this entity and under it. */
private fun Entity.forEachModel(action: (ModelComponent) -> Unit) {
    components[ModelComponent::class.java]?.let(action)
    getChildren().forEach { it.forEachModel(action) }
}

/** This entity or the first one under it that carries an animation. */
private fun Entity.findAnimated(): Entity? =
    if (getAnimationResources().isNotEmpty()) this else getChildren().firstNotNullOfOrNull { it.findAnimated() }

/** How long before its end the intro is held: a hair, since right at the end it would wrap round to the start. */
private const val INTRO_HOLD_BEFORE_END = 0.001f

private const val FRAME_MILLIS = 16L

private const val TAG = "Title"
