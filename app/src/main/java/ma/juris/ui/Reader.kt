@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package ma.juris.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import ma.juris.JurisApp
import ma.juris.data.ArticleEntity
import ma.juris.data.LawEntity
import ma.juris.data.SettingsStore
import ma.juris.ui.theme.brand

/**
 * [preview] = معاينة مادة واحدة فقط (تُفتح من مراجعة الاختبار): بلا تنقل بين المواد، ولا نسخ،
 * ولا مشاركة، ولا تحديد للنص، ويبقى زر الرجوع فقط.
 */
@Composable
fun ReaderScreen(nav: NavHostController, lawId: String, startOrdinal: Int, preview: Boolean = false) {
    val app = rememberApp()
    val settings by app.settings.flow.collectAsState(initial = SettingsStore.Settings())
    var law by remember { mutableStateOf<LawEntity?>(null) }
    var articles by remember { mutableStateOf<List<ArticleEntity>?>(null) }
    LaunchedEffect(lawId) {
        law = app.repo.law(lawId)
        articles = app.repo.articles(lawId)
    }
    val list = articles
    val l = law

    Column(Modifier.fillMaxSize()) {
        when {
            list == null || l == null -> {
                AppTopBar("…", onBack = { nav.popBackStack() })
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            list.isEmpty() -> {
                AppTopBar(l.title, onBack = { nav.popBackStack() })
                EmptyState("لا توجد مواد في هذا القانون.")
            }
            preview -> {
                val one = list.getOrElse(startOrdinal) { list.first() }
                ReaderContent(nav, app, l, listOf(one), 0, settings, preview = true)
            }
        }
    }
}

@Composable
private fun ColumnScope.ReaderContent(
    nav: NavHostController,
    app: JurisApp,
    law: LawEntity,
    list: List<ArticleEntity>,
    startOrdinal: Int,
    settings: SettingsStore.Settings,
    preview: Boolean = false,
) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = startOrdinal.coerceIn(0, list.lastIndex)) { list.size }

    val readerFamily = remember(settings.readerFont) { ReaderFonts.resolve(ctx, settings.readerFont) }
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        val previous = view.keepScreenOn
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = previous }
    }

    AppTopBar(title = law.title, onBack = { nav.popBackStack() })

    // الترتيب الحقيقي للمواد كما استُورد (يشمل «مكرر» والمواد ذات الفقرات)؛ التنقل يتبع هذا الترتيب حرفياً.
    HorizontalPager(
        state = pager,
        modifier = Modifier.weight(1f).fillMaxWidth().warmFilter(settings.warmMode, settings.warmStrength),
        key = { list[it].id },
    ) { page -> ArticlePage(law, list[page], page, law.articleCount, settings.fontScale, settings.lineSpacing, readerFamily, selectable = !preview) }

}

@Composable
private fun ArticlePage(law: LawEntity, a: ArticleEntity, index: Int, total: Int, fontScale: Float, lineSpacing: Float, family: FontFamily, selectable: Boolean = true) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ArticleHeader(law, a, index, total)
        FlatCard(Modifier.fillMaxWidth()) {
            val body: @Composable () -> Unit = {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.FormatQuote, contentDescription = null, tint = MaterialTheme.brand.accent, modifier = Modifier.size(30.dp))
                    ArticleBody(a.text, fontScale, lineSpacing, family)
                }
            }
            // التحديد (نسخ بالإصبع) مسموح فقط في القراءة العادية
            if (selectable) SelectionContainer { body() } else body()
        }
        SourceNote(law)
        Spacer(Modifier.size(6.dp))
    }
}
