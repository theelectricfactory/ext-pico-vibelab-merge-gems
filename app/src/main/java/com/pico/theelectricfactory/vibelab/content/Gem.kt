package com.pico.theelectricfactory.vibelab.content

import android.graphics.Color as AndroidColor
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.RigidBodyComponent
import com.pico.spatial.core.ecs.TransformComponent
import android.util.Log
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.simulation.CollisionDetectionMode
import com.pico.spatial.core.ecs.simulation.CollisionFilter
import com.pico.spatial.core.ecs.simulation.CollisionInfoDetailLevel
import com.pico.spatial.core.ecs.simulation.CollisionResponseMode
import com.pico.spatial.core.ecs.simulation.MassProperties
import com.pico.spatial.core.ecs.simulation.RigidBodyMode
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.GemTier

/**
 * Each tier's stone, in `app/src/main/assets/models/`: one cut per tier, numbered in the order the tiers merge up,
 * and the brilliant-cut diamond for the last. Only their shapes are used: the files carry no material, the look is
 * the tier's (see [GemModel]). The new cuts carry their facets in their geometry; the diamond's come from
 * [GEM_FACETS] too. Each is measured when it loads, so a file can change shape without anything else changing.
 */
private val GEM_MODELS =
    mapOf(
        GemTier.ROSE_QUARTZ to "gem_01",
        GemTier.CITRINE to "gem_02",
        GemTier.TOPAZ to "gem_03",
        GemTier.SAPPHIRE to "gem_04",
        GemTier.EMERALD to "gem_05",
        GemTier.RUBY to "gem_06",
        GemTier.AMETHYST to "gem_07",
        GemTier.DIAMOND to "gem_diamond",
    )

private fun modelPath(file: String) = "asset://models/$file.glb"

/** The stones' shader graph, in the Editor's bundle. */
private const val STONE_BUNDLE = "asset://editor-asset.bundle"
private const val STONE_MATERIAL = "Scenes/GemStone/Root/Cube/DefaultMaterial"

/** How small the warm-up stones are drawn: well under a pixel, so they compile without being seen. */
private const val WARM_UP_SCALE = 0.0005f

private const val TAG = "Gem"

/**
 * The facets each tier tints with its own colour: the model's own sparkle texture, made grey so it doesn't
 * cast blue over every gem, with its mid tones pushed down a little so the facets stand apart, and its darkest
 * kept at 55%, so even the deepest facets stay a clear tone of the gem, never black.
 */
private const val GEM_FACETS = "models/gem_facets.jpg"

/**
 * Each tier's shape and the sparkle texture, loaded once per Stage and shared by every gem of the tier, and the
 * cut-stone shader each tier is drawn with.
 *
 * Gems are created and destroyed constantly during play (every throw spawns one, every merge replaces two),
 * so the files are read once. They are made global, or the SDK would release them with the first gem destroyed;
 * [release] frees them when the Stage closes.
 *
 * A gem's [GemTier.sizeMeters] is its largest dimension, whatever its cut: a tall cut stands that tall, a wide one
 * spans that wide. Each shape is centred on the gem's origin by its bounding box, so the collider, a box the shape's
 * size, sits round it even where the file's own origin is off to one side.
 *
 * The stones are drawn by the `GemStone` shader graph (`editor-asset`, scene `GemStone`): the tier's colour through the facets, a rainbow fire where the light refracted
 * inside finds the studio lights, a mirror of the sky's gradient at grazing angles, and glints that come and go as
 * the head moves. One material per tier, shared by every gem of it. If the shader can't be loaded the gems fall back
 * to the plain material below, so the game never goes without them.
 */
internal class GemModel private constructor(
    private val shapes: Map<GemTier, Shape>,
    private val sparkle: TextureResource,
    private val stones: Map<GemTier, ShaderGraphMaterial>,
) {
    /**
     * A gem of [tier]: the stone as wide as the tier's size, solid, in the tier's colours. Being opaque, it draws
     * before the bowl's glass and shows through it.
     *
     * The look sits on a child scaled to size, and the root stays unscaled for the physics added later, so
     * the collider is sized in meters whatever the engine does with a scaled entity.
     */
    fun create(tier: GemTier): Entity {
        val shape = shapes.getValue(tier)
        val scale = tier.sizeMeters / shape.largest
        val look =
            ModelEntity(shape.mesh, stones[tier] ?: plainMaterial(tier)).apply {
                setName("${tier.name}Look")
                components[TransformComponent::class.java]?.apply {
                    setScaleVector(Vector3(scale))
                    setPosition(Vector3(-shape.centre.x * scale, -shape.centre.y * scale, -shape.centre.z * scale))
                }
            }
        return Entity().apply {
            setName(tier.name)
            addChild(look)
        }
    }

    /**
     * Every tier's stone drawn once, too small to see, at [at]: a shader graph is compiled the first time it is
     * drawn, which would hitch the frame each tier first turns up in. Add it to the scene where it is in view, and
     * remove it after a second or two.
     */
    fun warmUp(at: Vector3): Entity =
        Entity().apply {
            setName("GemWarmUp")
            components[TransformComponent::class.java]?.setPosition(at)
            for ((tier, material) in stones) {
                addChild(
                    ModelEntity(shapes.getValue(tier).mesh, material).apply {
                        components[TransformComponent::class.java]?.setScaleVector(Vector3(WARM_UP_SCALE))
                    }
                )
            }
        }

    /** The look a gem falls back to if the shader graph isn't there: the tier's colour, its facets lit from inside. */
    private fun plainMaterial(tier: GemTier): PhysicallyBasedMaterial {
        val colour = jewelTone(tier.colorHex)
        val light = AndroidColor.valueOf(tier.lightColor)
        return PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                // The texture is grey: the tint gives the colour, the texture the facets.
                setBaseColorTexture(sparkle)
                setBaseColor(colour)
                // The same facets light up from inside in the gem's bright colour: the pale ones glow, the dark ones
                // stay deep, like light caught inside a cut stone.
                setEmissiveTexture(sparkle)
                setEmissiveColor(Color4(light.red() * GEM_GLOW, light.green() * GEM_GLOW, light.blue() * GEM_GLOW, 1f))
                setMetallic(GEM_METALLIC)
                setRoughness(GEM_ROUGHNESS)
            }
    }

    /** Frees the shared meshes and texture. Call once, when the Stage closes; no gem may be made after. */
    fun release() {
        shapes.values.forEach { it.mesh.close() }
        sparkle.close()
    }

    /** One tier's mesh, with its bounding box's centre and size in the file's own units. */
    private class Shape(val mesh: MeshResource, val centre: Vector3, val size: Vector3) {
        val largest = maxOf(size.x, size.y, size.z)
    }

    companion object {
        /**
         * Reads each tier's mesh and measures it, the facet texture, and each tier's stone shader; the loaded
         * entities themselves are thrown away.
         */
        suspend fun load(): GemModel {
            val shapes =
                GEM_MODELS.mapValues { (tier, file) ->
                    val loaded = Entity.loadSuspend(modelPath(file))
                    val mesh = (loaded.findModel() ?: error("$file has no mesh")).mesh.apply { toGlobal() }
                    val box = mesh.getBoundingBox()
                    loaded.destroy()
                    Shape(mesh, box.center, box.size).also { shape ->
                        val scale = tier.sizeMeters / shape.largest
                        measured[tier] = Vector3(shape.size.x * scale, shape.size.y * scale, shape.size.z * scale)
                    }
                }
            val texture = TextureResource.load(GEM_FACETS)
            return GemModel(shapes, texture.apply { toGlobal() }, loadStones())
        }

        /** One stone material per tier, in its colours; none if the shader graph can't be loaded. */
        /**
         * The stone's look, over the graph's defaults: a few large glints rather than a fine dust of them, and the
         * mirror held back so the pavilion keeps its colour instead of washing out to white.
         */
        private val STONE_LOOK =
            listOf(
                "GlintScale" to 16f,
                "GlintThreshold" to 0.56f,
                "GlintStrength" to 2.6f,
                "ReflectStrength" to 0.6f,
            )

        private suspend fun loadStones(): Map<GemTier, ShaderGraphMaterial> =
            try {
                val bundle = withContext(Dispatchers.IO) { AssetBundle.load(STONE_BUNDLE) }
                val stones =
                    GemTier.entries.associateWith { tier ->
                        ShaderGraphMaterial.loadFromAssetBundle(bundle, STONE_MATERIAL).apply {
                            toGlobal() // shared by every gem of the tier; outlives any one of them
                            setParameter("GemColor", jewelTone(tier.colorHex).rgb())
                            setParameter("GemLight", Color4.fromSRGBHex("0x%06xff".format(tier.lightColor and 0xFFFFFF)).rgb())
                            STONE_LOOK.forEach { (name, value) -> setParameter(name, value) }
                            // The new cuts' facets are in their geometry, shaded by which way each face points; the
                            // diamond's are in the facet texture, laid out for its own UVs.
                            setParameter("FacetMix", if (tier == GemTier.DIAMOND) 0f else 1f)
                        }
                    }
                bundle.close()
                stones
            } catch (e: Exception) {
                Log.w(TAG, "GemStone shader unavailable, gems use their plain material", e)
                emptyMap()
            }

        private fun Color4.rgb() = Color3(red, green, blue)

        private fun Entity.findModel(): ModelComponent? =
            components[ModelComponent::class.java] ?: getChildren().firstNotNullOfOrNull { it.findModel() }

        /**
         * The kit's colour [hex] as a jewel: more saturated and a little darker. The kit's tones are the middle
         * of soft, flat artwork; lit and shaded in the room they read as pastel.
         */
        private fun jewelTone(hex: String): Color4 {
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(AndroidColor.parseColor("#$hex"), hsv)
            hsv[1] = (hsv[1] * JEWEL_SATURATION + JEWEL_SATURATION_LIFT).coerceAtMost(1f)
            hsv[2] *= JEWEL_VALUE
            val rgb = AndroidColor.HSVToColor(hsv)
            return Color4.fromSRGBHex("0x%06xff".format(rgb and 0xFFFFFF))
        }
    }
}

/**
 * The colour of the lights that go with a gem of this tier (the aiming arc, the landing ring, the ring under it
 * on the flower), as a packed ARGB int: the kit's colour at full saturation and brightness, so it reads as lit.
 */
internal val GemTier.lightColor: Int
    get() {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(AndroidColor.parseColor("#$colorHex"), hsv)
        hsv[1] = (hsv[1] * LIGHT_SATURATION + LIGHT_SATURATION_LIFT).coerceAtMost(1f)
        hsv[2] = 1f
        return AndroidColor.HSVToColor(hsv)
    }

/**
 * How a kit colour becomes a light's: at full brightness, with only a little more saturation than the kit's own
 * pastel, so the lights are a light, clear tint of the gem (a pale pink for the rose quartz).
 */
private const val LIGHT_SATURATION = 1f
private const val LIGHT_SATURATION_LIFT = 0.1f

/** Each tier's size in meters, across (x), up (y) and deep (z), measured from its model when [GemModel] loads. */
private val measured = mutableMapOf<GemTier, Vector3>()

/**
 * How big a gem of this tier is, in meters: its model's bounding box at the tier's size. Before the models are
 * loaded, the diamond's proportions.
 */
internal val GemTier.extentMeters: Vector3
    get() = measured[this] ?: Vector3(sizeMeters, sizeMeters * DIAMOND_HEIGHT / DIAMOND_WIDTH, sizeMeters)

/** How tall a gem of this tier stands. */
internal val GemTier.heightMeters: Float
    get() = extentMeters.y

/** How heavy a gem of this tier is, in kilograms: as a cube as wide as the gem. */
internal val GemTier.massKg: Float
    get() = sizeMeters * sizeMeters * sizeMeters * GEM_DENSITY

/**
 * Lets the player grab this gem: a collider and an [InteractableComponent], which together are what
 * make an entity respond to a pinch or the controller's trigger.
 *
 * The collider is a sphere bigger than the smaller gems, so a quartz is still easy to catch with a ray. It is static, so the gem hangs where it is put until [makeDynamic] lets it fall.
 */
internal fun Entity.makeGrabbable() {
    components.set(InteractableComponent())
    components.set(
        CollisionComponent(
            collisionShape = listOf(ShapeResource.createSphere(GRAB_RADIUS)),
            physicsMaterial = gemPhysicsMaterial(),
            collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
            collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
            collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
        )
    )
}

/**
 * Lets this gem fall, bounce and stack: a box collider round the stone, its cut's own size, and a dynamic rigid body.
 * It can no longer be grabbed.
 *
 * The collider is a plain box, the cheapest shape the engine has. Call this when the gem is let go,
 * then give it a velocity if it should fly.
 */
internal fun Entity.makeDynamic(tier: GemTier) {
    val edge = tier.sizeMeters
    components.remove(InteractableComponent::class.java)
    // Replaces the grab sphere.
    components.set(
        CollisionComponent(
            collisionShape = listOf(ShapeResource.createBox(tier.extentMeters)),
            physicsMaterial = gemPhysicsMaterial(),
            collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
            collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
            collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
        )
    )
    components.set(
        RigidBodyComponent().apply {
            massProperties =
                MassProperties(
                    mass = tier.massKg,
                    centerOfMass = Vector3.ZERO,
                    // A solid cube's moment of inertia about any axis through its centre: close enough.
                    inertia = Vector3(tier.massKg * edge * edge / 6f),
                    orientationOfInertia = Quat.identity(),
                )
            rigidBodyMode = RigidBodyMode.DYNAMIC
            isAffectedByGravity = true
            // A thrown gem is small and fast; without this it can tunnel through a slab in one step.
            collisionDetectionMode = CollisionDetectionMode.CONTINUOUS
        }
    )
}

/** Radius of the sphere the player can catch a gem with. Bigger than the biggest gem's half-width. */
private const val GRAB_RADIUS = 0.09f

/** Kilograms per cubic meter, roughly a dense mineral. Only the ratio between tiers matters. */
private const val GEM_DENSITY = 2500f

/**
 * Less grip than the bowl's glass, so gems slide into the gaps between each other.
 *
 * Created per gem, not shared: the SDK closes a resource when the Stage that used it closes, and a
 * closed one can't go on a new CollisionComponent (see `bowlPhysicsMaterial`).
 */
private fun gemPhysicsMaterial() =
    PhysicsMaterialResource(staticFriction = 0.5f, dynamicFriction = 0.4f, restitution = 0.15f)

/** The diamond's proportions in its own units, used only until the models are measured. */
private const val DIAMOND_WIDTH = 1.9f
private const val DIAMOND_HEIGHT = 1.237f

private const val GEM_ROUGHNESS = 0.03f
private const val GEM_METALLIC = 0.3f

/**
 * How strongly a gem's facets light up in its bright colour: the palest facets glow at this, the darkest at
 * under a third of it, so the stone sparkles rather than glowing flat.
 */
private const val GEM_GLOW = 0.6f

/** How a kit colour becomes a jewel tone: saturation scaled and lifted, brightness lowered. Tuned to the render. */
private const val JEWEL_SATURATION = 1.6f
private const val JEWEL_SATURATION_LIFT = 0.2f
private const val JEWEL_VALUE = 0.75f
