package dev.bene.zenphone.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import dev.bene.zenphone.Heavens
import dev.bene.zenphone.Place
import dev.bene.zenphone.Position
import dev.bene.zenphone.lerp
import java.util.TimeZone
import kotlin.random.Random

val LocalHeavens = compositionLocalOf<Heavens> { error("There is no sky here") }
val LocalLight = compositionLocalOf<Light> { error("There is no sky here") }

/** The colour to write in. */
val LocalInk = compositionLocalOf { Color.White }

/**
 * Fills the screen with the light that is outside at this moment. The screens on top of it only bring words.
 *
 * During a focus it is the light of a night instead, of which so much has [passed]: 1 is the end, with the sun just up.
 */
@Composable
fun Sky(passed: Float? = null, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val now by broadcastValue(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) {
        System.currentTimeMillis() to TimeZone.getDefault()
    }
    val place = remember(now.second.id) { Place.of(now.second, context) }
    val scene = remember { Scene() }
    val ahead by animateFloatAsState(scene.ahead, tween(450))
    val heavens = remember(now, place, ahead) { Heavens(now.first + (ahead * 60_000).toLong(), place) }
    val inFocus = remember { Animatable(if (passed == null) 0f else 1f) }
    val sun = lerp(heavens.sun, Position(Dawn.altitude(passed ?: 1f), azimuth = 90f), inFocus.value)
    val light = remember(sun) { Light.at(sun) }
    SideEffect { scene.below = if (passed == null) 0f else Dawn.below(passed) }

    LaunchedEffect(scene) { scene.night.animateTo(0f, tween(1_100)) }
    // It begins in the dark, when nobody can see the difference. At the end, the sun goes on to where it really is.
    LaunchedEffect(passed == null) { if (passed != null) inFocus.snapTo(1f) else inFocus.animateTo(0f, tween(1_600)) }

    val keyboard = WindowInsets.ime
    val grain = remember { grain() }
    val wave = if (!scene.isBusy) null else rememberInfiniteTransition().animateFloat(
        0f, 1f, infiniteRepeatable(tween(3_200, easing = LinearEasing)),
    )
    Box(
        Modifier.fillMaxSize().drawBehind {
            with(scene) { draw(sun, edge = size.height - keyboard.getBottom(this@drawBehind), wave?.value) }
            drawRect(grain)
        },
    ) {
        CompositionLocalProvider(
            LocalScene provides scene, LocalHeavens provides heavens, LocalLight provides light, LocalInk provides light.ink,
        ) { content() }
    }
}

/** Fine noise. Dark gradients would show steps without it, and with it they look a little like film. */
private fun grain(): ShaderBrush {
    val random = Random(5)
    val pixels = IntArray(GRAIN * GRAIN) { (random.nextInt(11) shl 24) or if (random.nextBoolean()) 0xFFFFFF else 0 }
    val image = Bitmap.createBitmap(pixels, GRAIN, GRAIN, Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
}

private const val GRAIN = 160
