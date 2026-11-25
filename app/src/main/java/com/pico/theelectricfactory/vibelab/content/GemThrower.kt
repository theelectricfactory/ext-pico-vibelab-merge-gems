package com.pico.theelectricfactory.vibelab.content

import android.graphics.Color as AndroidColor
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PhysicsVelocityComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.simulation.CollisionCastHitMode
import com.pico.spatial.core.ecs.simulation.CollisionGroup
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.GemTier
import com.pico.theelectricfactory.vibelab.game.Sling
import com.pico.theelectricfactory.vibelab.game.NextGem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Throws gems into the bowl with a slingshot, from a platform that follows the player round the bowl.
 *
 * One gem waits on a small floating platform and **never moves** while being aimed. The player grabs it
 * and pulls: a line, the elastic, stretches from the gem to where they are pulling. How long it is sets
 * how hard the gem will fly, and the gem goes the opposite way to the pull. While pulling, a dotted arc
 * and a landing ring show exactly where it will fall, and both change as the elastic does. Letting go
 * throws it. A pull too short to throw leaves the gem where it is.
 *
 * The platform always sits [PLATFORM_DISTANCE] from the bowl's axis, on the line from the bowl to the
 * player, so the player can throw from any side. [follow] moves it; it stays still while the gem is
 * being held. The maths of the throw lives in [Sling]; this class is the entities and the gesture
 * around it.
 *
 * Everything here runs on the main thread. The drag arrives in pixels, relative to where it started,
 * so [pxToMeters] converts it.
 *
 * @param addEntity puts an entity into the scene
 * @param canSpawn whether the next gem may appear; false once the game is lost
 * @param onThrown told about each gem as it is let go, with its tier, so it can be tracked in play
 * @param removeEntity takes an entity out of the scene
 * @param fx the kit's sprites, which the arc, the landing ring and the elastic's handle are made of
 * @param throwableTiers how many of the smallest tiers can come to the platform now (see [NextGem])
 * @param onReady told about each gem as it appears on the platform, with its tier and where it sits
 * @param gems the gem model every gem is made from
 * @param platform what the gem waits on: the lotus flower, from [loadPedestal]
 * @param sfx the game's sounds: throwing, a throw called off, a gem arriving
 * @param gloss the kit's polished-glass look (see [GlossKit]); without it, the arc, ring and handle are flat sprites
 */
internal class GemThrower(
    private val scope: CoroutineScope,
    private val bowlBase: () -> Vector3,
    private val addEntity: (Entity) -> Unit,
    private val canSpawn: () -> Boolean,
    private val pxToMeters: (Float) -> Float,
    private val onThrown: (Entity, GemTier) -> Unit,
    private val removeEntity: (Entity) -> Unit,
    private val fx: Fx,
    private val throwableTiers: () -> Int,
    private val onReady: (GemTier, Vector3) -> Unit,
    private val gems: GemModel,
    private val platform: Entity,
    private val sfx: Sfx,
    private val gloss: GlossKit? = null,
) {
    private val random = Random(NEXT_GEM_SEED)

    private var held: Entity? = null
    private var heldTier = GemTier.ROSE_QUARTZ

    /**
     * Where the platform is round the bowl, as the angle from the bowl's axis to it: 0 is the +Z side, the
     * one the player faces away from the bowl when they stand where the Stage opened.
     */
    private var angle = 0f

    /** Where the player is round the bowl, the angle [angle] eases toward; `null` before the first reading. */
    private var targetAngle: Float? = null

    /** Whether the platform is on its way to [targetAngle], having left the dead zone. */
    private var gliding = false

    private var dragging = false

    /** How far the player has pulled, meters. Y is up, Z is toward the player. The gem itself stays put. */
    private var pullX = 0f
    private var pullY = 0f
    private var pullZ = 0f


    private val arcDots = List(ARC_DOTS) { createArcDot() }
    private val landingRing = createLandingRing()
    private val elastic = createElastic()
    private val handle = createHandle()

    /** Puts the platform and the preview parts into the scene, and the first gem on the platform. */
    fun setUp() {
        platform.glowRing()?.let { ring -> gloss?.dress(ring) }
        addEntity(platform)
        for (dot in arcDots) addEntity(dot)
        addEntity(landingRing)
        addEntity(elastic)
        addEntity(handle)
        hidePreview()
        place()
        spawn()
        followLoop?.cancel()
        followLoop =
            scope.launch {
                var last = System.nanoTime()
                while (isActive) {
                    delay(FRAME_MILLIS)
                    val now = System.nanoTime()
                    glide((now - last) / 1e9f)
                    last = now
                }
            }
    }

    /** Takes the platform, its gem and the preview parts out of the scene, for the menu; [setUp] puts them back. */
    fun tearDown() {
        stop()
        followLoop?.cancel()
        followLoop = null
        removeEntity(platform)
        for (dot in arcDots) removeEntity(dot)
        removeEntity(landingRing)
        removeEntity(elastic)
        removeEntity(handle)
    }

    /** The loop that eases the platform toward the player, while it is set up. */
    private var followLoop: Job? = null

    /**
     * Tells the platform where the player is now. It doesn't move here: [glide] eases it there, frame by
     * frame, so the head's readings (a few dozen a second, each a little noisy) don't make it jump.
     */
    fun follow(headX: Float, headZ: Float) {
        val dx = headX - bowlBase().x
        val dz = headZ - bowlBase().z
        // Right above the bowl there is no side to be on.
        if (hypot(dx, dz) < MIN_HEAD_DISTANCE) return
        targetAngle = atan2(dx, dz)
    }

    /**
     * Moves the platform a step toward the player, [seconds] after the last step. It sets off only once the
     * player has moved [FOLLOW_DEAD_ZONE] round the bowl, then keeps going until it has all but caught up,
     * so small swaying of the head never makes it tremble, and it never stops short in a jerk. Holds still
     * while the gem is being held.
     */
    private fun glide(seconds: Float) {
        val target = targetAngle ?: return
        if (dragging) return
        val difference = wrapAngle(target - angle)
        if (!gliding && abs(difference) < FOLLOW_DEAD_ZONE) return
        gliding = abs(difference) > FOLLOW_SETTLED
        // Exponential easing: the same share of the way each second, whatever the frame rate.
        val share = 1f - exp(-seconds / FOLLOW_SMOOTHING_SECONDS)
        angle = wrapAngle(angle + difference * share)
        place()
    }

    fun onDragStart() {
        dragging = true
        pullX = 0f
        pullY = 0f
        pullZ = 0f
        showPreview()
    }

    /** [dx], [dy], [dz] are the drag since the last event, in the gesture's view pixels. */
    fun onDrag(dx: Float, dy: Float, dz: Float) {
        if (held == null) return
        // The view's Y runs downward and the room's runs up, so it is flipped.
        pullX += pxToMeters(dx)
        pullY += pxToMeters(-dy)
        pullZ += pxToMeters(dz)

        val length = pullLength()
        if (length > Sling.PULL_MAX) {
            val scale = Sling.PULL_MAX / length
            pullX *= scale
            pullY *= scale
            pullZ *= scale
        }
        showPreview()
    }

    /** Let go: throws if the pull was long enough, otherwise nothing happens and the gem stays. */
    fun onRelease() {
        dragging = false
        val gem = held ?: return
        val shot = aim()
        hidePreview()
        if (shot == null) {
            sfx.play(Sfx.Sound.CANCEL)
            return
        }
        sfx.play(Sfx.Sound.RELEASE)

        gem.makeDynamic(heldTier)
        gem.components.set(
            PhysicsVelocityComponent(
                linearVelocity =
                    Vector3(
                        shot.directionX * shot.lob.horizontalSpeed,
                        shot.lob.verticalSpeed,
                        shot.directionZ * shot.lob.horizontalSpeed,
                    ),
                angularVelocity = Vector3.ZERO,
            )
        )
        // It is just a gem now: it can no longer be mistaken for the one on the platform.
        gem.setName(heldTier.name)
        onThrown(gem, heldTier)
        held = null

        scope.launch {
            delay(NEXT_GEM_DELAY_MS)
            spawn()
        }
    }

    /** The gesture was interrupted: nothing is thrown and the gem stays. */
    fun onCancel() {
        dragging = false
        hidePreview()
        sfx.play(Sfx.Sound.CANCEL)
    }

    /**
     * Ends play: the gem on the platform is taken away, whatever the player was doing with it. A gem still
     * due from the last throw only appears if `canSpawn` allows it, which it doesn't once the run is over.
     */
    fun stop() {
        dragging = false
        hidePreview()
        held?.let {
            removeEntity(it)
            it.destroy()
        }
        held = null
    }

    /**
     * Starts over for a new run with a fresh gem on the platform. The gems already thrown belong to the
     * field, not to this class.
     */
    fun reset() {
        stop()
        spawn()
    }

    private fun spawn() {
        // A gem already waiting means a delayed spawn from the last throw is late, or a reset got here first.
        if (held != null || !canSpawn()) return
        val tier = NextGem.pick(random.nextFloat(), throwableTiers())
        heldTier = tier
        // The lights that go with this gem take its colour: the arc, the landing ring and the flower's ring.
        val light = tier.lightColor
        if (gloss != null) {
            gloss.tint(light)
        } else {
            for (dot in arcDots) fx.recolor(dot, Fx.Glow.DOT, light)
            fx.recolor(landingRing, Fx.Glow.RING, light)
            fx.recolor(handle, Fx.Glow.DOT, light)
            lightElastic(light)
            platform.lightRing(light)
        }
        val gem =
            gems.create(tier).apply {
                setName(HELD_NAME)
                makeGrabbable()
            }
        addEntity(gem)
        held = gem
        pullX = 0f
        pullY = 0f
        pullZ = 0f
        place()
        sfx.play(Sfx.Sound.NEW_GEM)
        onReady(tier, gemPosition())
    }

    /** Unit vector from the bowl's axis toward the platform, on the floor plane: (x, z). */
    private fun outwardX() = sin(angle)

    private fun outwardZ() = cos(angle)

    /**
     * A point near the gem on the platform as the player sees it: [right] meters to their right, [up] above the
     * gem's centre (below if negative) and [toward] meters closer to them. The platform is between the player
     * and the bowl, so toward them is the line out to the platform, and their right a quarter turn from it.
     */
    fun besideGem(right: Float, up: Float, toward: Float = 0f): Vector3 {
        val gem = gemPosition()
        return Vector3(
            gem.x + cos(angle) * right + outwardX() * toward,
            gem.y + up,
            gem.z - sin(angle) * right + outwardZ() * toward,
        )
    }

    /** The gem waiting on the platform, as where it is and how wide; `null` while there is none. */
    val waitingGem: Pair<Vector3, Float>?
        get() = if (held == null || dragging) null else gemPosition() to heldTier.sizeMeters

    /** Centre of the gem on the platform: its bottom rests on the platform's top. */
    private fun gemPosition() =
        Vector3(
            bowlBase().x + outwardX() * PLATFORM_DISTANCE,
            platformTopY() + heldTier.heightMeters / 2 + GEM_GAP,
            bowlBase().z + outwardZ() * PLATFORM_DISTANCE,
        )

    /** Puts the platform, and the gem on it, where [angle] says. */
    private fun place() {
        val gem = gemPosition()
        platform.components[TransformComponent::class.java]?.setPosition(
            Vector3(gem.x, platformTopY() - PEDESTAL_SEAT_Y, gem.z)
        )
        held?.components?.get(TransformComponent::class.java)?.setPosition(gem)
    }

    /** The top of the flower, where the gem sits: the same height above the bowl however high the game is. */
    private fun platformTopY() = bowlBase().y + PLATFORM_TOP_Y - STANDING_BOWL_Y

    /** Puts the flower and its gem back in place, after the game has moved up or down. */
    fun relayout() {
        place()
        if (dragging) showPreview()
    }

    private fun pullLength() = sqrt(pullX * pullX + pullY * pullY + pullZ * pullZ)

    /**
     * The horizontal pull the throw is made from. Pulling the gem **down** counts the same as pulling it
     * **toward the player**, away from the bowl. A hand can do either, but a controller's ray can only move
     * across the view and so can only pull down and sideways.
     */
    private fun effectivePull(): Pair<Float, Float> =
        Pair(pullX + (-pullY) * outwardX(), pullZ + (-pullY) * outwardZ())

    /** The throw the current pull would make, from the gem's place on the platform. */
    private fun aim(): Sling.Shot? {
        val from = gemPosition()
        val (effectiveX, effectiveZ) = effectivePull()
        return Sling.aim(
            pullX = effectiveX,
            pullZ = effectiveZ,
            fromX = from.x,
            fromZ = from.z,
            rise = bowlBase().y + BOWL_HEIGHT - from.y,
            bowlX = bowlBase().x,
            bowlZ = bowlBase().z,
            bowlRimRadius = BOWL_RIM_RADIUS,
        )
    }

    private fun showPreview() {
        showElastic()

        val shot = aim()
        if (shot == null) {
            // Grabbed but not pulled enough to throw: only the elastic, no arc.
            hideArc()
            return
        }
        val path = flightPath(gemPosition(), shot)
        val impact = path.last()

        // Dots evenly spaced along the path, as many as fit; the pool's spare dots are hidden.
        val lengths = cumulativeLengths(path)
        val total = lengths.last()
        val count = (total / (if (gloss != null) ARC_BEAD_SPACING else ARC_DOT_SPACING)).toInt().coerceIn(2, ARC_DOTS)
        for ((index, dot) in arcDots.withIndex()) {
            if (index >= count) {
                dot.enabled = false
                continue
            }
            dot.components[TransformComponent::class.java]?.setPosition(
                pointAtLength(path, lengths, total * (index + 1) / count)
            )
            if (gloss != null) {
                // Big by the gem, smaller toward the landing, so the line of beads reads as a direction.
                dot.components[TransformComponent::class.java]?.setScaleVector(
                    Vector3(ARC_BEAD_SIZE / 2 * (1f - ARC_TAPER * index / count))
                )
            } else {
                fx.face(dot)
                // Bright by the gem, fading toward the landing, so the line reads as a direction.
                fx.setOpacity(dot, ARC_OPACITY * (1f - ARC_FADE * index / count))
            }
            dot.enabled = true
        }

        // The ring sits where the gem will really hit, a hair above the surface so it doesn't flicker.
        landingRing.components[TransformComponent::class.java]?.setPosition(
            Vector3(impact.x, impact.y + LANDING_RING_LIFT, impact.z)
        )
        landingRing.enabled = true
    }

    /**
     * The shot's flight from [from], as points, until it hits something or reaches the floor. The last
     * point is where the gem will land.
     *
     * The flight is walked in small steps and each step is cast as a ray against everything with a
     * collider, so the arc ends on the bowl's real surface (or on a gem already in it), not at an
     * imaginary plane over the rim. The first stretch is not cast: it starts inside the gem's own grab
     * sphere, which would be hit from within.
     */
    private fun flightPath(from: Vector3, shot: Sling.Shot): List<Vector3> {
        val scene = held?.scene
        val lob = shot.lob
        val points = mutableListOf(from)
        var previous = from
        var time = 0f
        while (time < MAX_FLIGHT_SECONDS) {
            time += FLIGHT_STEP_SECONDS
            val point =
                Vector3(
                    from.x + shot.directionX * shot.distanceAt(time),
                    from.y + lob.heightAt(time),
                    from.z + shot.directionZ * shot.distanceAt(time),
                )
            val stepX = point.x - previous.x
            val stepY = point.y - previous.y
            val stepZ = point.z - previous.z
            val step = sqrt(stepX * stepX + stepY * stepY + stepZ * stepZ)

            val fromGem = distance(from, previous)
            if (scene != null && step > 0f && fromGem > CAST_AFTER_DISTANCE) {
                val hit =
                    scene
                        .rayCast(
                            previous,
                            Vector3(stepX / step, stepY / step, stepZ / step),
                            step,
                            CollisionCastHitMode.NEAREST,
                            CollisionGroup(CollisionGroup.COLLISION_GROUP_DEFAULT),
                            null,
                        )
                        .results
                        .firstOrNull { it.entity.getName() != HELD_NAME }
                if (hit != null) {
                    points += hit.position
                    return points
                }
            }
            points += point
            previous = point
            if (point.y <= 0f) return points
        }
        return points
    }

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /** How far along [path] each point is, from 0 at the start to the whole length at the end. */
    private fun cumulativeLengths(path: List<Vector3>): List<Float> {
        val lengths = ArrayList<Float>(path.size)
        var sum = 0f
        lengths += 0f
        for (i in 1 until path.size) {
            sum += distance(path[i - 1], path[i])
            lengths += sum
        }
        return lengths
    }

    /** The point on [path] that is [length] meters along it. */
    private fun pointAtLength(path: List<Vector3>, lengths: List<Float>, length: Float): Vector3 {
        for (i in 1 until path.size) {
            if (lengths[i] >= length) {
                val span = lengths[i] - lengths[i - 1]
                val fraction = if (span > 0f) (length - lengths[i - 1]) / span else 0f
                val a = path[i - 1]
                val b = path[i]
                return Vector3(a.x + (b.x - a.x) * fraction, a.y + (b.y - a.y) * fraction, a.z + (b.z - a.z) * fraction)
            }
        }
        return path.last()
    }

    /**
     * Stretches the elastic from the gem to the pull point, with the handle at the far end.
     *
     * The line is a box one meter long on its own Z axis, so scaling Z sets its length and turning that
     * axis toward the pull points it. It sits halfway between the two ends.
     */
    private fun showElastic() {
        val length = pullLength()
        if (length < ELASTIC_MIN_LENGTH) {
            elastic.enabled = false
            handle.enabled = false
            return
        }
        val from = gemPosition()
        elastic.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(from.x + pullX / 2, from.y + pullY / 2, from.z + pullZ / 2))
            setScaleVector(Vector3(1f, 1f, length))
            setQuaternion(rotationFromZ(pullX / length, pullY / length, pullZ / length))
        }
        elastic.enabled = true
        handle.components[TransformComponent::class.java]?.setPosition(
            Vector3(from.x + pullX, from.y + pullY, from.z + pullZ)
        )
        fx.face(handle)
        handle.enabled = true
    }

    private fun hideArc() {
        for (dot in arcDots) dot.enabled = false
        landingRing.enabled = false
    }

    private fun hidePreview() {
        hideArc()
        elastic.enabled = false
        handle.enabled = false
    }

    /** One mark of the arc: a small crisp dot in the gem's colour, facing the player. */
    private fun createArcDot(): Entity = gloss?.bead(ARC_BEAD_SIZE) ?: fx.glow(Fx.Glow.DOT, heldTier.lightColor, ARC_DOT_SIZE)

    /** The landing marker: a lit ring in the gem's colour, laid flat on what the gem will hit. */
    private fun createLandingRing(): Entity =
        gloss?.ring(LANDING_BEAD_RING_SIZE) ?: fx.glow(Fx.Glow.RING, heldTier.lightColor, LANDING_RING_SIZE).apply {
            // The sprite faces +Z; a quarter turn about X lays it face up.
            components[TransformComponent::class.java]?.setQuaternion(Quat(Vector3(1f, 0f, 0f), -PI.toFloat() / 2))
        }

    /** A thin box one meter long on its Z axis; [showElastic] scales and turns it. */
    private fun createElastic(): Entity =
        gloss?.thread(ELASTIC_GLOSS_THICKNESS) ?: ModelEntity(
                MeshResource.createBox(size = Vector3(ELASTIC_THICKNESS, ELASTIC_THICKNESS, 1f)),
                subtleMaterial(),
            )
            .apply { setName("Elastic") }

    /** The far end of the elastic, where the hand is: a lit dot in the gem's colour, a size up from the arc's. */
    private fun createHandle(): Entity = gloss?.bead(HANDLE_BEAD_SIZE) ?: fx.glow(Fx.Glow.DOT, heldTier.lightColor, HANDLE_SIZE)

    /** The elastic's thread: lit in the gem's colour, partly see-through. */
    private fun subtleMaterial() =
        PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setOpacity(ELASTIC_OPACITY)
        }

    /** Gives the elastic's thread [color] (packed ARGB). */
    private fun lightElastic(color: Int) {
        val light = Color4(AndroidColor.red(color) / 255f, AndroidColor.green(color) / 255f, AndroidColor.blue(color) / 255f, 1f)
        (elastic.components[ModelComponent::class.java]?.materials?.firstOrNull() as? PhysicallyBasedMaterial)?.apply {
            setBaseColor(light)
            setEmissiveColor(light)
        }
    }

    /** The turn that carries the +Z axis onto the unit direction ([x], [y], [z]). */
    private fun rotationFromZ(x: Float, y: Float, z: Float): Quat =
        when {
            z > 0.9999f -> Quat()
            // Pointing straight back along -Z: any half turn about a sideways axis will do.
            z < -0.9999f -> Quat(Vector3(0f, 1f, 0f), PI.toFloat())
            // The axis is Z crossed with the direction; the angle comes from their dot product, which is z.
            else -> Quat(Vector3(-y, x, 0f), acos(z))
        }

    /** [value] brought into (−π, π], so the platform always takes the short way round. */
    private fun wrapAngle(value: Float): Float {
        var wrapped = value
        while (wrapped > PI) wrapped -= 2 * PI.toFloat()
        while (wrapped <= -PI) wrapped += 2 * PI.toFloat()
        return wrapped
    }

    companion object {
        /** The gesture is only bound to the gem on the platform, found by this name. */
        const val HELD_NAME = "HeldGem"

        /**
         * How far the platform stays from the bowl's axis, always. At 70 cm, with the bowl 1.4 m out, the
         * platform starts 70 cm in front of the player: out of their way, and the bowl well within a throw.
         */
        const val PLATFORM_DISTANCE = 0.7f

        /**
         * Where the gem sits on the flower: level with the bowl's rim (its base, 0.78, plus its 14 cm), so the flower
         * and its gem never hide the bowl from the player behind them.
         */
        private const val PLATFORM_TOP_Y = 0.92f

        /** The bowl's base height the flower's height above was set against: the game as it stands, not lifted. */
        private const val STANDING_BOWL_Y = 0.78f

        /** A hair of air between the platform and the gem so they don't fight over the same pixels. */
        private const val GEM_GAP = 0.004f

        /** Under this the player is basically over the bowl, and the platform stays where it is. */
        private const val MIN_HEAD_DISTANCE = 0.25f

        /** The player has to move this far round the bowl, in radians (about 6°), before it follows. */
        private const val FOLLOW_DEAD_ZONE = 0.1f

        /** Once moving, it stops when this close to the player, in radians (about 1°). */
        private const val FOLLOW_SETTLED = 0.015f

        /** The easing's time constant: in this long it covers about two thirds of the way left. */
        private const val FOLLOW_SMOOTHING_SECONDS = 0.35f

        /** About one frame at the headset's rate. */
        private const val FRAME_MILLIS = 16L

        private const val NEXT_GEM_SEED = 11

        private const val NEXT_GEM_DELAY_MS = 800L

        /** The bowl's height, from the model: base at the stage position, rim 14 cm above. */
        private const val BOWL_HEIGHT = 0.14f

        /** Inner radius at the rim, a little under the 25 cm outer radius. */
        private const val BOWL_RIM_RADIUS = 0.23f

        /** The most dots the arc can use; a long arc spreads them at [ARC_DOT_SPACING], a short one needs fewer. */
        private const val ARC_DOTS = 160

        /**
         * The glossy kit's sizes: the arc's beads (tapering to [ARC_TAPER] less by the landing), the elastic's
         * handle, the thread and the landing ring, in meters across.
         */
        private const val ARC_BEAD_SIZE = 0.008f

        /** Twice the flat dots' spacing: each bead is a real sphere, and half as many halved their cost on the GPU. */
        private const val ARC_BEAD_SPACING = 0.022f
        private const val ARC_TAPER = 0.55f
        private const val HANDLE_BEAD_SIZE = 0.012f
        private const val ELASTIC_GLOSS_THICKNESS = 0.0026f
        private const val LANDING_BEAD_RING_SIZE = 0.07f

        /** Width of one arc dot: under 1 cm, so the arc is a fine string of beads. */
        private const val ARC_DOT_SIZE = 0.008f

        /** Close together, with a little gap between neighbours so each reads as its own dot. */
        private const val ARC_DOT_SPACING = 0.011f

        /** How bright the first ring is, and how much the last has faded compared to it: light, not loud. */
        private const val ARC_OPACITY = 0.75f
        private const val ARC_FADE = 0.75f

        /** The landing ring's sprite: a little wider than the gem on the flower, a light mark rather than a target. */
        private const val LANDING_RING_SIZE = 0.08f

        /** Keeps the ring just off the surface it lands on. */
        private const val LANDING_RING_LIFT = 0.004f

        /** How finely the flight is walked and cast: about 5 cm per step at the throw's speed. */
        private const val FLIGHT_STEP_SECONDS = 0.02f

        /** No throw lasts this long; it only stops a flight that never lands. */
        private const val MAX_FLIGHT_SECONDS = 3f

        /** The ray starts this far from the gem, clear of the sphere you grab it by. */
        private const val CAST_AFTER_DISTANCE = 0.09f

        /** Under this the elastic is not drawn; there is nothing to stretch yet. */
        private const val ELASTIC_MIN_LENGTH = 0.005f

        /** A fine thread, so it hints at the pull without competing with the arc. */
        private const val ELASTIC_THICKNESS = 0.0018f

        /** A little bigger than the arc's dots, so the hand's end reads as the one you hold. */
        private const val HANDLE_SIZE = 0.012f

        /** Seen-through, so the elastic is subtle. */
        private const val ELASTIC_OPACITY = 0.5f
    }
}
