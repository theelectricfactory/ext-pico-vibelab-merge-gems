package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.PhysicsVelocityComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.simulation.RigidBodyMode
import com.pico.spatial.core.ecs.RigidBodyComponent
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.GemTier
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The gems in play, and what happens when two of them touch.
 *
 * Every gem that has been thrown is registered here with its tier, because the entity alone doesn't say.
 * Two gems of the same tier that touch fuse: both vanish and one of the next tier is born where they met,
 * with a small hop upward. Two diamonds, which have no next tier, simply vanish.
 *
 * Everything here runs on the main thread. A touch is reported by the physics engine as a pair of
 * entities; [fuse] ignores anything that isn't a registered pair of equal tiers, so the bowl, the gem on
 * the platform, and a pair that was already fused by an earlier touch all fall through harmlessly.
 *
 * @param model the gem model every gem is made from
 * @param addEntity puts an entity into the scene
 * @param removeEntity takes one out
 */
internal class GemField(
    private val model: GemModel,
    private val addEntity: (Entity) -> Unit,
    private val removeEntity: (Entity) -> Unit,
) {
    /** [entered] once it has been seen inside the bowl, below the rim. */
    private class Gem(val entity: Entity, val tier: GemTier) {
        var entered = false
    }

    /** What a fusion made: gems of [from] became one of [created], or nothing if [from] was a diamond, [at] a place. */
    class Fusion(val from: GemTier, val created: GemTier?, val at: Vector3)

    /** A gem of [tier] that left the bowl, last seen [at]; [wasInBowl] if it had been inside it, not thrown wide. */
    class Departure(val tier: GemTier, val at: Vector3, val wasInBowl: Boolean)

    /** Gems in play, by entity id. */
    private val gems = mutableMapOf<Long, Gem>()

    /** Where each gem was at the last [trackMotion], to tell the ones at rest from the ones moving. */
    private val lastPositions = mutableMapOf<Long, Vector3>()

    /**
     * Resting gems are frozen. Every pair of dynamic bodies in contact makes the physics engine report a
     * `CollisionEvents.Update` every frame, and the SDK turns each into a Java event (logged as text) on the main
     * thread whether anyone listens or not, which adds up to a large share of the main thread for a full bowl.
     * Kinematic bodies report nothing to each other or to the bowl. So once every gem in the bowl has been still for
     * [FREEZE_AFTER_TICKS] checks, all of them turn kinematic, held exactly where they lie; the moment anything
     * happens — a throw, a fusion, a gem leaving, the game moving — they all turn dynamic again and the pile reacts
     * as before. A thrown gem hitting a frozen one is dynamic against kinematic, which still reports, so fusions
     * on impact still happen.
     */
    private var frozen = false

    /** How many [trackMotion] checks in a row every gem in the bowl has been still. */
    private var stillTicks = 0

    /** How many gems are in play. */
    val size: Int
        get() = gems.size

    /** The tier of [entity] if it is a gem in play, else `null`. */
    fun tierOf(entity: Entity): GemTier? = gems[entity.id]?.tier

    /** Starts tracking [entity], a gem of [tier] that has been let go. */
    fun add(entity: Entity, tier: GemTier) {
        wake()
        gems[entity.id] = Gem(entity, tier)
    }

    /** Turns every gem dynamic again, after they were frozen at rest; anything that changes the pile calls it. */
    fun wake() {
        stillTicks = 0
        if (!frozen) return
        frozen = false
        for (gem in gems.values) gem.entity.components[RigidBodyComponent::class.java]?.rigidBodyMode = RigidBodyMode.DYNAMIC
    }

    private fun freeze() {
        frozen = true
        for (gem in gems.values) {
            gem.entity.components[RigidBodyComponent::class.java]?.rigidBodyMode = RigidBodyMode.KINEMATIC
        }
    }

    /**
     * Fuses [a] and [b] if they are two tracked gems of the same tier, and returns what that made.
     * Returns `null` when nothing fused.
     */
    fun fuse(a: Entity, b: Entity): Fusion? {
        val first = gems[a.id] ?: return null
        val second = gems[b.id] ?: return null
        if (first === second || first.tier != second.tier) return null
        wake()

        val tier = first.tier
        val positionA = first.entity.components[TransformComponent::class.java]?.position ?: return null
        val positionB = second.entity.components[TransformComponent::class.java]?.position ?: return null
        // Between the two centres is where they were touching.
        val meeting =
            Vector3(
                (positionA.x + positionB.x) / 2,
                (positionA.y + positionB.y) / 2,
                (positionA.z + positionB.z) / 2,
            )

        remove(first)
        remove(second)

        val next = tier.next ?: return Fusion(tier, null, meeting)
        spawn(next, meeting, from = tier)
        return Fusion(tier, next, meeting)
    }

    /** Moves every gem [rise] meters up (or down), with the bowl, when the game is moved. */
    fun shiftUp(rise: Float) {
        wake()
        for (gem in gems.values) {
            gem.entity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(position.x, position.y + rise, position.z))
            }
        }
    }

    /**
     * Takes out every gem [isOut] says has left the bowl, and returns them. They are removed from the scene as
     * well, so a gem is only ever counted once.
     */
    fun removeOutOfBowl(isOut: (Entity) -> Boolean): List<Departure> {
        val out = gems.values.filter { isOut(it.entity) }
        if (out.isNotEmpty()) wake()
        return out.map { gem ->
            val at = gem.entity.components[TransformComponent::class.java]?.position ?: Vector3.ZERO
            remove(gem)
            Departure(gem.tier, at, gem.entered)
        }
    }

    /**
     * Whether the bowl is full: some gem inside it, at rest since the last [trackMotion], sticks up past the rim.
     * The rim is at height [rimY]; the bowl is [radius] across from its axis at ([axisX], [axisZ]).
     *
     * This is how a gem falling out is told apart: with the bowl full it overflowed and the game is lost; with
     * the bowl not full it bounced out, and only costs its points.
     */
    fun isFull(rimY: Float, axisX: Float, axisZ: Float, radius: Float): Boolean =
        gems.values.any { gem ->
            val now = gem.entity.components[TransformComponent::class.java]?.position ?: return@any false
            val before = lastPositions[gem.entity.id] ?: return@any false
            val atRest = distance(now, before) < REST_DISTANCE
            val inside = hypot(now.x - axisX, now.z - axisZ) < radius
            atRest && inside && now.y + gem.tier.heightMeters / 2 > rimY
        }

    /**
     * Remembers where every gem is now, and which have made it into the bowl (rim at [rimY], [radius] across from
     * its axis at ([axisX], [axisZ])). Call it at a steady rate, so [isFull] can tell rest from motion.
     *
     * Returns how far the gems already in the bowl moved since the last call, added up, in meters: how much they
     * are rolling and sliding. A gem moving faster than [rollingLimit] meters is falling, not rolling, and left out.
     */
    fun trackMotion(rimY: Float, axisX: Float, axisZ: Float, radius: Float, rollingLimit: Float): Float {
        var rolled = 0f
        var allStill = gems.isNotEmpty()
        for (gem in gems.values) {
            // A gem still on its way in keeps the pile awake.
            if (!gem.entered) {
                allStill = false
                continue
            }
            val now = gem.entity.components[TransformComponent::class.java]?.position ?: continue
            val before = lastPositions[gem.entity.id]
            if (before == null) {
                allStill = false
                continue
            }
            val moved = distance(now, before)
            if (moved < rollingLimit) rolled += moved
            if (moved > REST_DISTANCE) allStill = false
        }
        if (!frozen) {
            stillTicks = if (allStill) stillTicks + 1 else 0
            if (stillTicks >= FREEZE_AFTER_TICKS) freeze()
        }
        lastPositions.clear()
        for (gem in gems.values) {
            val now = gem.entity.components[TransformComponent::class.java]?.position ?: continue
            lastPositions[gem.entity.id] = now
            if (now.y < rimY && hypot(now.x - axisX, now.z - axisZ) < radius) gem.entered = true
        }
        return rolled
    }

    /** One gem in play chosen by [pick] (0 to 1): where it is and how wide; `null` if there are none. */
    fun gemAt(pick: Float): Pair<Vector3, Float>? {
        val all = gems.values.toList()
        if (all.isEmpty()) return null
        val gem = all[(pick * all.size).toInt().coerceIn(0, all.size - 1)]
        val at = gem.entity.components[TransformComponent::class.java]?.position ?: return null
        return at to gem.tier.sizeMeters
    }

    /** Takes every gem out of play, for a new run. */
    fun clear() {
        for (gem in gems.values.toList()) remove(gem)
    }

    private fun remove(gem: Gem) {
        gems.remove(gem.entity.id)
        lastPositions.remove(gem.entity.id)
        removeEntity(gem.entity)
        gem.entity.destroy()
    }

    /** Puts a new gem of [tier] at [meeting], a little higher because it is bigger than the ones it replaces. */
    private fun spawn(tier: GemTier, meeting: Vector3, from: GemTier) {
        val grown = (tier.heightMeters - from.heightMeters) / 2
        val gem =
            model.create(tier).apply {
                components[TransformComponent::class.java]?.setPosition(
                    Vector3(meeting.x, meeting.y + grown, meeting.z)
                )
                makeDynamic(tier)
            }
        addEntity(gem)
        // Set once it is in the scene, like a throw's velocity: a small hop, as the design asks.
        gem.components.set(
            PhysicsVelocityComponent(linearVelocity = Vector3(0f, HOP_SPEED, 0f), angularVelocity = Vector3.ZERO)
        )
        add(gem, tier)
    }

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private companion object {
        /** How many still checks in a row (at the field's 100 ms rate: 0.8 s) before the pile is frozen. */
        const val FREEZE_AFTER_TICKS = 8

        /** Straight up at this speed it rises about 4 cm: a hop, not a jump. */
        const val HOP_SPEED = 0.9f

        /**
         * A gem that moved less than this between two [trackMotion] calls is at rest. At one call every 100 ms that
         * is under 3 cm a second.
         */
        const val REST_DISTANCE = 0.003f
    }
}
