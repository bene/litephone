package dev.bene.litephone.ui

import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.bene.litephone.App
import dev.bene.litephone.Apps
import dev.bene.litephone.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Which apps stay when the phone is locked. Each one that is chosen adds a ring to the sun and shows the colour it
 * will have on the home screen. The order there is the one in which they are tapped here.
 */
@Composable
fun Choice(all: List<App>, chosen: List<App>, missing: Set<App>, onChange: (List<App>) -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val haptics = LocalHapticFeedback.current
    // What was chosen before comes first. After that nothing moves any more, or one would tap the wrong app.
    val first = remember { chosen }
    val apps = remember(all) { (first + all).distinctBy { it.id } }
    val icons = remember { mutableStateMapOf<String, ImageBitmap>() }
    // Where the text is large, the title needs all the room.
    val hasRoom = LocalConfiguration.current.run { screenWidthDp / fontScale > 270 }
    var refused by remember { mutableStateOf<App?>(null) }

    fun tap(app: App) {
        val others = chosen.filter { it.id != app.id }
        val isFull = others.size == Apps.MOST
        refused = app.takeIf { isFull }
        haptics.performHapticFeedback(if (isFull) HapticFeedbackType.Reject else HapticFeedbackType.ContextClick)
        if (!isFull) onChange(if (others.size < chosen.size) others else chosen + app)
    }

    Page(
        stringResource(R.string.your_apps), onDone,
        stringResource(R.string.done).takeIf { chosen.isNotEmpty() }, onDone,
        compact = true, rings = chosen.size.coerceAtLeast(1),
        aside = { if (hasRoom) Words(stringResource(R.string.chosen, chosen.size, Apps.MOST), Type.line) },
        lines = {
            items(apps, key = { it.id }) { app ->
                Box(TEXT.padding(vertical = 3.dp)) {
                    AppLine(
                        app, chosen.indexOfFirst { it.id == app.id } + 1, chosen.size,
                        note = when (app) {
                            refused -> stringResource(R.string.too_many)
                            in missing -> stringResource(R.string.not_installed)
                            else -> null
                        },
                        isFaint = chosen.size == Apps.MOST && app != refused,
                        onClick = { tap(app) },
                    ) { ink -> if (app in missing) MissingIcon(ink) else AppIcon(app, icons, ink) }
                }
            }
        },
    ) { Paragraph(stringResource(R.string.your_apps_hint), Modifier.padding(top = 4.dp, bottom = 16.dp)) }
}

/** An app with its [number] on the home screen, or 0 if it is not one of the chosen. Then it can be [isFaint]. */
@Composable
private fun AppLine(
    app: App, number: Int, of: Int, note: String?, isFaint: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit,
) {
    val light = LocalLight.current.among(of)
    val isChosen = number > 0
    val ring = if (isChosen) of - number else 0
    val ground by animateColorAsState(if (isChosen) light.ring(ring) else light.sun.copy(alpha = 0f))
    val ink by animateColorAsState(if (isChosen) light.ink(ring) else LocalInk.current)
    val strength by animateFloatAsState(if (isFaint && !isChosen) .5f else 1f)
    Box(Modifier.alpha(strength)) {
        Line(
            app.name, onClick, ink, ground, note, role = Role.Checkbox,
            state = if (isChosen) stringResource(R.string.place, number) else stringResource(R.string.not_chosen),
            before = icon,
            after = {
                val filling = if (isChosen) ink else ink.copy(alpha = FAINT)
                Box(Modifier.size(30.dp).background(filling, CircleShape).clearAndSetSemantics { }, Alignment.Center) {
                    if (isChosen) Words("$number", Type.button, color = ground)
                }
            },
        )
    }
}

/** The icon that everybody knows the app by. They are loaded one by one as they come into view, and kept in [icons]. */
@Composable
private fun AppIcon(app: App, icons: MutableMap<String, ImageBitmap>, ink: Color) {
    val pm = LocalContext.current.packageManager
    val size = with(LocalDensity.current) { ICON.roundToPx() }
    LaunchedEffect(app) {
        if (app.packageName !in icons) try {
            icons[app.packageName] = withContext(Dispatchers.IO) {
                pm.getApplicationIcon(app.packageName).toBitmap(size, size).asImageBitmap()
            }
        } catch (_: PackageManager.NameNotFoundException) {
            // Not installed
        }
    }
    val icon = icons[app.packageName]
    val strength by animateFloatAsState(if (icon == null) 0f else 1f)
    Box(Modifier.size(ICON).background(ink.copy(alpha = FAINT * (1 - strength)), CircleShape)) {
        if (icon != null) Image(icon, null, Modifier.alpha(strength))
    }
}

@Composable
private fun MissingIcon(ink: Color) =
    Box(Modifier.size(ICON).background(ink.copy(alpha = FAINT), CircleShape), Alignment.Center) { Icon(R.drawable.get, ink, size = 22.dp) }

private val ICON = 40.dp
