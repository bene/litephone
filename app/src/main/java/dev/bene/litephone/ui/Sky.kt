package dev.bene.litephone.ui

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import dev.bene.litephone.Place
import dev.bene.litephone.Sun
import java.util.TimeZone
import kotlin.math.sin

/** The colours of the sky from night to noon. Every value is a sun altitude in degrees. */
object SkyColors {
    private val Ink = Color(0xFF0B1930)

    /** Where the sky is bright enough for dark writing: here, white and ink are equally easy to read. */
    private const val DARK_WRITING_ABOVE = -1.2f

    private class Moment(val altitude: Float, vararg colors: Long) {
        val colors = colors.map { Color(it) }
    }

    private val moments = listOf(
        Moment(-18f, 0xFF04060E, 0xFF080E1D, 0xFF0F182B, 0xFF162136),
        Moment(-12f, 0xFF070C1C, 0xFF0F1A34, 0xFF1A2A4B, 0xFF293C5E),
        Moment(-7f, 0xFF101B3A, 0xFF22325D, 0xFF414E7D, 0xFF6C6590),
        Moment(-4f, 0xFF2A3C6B, 0xFF475489, 0xFF75638C, 0xFFA06578),
        Moment(-1.2f, 0xFF6476B0, 0xFF7B7CA7, 0xFF9E778D, 0xFFB47064),
        Moment(1f, 0xFF6F87BD, 0xFF94A0C6, 0xFFD0AAA9, 0xFFF1B086),
        Moment(5f, 0xFF79A3D2, 0xFFA9C1DC, 0xFFDED2C6, 0xFFF8DDAF),
        Moment(12f, 0xFF74AADC, 0xFFA6CDE9, 0xFFD2E4EE, 0xFFF1ECDA),
        Moment(28f, 0xFF66A3DE, 0xFF98C7EC, 0xFFC3E0F4, 0xFFDDEDF5),
        Moment(55f, 0xFF5799DB, 0xFF8BC0EC, 0xFFB8DBF4, 0xFFD6EAF7),
    )

    /** How far down the screen the four colours of a moment sit. */
    private val heights = listOf(0f, .42f, .74f, 1f)

    /** The sky at [height], from 0 at the top of the screen to 1 at the horizon. */
    fun at(altitude: Float, height: Float): Color {
        val next = moments.indexOfFirst { it.altitude > altitude }.let { if (it < 0) moments.lastIndex else it.coerceAtLeast(1) }
        val (from, to) = moments[next - 1] to moments[next]
        val time = ((altitude - from.altitude) / (to.altitude - from.altitude)).coerceIn(0f, 1f)

        val band = heights.indexOfLast { it <= height }.coerceAtMost(heights.lastIndex - 1)
        val depth = (height - heights[band]) / (heights[band + 1] - heights[band])
        fun mixed(i: Int) = lerp(from.colors[i], to.colors[i], time)
        return lerp(mixed(band), mixed(band + 1), depth)
    }

    fun isDarkWriting(altitude: Float) = altitude > DARK_WRITING_ABOVE

    fun writing(altitude: Float) = if (isDarkWriting(altitude)) Ink else Color.White

    /** The light around the sun, strongest when it is low. It starts with the dark writing, which it cannot outshine. */
    fun glow(altitude: Float): Color {
        val strength = ((altitude - DARK_WRITING_ABOVE) / 3).coerceIn(0f, 1f) * lerp(1f, .35f, ((altitude - 8) / 25).coerceIn(0f, 1f))
        return lerp(Color(0xFFFFE0BA), Color(0xFFFFF6E6), (altitude / 12).coerceIn(0f, 1f)).copy(alpha = .5f * strength)
    }
}

/** The colour to write in on the sky behind. */
val LocalWriting = compositionLocalOf { Color.White }

/**
 * Fills the screen with the sky that is outside at this moment, as if the phone were a window.
 * [dusk] pulls the sun down, from 0 for the real sky to 1 for night.
 */
@Composable
fun Sky(dusk: () -> Float = { 0f }, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val now by broadcastValue(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) {
        System.currentTimeMillis() to TimeZone.getDefault()
    }
    val place = remember(now.second.id) { Place.of(now.second, context) }
    val sun = remember(now, place) { Sun.at(now.first, place) }
    fun altitude() = lerp(sun.altitude, minOf(sun.altitude, -20f), dusk())
    val dark by remember(sun) { derivedStateOf { SkyColors.isDarkWriting(altitude()) } }

    val window = context.findActivity()?.window
    if (window != null) SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }

    Box(
        Modifier.fillMaxSize().drawBehind {
            val altitude = altitude()
            val steps = 12
            drawRect(Brush.verticalGradient(*Array(steps + 1) { i ->
                val height = i / steps.toFloat()
                height to SkyColors.at(altitude, height)
            }))
            val glow = SkyColors.glow(altitude)
            if (glow.alpha > 0f) drawRect(
                Brush.radialGradient(
                    0f to glow, .35f to glow.copy(alpha = glow.alpha * .4f), 1f to glow.copy(alpha = 0f),
                    center = Offset(size.width * across(sun, place), size.height * (.82f - .72f * altitude.coerceIn(0f, 60f) / 60)),
                    radius = size.height * .55f,
                )
            )
        },
    ) {
        CompositionLocalProvider(LocalWriting provides SkyColors.writing(if (dark) 90f else -90f)) { content() }
    }
}

/**
 * Where the sun is between the left and right edge, for someone facing it at midday: the east is on the left
 * in the northern half of the world and on the right in the southern.
 */
private fun across(sun: Sun, place: Place): Float {
    val east = sin(Math.toRadians(sun.azimuth.toDouble())).toFloat()
    return .5f - .55f * if (place.latitude >= 0) east else -east
}
