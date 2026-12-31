package dev.bene.litephone

import android.content.Context
import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Where the sun stands: degrees above the horizon, and the compass direction. */
data class Sun(val altitude: Float, val azimuth: Float) {
    companion object {
        /** Good to a fraction of a degree, by the low precision formula of the Astronomical Almanac. */
        fun at(millis: Long, place: Place): Sun {
            val days = millis / 86_400_000.0 - 10_957.5 // since noon on 1 January 2000
            val anomaly = Math.toRadians(357.528 + 0.9856003 * days)
            val longitude = Math.toRadians(280.460 + 0.9856474 * days + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly))
            val tilt = Math.toRadians(23.439)
            val ascension = atan2(cos(tilt) * sin(longitude), cos(longitude))
            val declination = asin(sin(tilt) * sin(longitude))

            val siderealHours = 18.697374558 + 24.06570982441908 * days
            val hourAngle = Math.toRadians(siderealHours * 15 + place.longitude) - ascension
            val latitude = Math.toRadians(place.latitude)
            val altitude = asin(sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(hourAngle))
            val azimuth = atan2(-sin(hourAngle), tan(declination) * cos(latitude) - sin(latitude) * cos(hourAngle))
            return Sun(Math.toDegrees(altitude).toFloat(), Math.toDegrees(azimuth).mod(360.0).toFloat())
        }
    }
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
