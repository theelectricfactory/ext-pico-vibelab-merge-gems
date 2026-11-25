package com.pico.theelectricfactory.vibelab.game

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The flight of a thrown gem: a parabola at a fixed launch speed, so only the angle changes the range.
 *
 * Pure maths with no Spatial SDK dependency, so it can be unit tested on the JVM. Distances are meters,
 * heights are meters above the launch point, and gravity is the physics engine's default.
 */
object Ballistics {
    const val GRAVITY = 9.81f

    /**
     * Fixed, as the design asks: the hand picks the direction and how far the gem goes, never how fast.
     * Chosen so the bowl, 70 cm from the platform and 20 cm below it, sits at roughly 80% of the longest
     * throw (about 87 cm). Any faster and the lob into the bowl climbs steeply out of view.
     */
    const val LAUNCH_SPEED = 2.6f

    /** A solved throw. [range] is the horizontal distance it covers before reaching the target height. */
    class Lob(
        val horizontalSpeed: Float,
        val verticalSpeed: Float,
        val range: Float,
    ) {
        /** Height above the launch point [time] seconds after launch. */
        fun heightAt(time: Float): Float = verticalSpeed * time - 0.5f * GRAVITY * time * time
    }

    /**
     * The farthest the gem can land from its launch point at a height of [rise] above it (negative when
     * the target is below). Zero when the target is too high to reach at all.
     */
    fun maxRange(rise: Float, speed: Float = LAUNCH_SPEED): Float {
        val reach = speed * speed / GRAVITY
        val inside = reach * (reach - 2 * rise)
        return if (inside <= 0f) 0f else sqrt(inside)
    }

    /**
     * The high, lobbed arc that lands [range] away at [rise], or `null` if that is too close to bother.
     * A range beyond [maxRange] is cut to it: the gem flies as far as it can and falls short.
     */
    fun lob(range: Float, rise: Float, speed: Float = LAUNCH_SPEED): Lob? {
        val distance = min(range, maxRange(rise, speed))
        if (distance < MIN_DISTANCE) return null

        // Solves  rise = d*t - g*d^2*(1 + t^2) / (2*v^2)  for t, the tangent of the launch angle.
        val a = GRAVITY * distance * distance / (2 * speed * speed)
        val discriminant = max(0f, distance * distance - 4 * a * (rise + a))
        val tangent = (distance + sqrt(discriminant)) / (2 * a)

        val cosine = 1f / sqrt(1f + tangent * tangent)
        val horizontal = speed * cosine
        val vertical = speed * tangent * cosine
        return Lob(horizontal, vertical, distance)
    }

    private const val MIN_DISTANCE = 0.01f
}

/**
 * The slingshot: turns how the player pulled the gem back into a throw.
 *
 * Pull the gem back and the throw goes the opposite way; the longer the pull, the farther it lands, up
 * to the longest throw possible. A pull that is too short is no throw at all and the gem goes home.
 * Near the bowl the landing is gently drawn toward its middle, so a good throw is not lost by a
 * centimetre.
 *
 * Pure maths with no Spatial SDK dependency. Positions are the horizontal (x, z) coordinates in the
 * room; the vertical is handled by [Ballistics].
 */
object Sling {
    /** A pull shorter than this is a let-go, not a throw. */
    const val PULL_MIN = 0.04f

    /** The gem can't be pulled farther than this, and this pull is the longest throw. */
    const val PULL_MAX = 0.25f

    /** How close to the player the shortest throw lands. */
    const val MIN_RANGE = 0.20f

    /** How far outside the bowl's rim a landing is still helped inward. The design's 10 cm. */
    const val ASSIST_MARGIN = 0.10f

    /** Where a helped landing ends up, measured from the bowl's axis. Safely inside the rim. */
    const val ASSIST_TARGET = 0.10f

    /**
     * How much force a pull of [pull] meters has stored, from 0 (a pull that is too short to throw) to 1
     * (the longest throw). This is what the player sees grow as they pull.
     */
    fun strength(pull: Float): Float = ((min(pull, PULL_MAX) - PULL_MIN) / (PULL_MAX - PULL_MIN)).coerceIn(0f, 1f)

    /** A throw: its horizontal [directionX]/[directionZ] (a unit vector) and the [lob] along it. */
    class Shot(val directionX: Float, val directionZ: Float, val lob: Ballistics.Lob) {
        /** Horizontal distance from the launch point after [time] seconds. */
        fun distanceAt(time: Float): Float = lob.horizontalSpeed * time
    }

    /**
     * @param pullX how far the gem was pulled sideways from its rest, meters
     * @param pullZ how far the gem was pulled toward the player, meters
     * @param fromX where the gem is held when released
     * @param fromZ same, along the other axis
     * @param rise the bowl's rim height minus the held gem's height
     * @param bowlX the bowl's axis
     * @param bowlZ same, along the other axis
     * @param bowlRimRadius the bowl's inner radius at the rim
     * @return the throw, or `null` if the pull was too short
     */
    fun aim(
        pullX: Float,
        pullZ: Float,
        fromX: Float,
        fromZ: Float,
        rise: Float,
        bowlX: Float,
        bowlZ: Float,
        bowlRimRadius: Float,
    ): Shot? {
        val pull = hypot(pullX, pullZ)
        if (pull < PULL_MIN) return null

        // The throw goes the opposite way to the pull.
        var directionX = -pullX / pull
        var directionZ = -pullZ / pull

        val longest = Ballistics.maxRange(rise)
        var range = min(longest, MIN_RANGE + strength(pull) * max(0f, longest - MIN_RANGE))

        // Where it would land, and how far that is from the bowl's axis.
        var landingX = fromX + directionX * range
        var landingZ = fromZ + directionZ * range
        val offsetX = landingX - bowlX
        val offsetZ = landingZ - bowlZ
        val fromAxis = hypot(offsetX, offsetZ)

        // Close enough to the bowl, but not already well inside it: draw the landing inward.
        if (fromAxis <= bowlRimRadius + ASSIST_MARGIN && fromAxis > ASSIST_TARGET) {
            val scale = ASSIST_TARGET / fromAxis
            landingX = bowlX + offsetX * scale
            landingZ = bowlZ + offsetZ * scale
            val toLandingX = landingX - fromX
            val toLandingZ = landingZ - fromZ
            range = hypot(toLandingX, toLandingZ)
            if (range > 0f) {
                directionX = toLandingX / range
                directionZ = toLandingZ / range
            }
        }

        val lob = Ballistics.lob(range, rise) ?: return null
        return Shot(directionX, directionZ, lob)
    }
}
