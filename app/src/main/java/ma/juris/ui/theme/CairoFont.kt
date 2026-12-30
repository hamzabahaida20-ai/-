@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package ma.juris.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/** خط Cairo (متغيّر الوزن) لواجهة التطبيق. */
fun cairoFamily(ctx: Context): FontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font("fonts/Cairo.ttf", ctx.assets, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
    },
)
