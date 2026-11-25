package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.simulation.CollisionFilter
import com.pico.spatial.core.ecs.simulation.CollisionInfoDetailLevel
import com.pico.spatial.core.ecs.simulation.CollisionResponseMode
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/**
 * Lives in `app/src/main/assets/models/`. Authored at real size: 50 cm across, 14 cm tall, with the
 * origin at the base. `Mesh_0` is the glass bowl and its child `Mesh_0_collider` is the simplified
 * concave mesh the gems collide against.
 */
private const val BOWL_MODEL = "asset://models/bowl.glb"

private const val COLLIDER_NODE = "Mesh_0_collider"

/**
 * Loads the crystal bowl, with its physics body and glass look already applied.
 *
 * The returned entity's position is the centre of the bowl's base.
 */
internal suspend fun loadBowl(): Entity =
    Entity.loadSuspend(BOWL_MODEL).apply {
        setName("Bowl")
        // The collider goes first: it takes the collider's mesh and removes it from view, so the
        // glass pass below only ever sees the bowl itself.
        makeCollider()
        makeGlass()
    }

/**
 * Turns the model's `Mesh_0_collider` into a static physics body and hides it.
 *
 * The collider mesh has no material, so left alone it would draw as a grey shell inside the glass.
 * Its shape is built from the mesh first, then the mesh is removed from the entity; the entity stays
 * in place under the bowl so the shape keeps following it.
 *
 * Without a rigid body it is static: it blocks the gems and never moves. A static mesh is concave,
 * so unlike a convex shape the hollow stays hollow.
 */
private fun Entity.makeCollider() {
    val collider = findEntity(COLLIDER_NODE) ?: error("$BOWL_MODEL has no node named $COLLIDER_NODE")
    val mesh =
        collider.components[ModelComponent::class.java]?.mesh
            ?: error("$COLLIDER_NODE has no mesh")

    collider.components.set(
        CollisionComponent(
            collisionShape = listOf(ShapeResource.createStaticMesh(mesh)),
            physicsMaterial = bowlPhysicsMaterial(),
            // Both sides of a pair must be COLLIDER_FULL or the contact is ignored.
            collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
            collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
            collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
        )
    )
    collider.components.remove(ModelComponent::class.java)
}

/**
 * Makes the model's `Glass` material see-through, on this entity and every descendant with a mesh.
 *
 * The file asks for `KHR_materials_transmission`, which the SDK doesn't support, so on load the
 * material comes out opaque. Colour and roughness do arrive correctly from the file; this only adds
 * the blending. Transparent surfaces draw after opaque ones, so the gems inside show through. Depth
 * writing is off so the glass's near and far faces don't hide each other, which is what makes a
 * double-sided transparent mesh flicker.
 */
private fun Entity.makeGlass() {
    components[ModelComponent::class.java]?.let { model ->
        for (material in model.materials) {
            (material as? PhysicallyBasedMaterial)?.apply {
                if (getName() == GLOW_RING_MATERIAL) {
                    // The flower's glow ring stays solid and lit, the one bright accent on the glass.
                    setEmissiveColor(GLOW_RING_LIGHT)
                    return@apply
                }
                setBlendingMode(BlendingMode.TRANSPARENT)
                setOpacity(GLASS_OPACITY)
                setDepthWrite(false)
                // The reference's milky, iridescent glass: a blush of pink in the colour and a soft pink-lilac
                // light of its own, glossy and a little reflective. The SDK has no iridescence or refraction;
                // this is as near as plain PBR comes.
                setBaseColor(GLASS_TINT)
                setEmissiveColor(GLASS_GLOW)
                setMetallic(GLASS_METALLIC)
                setRoughness(GLASS_ROUGHNESS)
            }
        }
    }
    for (child in getChildren()) child.makeGlass()
}

/**
 * Lives in `app/src/main/assets/models/`: the lotus flower the gem waits on, 26 cm across and 6.6 cm tall,
 * with its origin at its base. `Lotus_Flower` is the glass flower; its child `Lotus_GlowRing`, a 6 cm teal
 * ring, marks where the gem sits, 2.4 cm up from the base.
 */
private const val PEDESTAL_MODEL = "asset://models/lotus_flower_v2.glb"

/** The flower is drawn at this share of its size, about 18 cm across: three quarters of the bowl, as in the mockup. */
private const val PEDESTAL_SCALE = 0.68f

/** How high over the flower's base the gem sits: the glow ring at the heart of the flower. */
internal const val PEDESTAL_SEAT_Y = 0.024f * PEDESTAL_SCALE

/**
 * Loads the lotus flower the gem waits on, in the same glass as the bowl: its file asks for the same
 * transmission the SDK can't draw, so it is given the bowl's treatment. It has no physics; the gem on it is
 * held in place until it is thrown.
 */
internal suspend fun loadPedestal(): Entity =
    Entity.loadSuspend(PEDESTAL_MODEL).apply {
        setName("GemPedestal")
        components[TransformComponent::class.java]?.setScaleVector(Vector3(PEDESTAL_SCALE))
        makeGlass()
    }

/**
 * Lights the flower's glow ring in [color] (packed ARGB): the colour of the gem waiting on it. Call it on the
 * entity [loadPedestal] returned.
 */
internal fun Entity.lightRing(color: Int) {
    val ring = findEntity(GLOW_RING_NODE) ?: return
    val light = Color4(android.graphics.Color.red(color) / 255f, android.graphics.Color.green(color) / 255f, android.graphics.Color.blue(color) / 255f, 1f)
    ring.components[ModelComponent::class.java]?.materials?.forEach { material ->
        (material as? PhysicallyBasedMaterial)?.apply {
            setBaseColor(light)
            setEmissiveColor(light)
        }
    }
}

/** The flower's glow ring, on the entity [loadPedestal] returned: what the gem waits on. */
internal fun Entity.glowRing(): Entity? = findEntity(GLOW_RING_NODE)

private const val GLOW_RING_NODE = "Lotus_GlowRing"

/** How much of the glass shows over the room. Lower is clearer glass. */
private const val GLASS_OPACITY = 0.45f

/** The glass's colour, faint light, gloss and reflection, matched by eye to the design's render. */
private val GLASS_TINT = Color4(1f, 0.93f, 0.97f, 1f)
private val GLASS_GLOW = Color4(0.16f, 0.11f, 0.18f, 1f)
private const val GLASS_METALLIC = 0.25f
private const val GLASS_ROUGHNESS = 0.06f

/** The flower's ring material, and the turquoise light it gives off. */
private const val GLOW_RING_MATERIAL = "GemMarker"
private val GLOW_RING_LIGHT = Color4(0.2f, 1f, 0.92f, 1f)

/**
 * Grippy glass, barely bouncy: gems should settle and stack, not skitter.
 *
 * A function and not a shared value on purpose: the SDK closes a resource when the Stage that used it
 * closes, and a closed one can't go on a new CollisionComponent. A shared copy made the second
 * Play crash; each load needs its own.
 */
private fun bowlPhysicsMaterial() =
    PhysicsMaterialResource(staticFriction = 0.6f, dynamicFriction = 0.5f, restitution = 0.1f)
