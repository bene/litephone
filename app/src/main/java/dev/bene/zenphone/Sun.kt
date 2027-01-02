package dev.bene.zenphone

import android.content.Context
import androidx.compose.ui.util.lerp
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Where the sun or the moon stands: degrees above the horizon, and the compass direction. */
data class Position(val altitude: Float, val azimuth: Float)

fun lerp(a: Position, b: Position, way: Float) = Position(lerp(a.altitude, b.altitude, way), lerp(a.azimuth, b.azimuth, way))

/** What stands in the sky over a [place] at one moment. */
class Heavens(millis: Long, private val place: Place) {
    private val days = millis / 86_400_000.0 - 10_957.5 // since noon on 1 January 2000
    private val sunLongitude = angle(357.528, .9856003).let { angle(280.460, .9856474) + radians(1.915) * sin(it) + radians(.020) * sin(2 * it) }
    private val moonLongitude = angle(218.32, 13.1763965) + radians(6.29) * sin(angle(134.9, 13.0649930))

    /** Good to a fraction of a degree, by the low precision formula of the Astronomical Almanac. */
    val sun = seen(sunLongitude, 0.0)

    /** Good to a few degrees. */
    val moon = seen(moonLongitude, radians(5.13) * sin(angle(93.3, 13.2293502)))

    /** How far the moon has come from one new moon, 0, over the full moon, .5, to the next. */
    val moonAge = ((moonLongitude - sunLongitude) / (2 * PI)).mod(1.0).toFloat()

    /** Whether the sun and the moon pass in the south, from left to right. */
    val isNorthern get() = place.latitude >= 0

    private fun angle(atStart: Double, daily: Double) = radians(atStart + daily * days)

    /** From a place on the sky, as seen from the sun's path, to one above the horizon. */
    private fun seen(longitude: Double, height: Double): Position {
        val tilt = radians(23.439)
        val ascension = atan2(cos(tilt) * sin(longitude) - tan(height) * sin(tilt), cos(longitude))
        val declination = asin(sin(height) * cos(tilt) + cos(height) * sin(tilt) * sin(longitude))

        val siderealHours = 18.697374558 + 24.06570982441908 * days
        val hourAngle = radians(siderealHours * 15 + place.longitude) - ascension
        val latitude = radians(place.latitude)
        val altitude = asin(sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(hourAngle))
        val azimuth = atan2(-sin(hourAngle), tan(declination) * cos(latitude) - sin(latitude) * cos(hourAngle))
        return Position(Math.toDegrees(altitude).toFloat(), Math.toDegrees(azimuth).mod(360.0).toFloat())
    }

    private fun radians(degrees: Double) = Math.toRadians(degrees)
}

/** Roughly where the phone is, told by its time zone: near enough for the sky, and no location needed. */
data class Place(val latitude: Double, val longitude: Double) {
    companion object {
        fun of(zone: TimeZone, context: Context): Place =
            context.resources.openRawResource(R.raw.zones).bufferedReader().useLines { find(zone, it) }

        /** Lines of zones.txt: "Europe/Berlin 52.5 13.4". */
        fun find(zone: TimeZone, lines: Sequence<String>): Place {
            val (_, latitude, longitude) = lines.firstOrNull { it.startsWith(zone.id + " ") }?.split(" ")
                // An unnamed zone such as GMT+2 still says how far east it is.
                ?: return Place(latitude = 45.0, longitude = zone.rawOffset / 3_600_000.0 * 15)
            return Place(latitude.toDouble(), longitude.toDouble())
        }
    }
}
