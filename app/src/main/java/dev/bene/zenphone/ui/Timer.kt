package dev.bene.zenphone.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The sun as a kitchen timer. Each of its rays is a step of five minutes, and a whole turn is twelve hours, as on the face
 * of a clock. The time that is set lies between the top and the first ray, which began there and was turned to the right.
 */
object Timer {
    const val MINUTES = 5
    const val STEPS = 12 * 60 / MINUTES

    /** How far the rays are from the sun and how much room they take, in dp. */
    const val GAP = 13f
    const val ROOM = 52f

    private const val DEGREES = 360f / STEPS

    /** So many rays fit on the screen on either side of the top. */
    private const val SIDE = 26

    /** Goes through the rays there are to see: how far each is turned from the top, how long it is, and whether it is set. */
    fun rays(wound: Float, draw: (turn: Float, long: Float, isSet: Boolean) -> Unit) {
        for (ray in ceil(wound - SIDE).toInt()..floor(wound + SIDE).toInt()) {
            val place = ray.mod(STEPS)
            draw((wound - ray) * DEGREES, if (place % 12 == 0) 24f else if (place % 3 == 0) 16f else 9f, place <= wound)
        }
    }

    /** By how many steps a finger turns the sun. Both places are seen from its middle. */
    fun steps(from: Offset, to: Offset): Float {
        val turn = (atan2(to.x, -to.y) - atan2(from.x, -from.y)) * 180 / PI.toFloat()
        // The short way round
        return (if (turn > 180) turn - 360 else if (turn < -180) turn + 360 else turn) / DEGREES
    }

    /** How many steps a second it turns, when the finger is at this [place] as seen from its middle, and so fast. */
    fun speed(place: Offset, velocity: Velocity): Float =
        (place.x * velocity.y - place.y * velocity.x) / place.getDistanceSquared() * 180 / PI.toFloat() / DEGREES
}
