@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ma.juris.ui

import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.filled.School
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import ma.juris.data.SettingsStore
import ma.juris.ui.theme.AccentNames
import ma.juris.ui.theme.AccentPreview
import ma.juris.ui.theme.brand

@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = rememberApp()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val s by app.settings.flow.collectAsState(initial = SettingsStore.Settings())
    val laws by app.repo.laws.collectAsState(initial = emptyList())
    val versionName = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        SettingsHero()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsCard("الاختبار", Icons.Filled.School) {
                QuizTools(nav)
            }

            // ───────── المظهر ─────────
            SettingsCard("المظهر", Icons.Filled.Palette) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        Triple(0, "حسب النظام", Icons.Filled.Smartphone),
                        Triple(1, "فاتح", Icons.Filled.LightMode),
                        Triple(2, "ليلي", Icons.Filled.DarkMode),
                    ).forEach { (v, label, icon) ->
                        ModeButton(label, icon, s.themeMode == v, Modifier.weight(1f)) {
                            scope.launch { app.settings.setTheme(v) }
                        }
                    }
                }
            }

            // ───────── لوحة الألوان ─────────
            SettingsCard("لوحة الألوان", Icons.Filled.WaterDrop) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val shownAccent = if (s.accent == 2) 2 else 1
                    listOf(1, 2).forEach { i ->
                        AccentOption(AccentNames[i], AccentPreview[i].first, shownAccent == i, Modifier.weight(1f)) {
                            scope.launch { app.settings.setAccent(i) }
                        }
                    }
                }
            }

            SettingsCard("خط التطبيق", Icons.Filled.TextFields) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Cairo", "Amiri").forEachIndexed { i, name ->
                        FilterChip(s.appFont == i, { scope.launch { app.settings.setAppFont(i) } }, { Text(name) })
                    }
                }
            }

            // ───────── القراءة ─────────
            SettingsCard("القراءة", Icons.Filled.TextFields) {
                ReadingPreview(s.fontScale, s.lineSpacing, remember(s.readerFont) { ReaderFonts.resolve(ctx, s.readerFont) }, s.warmMode, s.warmStrength)
                SliderRow("حجم الخط", "${(s.fontScale * 100).roundToInt()}%", s.fontScale, 0.8f..1.8f) {
                    scope.launch { app.settings.setFontScale(it) }
                }
                SliderRow("المسافة بين الأسطر", String.format("%.1f", s.lineSpacing), s.lineSpacing, 1.4f..2.4f) {
                    scope.launch { app.settings.setLineSpacing(it) }
                }
            }

            // ───────── إبقاء الشاشة مضاءة ─────────
            KeepScreenOnCard(s.keepScreenOn) { scope.launch { app.settings.setKeepScreenOn(it) } }

            // ───────── القراءة الدافئة ─────────
            SettingsCard("القراءة الدافئة", Icons.Filled.WbTwilight) {
                Text("تخفيف الضوء الأزرق", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0 to "إيقاف", 1 to "في الوضع الليلي", 2 to "دائماً").forEach { (v, label) ->
                        PillChip(label, s.warmMode == v) { scope.launch { app.settings.setWarmMode(v) } }
                    }
                }
                if (s.warmMode != 0) {
                    SliderRow("شدة الدفء", "${(s.warmStrength * 100).roundToInt()}%", s.warmStrength, 0.1f..1f) {
                        scope.launch { app.settings.setWarmStrength(it) }
                    }
                }
            }

            // ───────── حول التطبيق ─────────
            SettingsCard("حول التطبيق", Icons.Filled.Info) {
                LegalNotice()
                HorizontalDivider(color = cs.outlineVariant)
                if (versionName.isNotBlank()) Text("الإصدار $versionName", fontWeight = FontWeight.Bold)
                Text(
                    "«الاختبارات القانونية» — اختبارات اختيار من متعدد تُصاغ في كل مرة من نصوص مواد القوانين المضمّنة في التطبيق (${laws.size} قانوناً)، " +
                        "دون بنك أسئلة جاهز، وبلا تكرار لما سبق عرضه. أداة للمراجعة والتدرّب، ولا تغني عن الرجوع إلى النصوص المنشورة في الجريدة الرسمية. " +
                        "يعمل التطبيق دون إنترنت ولا يجمع أي بيانات.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

}

// ───────────────────────── مكوّنات الإعدادات ─────────────────────────

/** ترويسة بحافة سفلية متموجة: العنوان يميناً، وميزان العدالة في الوسط، وترس داخل دائرة يساراً. */
@Composable
private fun SettingsHero() {
    val b = MaterialTheme.brand
    val wave = remember {
        GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.80f)
            cubicTo(w * 0.72f, h * 1.06f, w * 0.45f, h * 0.84f, w * 0.25f, h * 0.96f)
            cubicTo(w * 0.12f, h * 1.02f, w * 0.03f, h * 0.90f, 0f, h * 0.78f)
            close()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(wave)
            .background(Brush.verticalGradient(listOf(b.heroTop, b.heroBottom)))
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("الإعدادات", style = MaterialTheme.typography.headlineMedium, color = b.onHero, fontWeight = FontWeight.Bold)
                Text("خصّص التطبيق كما يناسبك", style = MaterialTheme.typography.bodyMedium, color = b.onHero.copy(alpha = 0.85f))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Balance, contentDescription = null, tint = b.onHero.copy(alpha = 0.22f), modifier = Modifier.size(72.dp))
            }
            Box(
                Modifier.size(68.dp).clip(CircleShape).background(b.onHero.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = b.onHero, modifier = Modifier.size(40.dp))
            }
        }
    }
}

@Composable
private fun SettingsSurface(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun RoundBadge(icon: ImageVector) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(42.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
    }
}

/** بطاقة قابلة للطي: الضغط على العنوان يخفي محتواها أو يظهره. */
@Composable
private fun SettingsCard(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(true) }
    SettingsSurface {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RoundBadge(icon)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(
                    if (expanded) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "طي" else "توسيع",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) content()
        }
    }
}

@Composable
private fun ModeButton(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) cs.primary else cs.surfaceVariant,
        contentColor = if (selected) cs.onPrimary else cs.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** زر اختيار بالشكل البيضوي نفسه المستعمل في «المظهر». */
@Composable
private fun PillChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) cs.primary else cs.surfaceVariant,
        contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
    }
}

@Composable
private fun AccentOption(name: String, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) cs.primaryContainer.copy(alpha = 0.45f) else cs.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(color))
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (selected) Icon(Icons.Filled.Check, contentDescription = "محدد", tint = cs.primary, modifier = Modifier.size(18.dp))
            else Spacer(Modifier.size(18.dp))
        }
    }
}

/** معاينة مباشرة لتأثير حجم الخط والمسافة. النص مجرّد مثال وليس نصاً قانونياً. */
@Composable
private fun ReadingPreview(fontScale: Float, lineSpacing: Float, family: FontFamily, warmMode: Int, warmStrength: Float) {
    val cs = MaterialTheme.colorScheme
    val size = 18f * fontScale
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.primaryContainer.copy(alpha = 0.6f))
            .warmFilter(warmMode, warmStrength)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "هكذا سيظهر نص المادة أثناء القراءة؛ اضبط الحجم والمسافة حتى تجد ما يريح عينيك.",
            fontSize = size.sp,
            lineHeight = (size * lineSpacing).sp,
            fontFamily = family,
            color = cs.onPrimaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = cs.primary, modifier = Modifier.size(44.dp))
    }
}

/** العنوان والقيمة، ثم زرّا + و− وبعدهما المنزلق المتدرّج. */
@Composable
private fun SliderRow(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val step = 0.1f
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(valueLabel, color = cs.primary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepButton(Icons.Filled.Add, "زيادة $title") { onChange((value + step).coerceIn(range.start, range.endInclusive)) }
            StepButton(Icons.Filled.Remove, "إنقاص $title") { onChange((value - step).coerceIn(range.start, range.endInclusive)) }
            Box(Modifier.width(2.dp).height(32.dp).background(cs.primary.copy(alpha = 0.5f)))
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.weight(1f),
                thumb = {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(cs.primary).border(3.dp, cs.surface, CircleShape))
                },
                track = {
                    Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(cs.primary.copy(alpha = 0.3f), cs.primary))),
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = cs.primary, contentColor = cs.onPrimary) {
        Box(Modifier.size(width = 44.dp, height = 34.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun KeepScreenOnCard(checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    SettingsSurface {
        Row(
            Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoundBadge(Icons.Filled.Visibility)
            Column(Modifier.weight(1f)) {
                Text("إبقاء الشاشة مضاءة أثناء القراءة", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text("لا ينطفئ الهاتف وأنت تقرأ مادة", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}
