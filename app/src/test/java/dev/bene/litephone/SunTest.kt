package dev.bene.litephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.util.TimeZone

class SunTest {
    private val zones = File("src/main/res/raw/zones.txt").readLines()

    private fun place(zone: String) = Place.find(TimeZone.getTimeZone(zone), zones.asSequence())
    private fun sun(time: String, zone: String) = Sun.at(Instant.parse(time).toEpochMilli(), place(zone))

    @Test
    fun `stands in the south at noon in Berlin and in the north in Sydney`() {
        val berlin = sun("2026-06-21T11:08:00Z", "Europe/Berlin")
        assertEquals(60.9f, berlin.altitude, .5f)
        assertEquals(180f, berlin.azimuth, 2f)

        val sydney = sun("2026-12-21T01:54:00Z", "Australia/Sydney")
        assertEquals(79.6f, sydney.altitude, .5f)
        assertTrue(sydney.azimuth !in 20f..340f)
    }

    /** Sunrise and sunset as printed in calendars, when the sun is 0.8 degrees below the horizon. */
    @Test
    fun `rises and sets on time`() {
        assertEquals(-.8f, sun("2026-06-21T02:43:00Z", "Europe/Berlin").altitude, .5f)
        assertEquals(-.8f, sun("2026-06-21T19:33:00Z", "Europe/Berlin").altitude, .5f)
        assertEquals(-.8f, sun("2026-12-20T18:41:00Z", "Australia/Sydney").altitude, .5f)
        assertEquals(-.8f, sun("2026-03-20T10:59:00Z", "America/New_York").altitude, .5f)
    }

    /** The launcher draws this every minute, on a phone nobody can repair. */
    @Test
    fun `is somewhere at any time in every time zone`() {
        val year = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()
        for (id in TimeZone.getAvailableIDs() + "GMT+05:45" + "nonsense") {
            val place = place(id)
            for (hour in 0 until 365 * 24 step 13) {
                val sun = Sun.at(year + hour * 3_600_000L, place)
                assertTrue("$id $hour", sun.altitude in -90f..90f && sun.azimuth in 0f..360f)
            }
        }
    }

    @Test
    fun `an unnamed time zone still tells how far east it is`() {
        assertEquals(30.0, place("GMT+02:00").longitude, 0.0)
    }
}
