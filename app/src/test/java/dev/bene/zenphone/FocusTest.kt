package dev.bene.zenphone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A focus may not end early, and it may not take longer than agreed on either, as there is no way out of it. */
class FocusTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    /** Some afternoon, 17 seconds past the full minute, on a phone that has been on for three days */
    private val start = Now(date = 1_798_900_000_000 / minute * minute + 17_000, on = 72 * hour, start = 8)
    private val focus = Countdown.of(90, start)

    private fun Now.later(millis: Long) = copy(date = date + millis, on = on + millis)

    /** Off for a while, and then on for a moment */
    private fun Now.restarted(off: Long, on: Long = 20_000) = Now(date + off + on, on, this.start + 1)

    private fun left(now: Now) = focus.since(now).left(now)

    @Test
    fun `it ends when the clock shows the minute that was announced`() {
        for (second in 0..59) for (minutes in 5..720 step 5) {
            val now = start.copy(date = start.date / minute * minute + second * 1_000)
            val focus = Countdown.of(minutes, now)
            assertEquals(0, focus.end % minute)
            assertTrue(focus.length in (minutes - 1) * minute + 1..minutes * minute)
            assertEquals(focus.length, focus.left(now))
            assertEquals(1, focus.left(now.later(focus.length - 1)))
            assertEquals(0, focus.left(now.later(focus.length)))
        }
    }

    @Test
    fun `a restart does not shorten it, and time passes while the phone is off`() {
        assertEquals(focus.length - 10 * minute - 20_000, left(start.restarted(off = 10 * minute)))
        assertEquals(0, left(start.restarted(off = 2 * hour)))
        // Again and again
        var (now, counted) = start to focus
        repeat(20) {
            now = now.restarted(off = 30_000, on = 30_000)
            counted = counted.since(now)
            assertEquals(focus.length - (it + 1) * minute, counted.left(now))
        }
    }

    @Test
    fun `setting the clock back does not make it longer`() {
        val now = start.later(hour)
        assertEquals(left(now), left(now.copy(date = now.date - 5 * hour)))
    }

    @Test
    fun `a phone that has lost the date counts from the beginning, until it knows better`() {
        val now = start.restarted(off = 10 * minute).copy(date = 0)
        val counted = focus.since(now)
        assertEquals(focus.length, counted.left(now))
        assertEquals(focus.length - hour, counted.left(now.later(hour)))
        assertEquals(0, counted.left(now.later(focus.length)))
        // The network has told it the date.
        assertEquals(focus.length - 20 * minute, counted.left(now.copy(date = start.date + 20 * minute)))
    }
}
