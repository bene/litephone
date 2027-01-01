package dev.bene.litephone.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.bene.litephone.R

/** One typeface, Google Sans Flex with round ends. Its letters are drawn a little differently for each size. */
object Type {
    private fun style(size: Int, lineHeight: Float, weight: Int, spacing: Float) = TextStyle(
        fontFamily = FontFamily(
            Font(
                R.font.sans,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight), FontVariation.Setting("opsz", size.toFloat()),
                ),
            )
        ),
        fontSize = size.sp,
        lineHeight = lineHeight.em,
        // Exactly that high. Some Android versions would add space above and below on their own.
        lineHeightStyle = if (lineHeight < 1.45f) {
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both, LineHeightStyle.Mode.Tight)
        } else {
            LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
        },
        letterSpacing = spacing.em,
    )

    val clock = style(144, 1f, 560, -.035f)
    val headline = style(58, 1.02f, 600, -.03f)
    val title = style(44, 1.08f, 600, -.025f)
    val key = style(50, 1.2f, 600, 0f)

    /**
     * The names of the apps. They have to be as wide as they were measured, in any size and any script. So there is no
     * extra spacing, as Android also counts it for letters that it joins or leaves out.
     */
    val name = style(36, 1.2f, 600, 0f).copy(textMotion = TextMotion.Animated)
    val note = style(15, 1.3f, 500, 0f).copy(textMotion = TextMotion.Animated)

    /** What the sun does on a page. */
    val action = style(28, 1.2f, 600, -.012f)

    val line = style(22, 1.3f, 500, -.006f)
    val strong = style(20, 1.35f, 600, -.008f)
    val text = style(18, 1.45f, 450, 0f)
    val button = style(16, 1.3f, 600, 0f)

    /** How tall digits and capitals are, as a part of the font size. */
    const val CAPITALS = .716f
}
