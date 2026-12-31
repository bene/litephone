package dev.bene.litephone.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.bene.litephone.R

/** One typeface, Ysabeau Office, in four sizes. */
object Type {
    private fun ysabeau(weight: Int) = FontFamily(
        Font(R.font.ysabeau, variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    )

    val clock = TextStyle(fontFamily = ysabeau(260), fontSize = 96.sp, lineHeight = 96.sp, letterSpacing = (-.01).em)
    val word = TextStyle(fontFamily = ysabeau(380), fontSize = 44.sp, lineHeight = 52.sp)
    val line = TextStyle(fontFamily = ysabeau(380), fontSize = 28.sp, lineHeight = 36.sp)
    val text = TextStyle(fontFamily = ysabeau(430), fontSize = 19.sp, lineHeight = 27.sp)
}
