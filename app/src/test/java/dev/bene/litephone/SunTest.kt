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
    private fun heavens(time: String, zone: String) = Heavens(Instant.parse(time).toEpochMilli(), place(zone))
    private fun sun(time: String, zone: String) = heavens(time, zone).sun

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

    /** New and full moons as printed in calendars. */
    @Test
    fun `the moon grows and shrinks on time`() {
        val berlin = "Europe/Berlin"
        for (new in listOf("2026-08-12T17:37:00Z", "2027-02-06T15:56:00Z", "2027-08-02T10:05:00Z")) {
            val age = heavens(new, berlin).moonAge
            assertEquals(new, 0f, minOf(age, 1 - age), .02f)
        }
        for (full in listOf("2026-03-03T11:38:00Z", "2026-08-28T04:18:00Z")) assertEquals(full, .5f, heavens(full, berlin).moonAge, .02f)
        assertTrue(heavens("2026-08-20T12:00:00Z", berlin).moonAge in .2f.. .3f)
    }

    /** Both eclipses can be seen from Spain, and during an eclipse the moon stands in front of the sun. */
    @Test
    fun `the moon is where it should be`() {
        for (eclipse in listOf("2026-08-12T18:30:00Z", "2027-08-02T08:50:00Z")) heavens(eclipse, "Europe/Madrid").run {
            assertTrue(eclipse, sun.altitude > 0)
            assertEquals(eclipse, sun.altitude, moon.altitude, 3f)
            assertEquals(eclipse, sun.azimuth, moon.azimuth, 4f)
        }
    }

    /** The launcher draws this every minute, on a phone nobody can repair. */
    @Test
    fun `is somewhere at any time in every time zone`() {
        val year = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()
        for (id in TimeZone.getAvailableIDs() + "GMT+05:45" + "nonsense") {
            val place = place(id)
            for (hour in 0 until 365 * 24 step 13) {
                val heavens = Heavens(year + hour * 3_600_000L, place)
                for ((altitude, azimuth) in listOf(heavens.sun, heavens.moon)) {
                    assertTrue("$id $hour", altitude in -90f..90f && azimuth in 0f..360f)
                }
                assertTrue("$id $hour", heavens.moonAge in 0f..1f)
            }
        }
    }

    @Test
    fun `an unnamed time zone still tells how far east it is`() {
        assertEquals(30.0, place("GMT+02:00").longitude, 0.0)
    }
}
