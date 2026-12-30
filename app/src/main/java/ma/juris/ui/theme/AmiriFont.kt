package ma.juris.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** خط Amiri من assets/fonts؛ يرجع null إن لم يوجد الملف، فيبقى خط النظام. */
fun amiriFamily(ctx: Context): FontFamily? {
    val files = ctx.assets.list("fonts")?.toSet() ?: return null
    if ("Amiri-Regular.ttf" !in files) return null
    val fonts = mutableListOf(Font("fonts/Amiri-Regular.ttf", ctx.assets, FontWeight.Normal))
    if ("Amiri-Bold.ttf" in files) fonts += Font("fonts/Amiri-Bold.ttf", ctx.assets, FontWeight.Bold)
    return FontFamily(fonts)
}
