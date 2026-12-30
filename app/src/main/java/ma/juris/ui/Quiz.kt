@file:OptIn(ExperimentalMaterial3Api::class)

package ma.juris.ui

import androidx.activity.compose.BackHandler
import ma.juris.data.SavedSession

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import ma.juris.data.LawEntity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import ma.juris.JurisApp
import ma.juris.core.ArabicText
import ma.juris.quiz.NONE_OPTION_TEXT
import ma.juris.quiz.QuizQuestion
import ma.juris.quiz.SeenSnapshot
import ma.juris.quiz.mixKinds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import ma.juris.data.SettingsStore
import ma.juris.ui.theme.brand

enum class Outcome { CORRECT, WRONG, BLANK }

/**
 * جلسة اختبار واحدة. الأسئلة تُولَّد في كل مرة من نصوص مواد القانون (ملف JSON الخاص به) بمحرك ديناميكي،
 * وتُخلَط ترتيباً وخيارات، ولا يُعاد سؤال سبق عرضه ما دامت صيغ جديدة ممكنة (سجل الأسئلة في user.db).
 * عدد الأسئلة 0 = اختبار مفتوح يتجدد باستمرار حتى يضغط المستخدم «إنهاء».
 * القاعدة: السؤال «صحيح» فقط إذا طابقت اختياراتك مجموعة الإجابات الصحيحة تماماً؛
 * الخيار الرابع «لا شيء مما سبق» لا يُجمع مع غيره؛ وترك السؤال دون اختيار = بدون جواب.
 */
class QuizViewModel(private val app: JurisApp, val keys: List<String>) : ViewModel() {
    /** قد يحمل المعرّف نطاق مواد: law~1~100 */
    val lawIds = keys.map { it.substringBefore('~') }
    private val range: IntRange? = keys.singleOrNull()?.split('~')?.takeIf { it.size == 3 }?.let { it[1].toInt()..it[2].toInt() }
    var style by mutableIntStateOf(0)
    var secondsLeft by mutableIntStateOf(0)
    var revealed by mutableStateOf(emptySet<Int>())
    val exam get() = style == 2
    fun reveal() { revealed = revealed + index; persist() }
    fun tick(n: Int) {
        secondsLeft = maxOf(secondsLeft - n, 0)
        if (secondsLeft == 0) finish() else if (secondsLeft % 10 == 0) persist()
    }
    /** معرّف الاختبار كما يُحفظ في السجل: قانون واحد أو قائمة معرّفات مفصولة بفواصل. */
    val lawKey: String get() = keys.joinToString(",")
    val multi: Boolean get() = lawIds.size > 1
    private val titles = HashMap<String, String>()
    private val labels = HashMap<String, String>()
    fun titleOf(id: String): String = titles[id] ?: lawTitle
    fun labelOf(id: String): String = labels[id] ?: lawLabel
    private var rotor = 0
    private val baseSnapshots = HashMap<String, SeenSnapshot>()
    var loading by mutableStateOf(true)
    var questions by mutableStateOf<List<QuizQuestion>>(emptyList())
    var index by mutableIntStateOf(0)
    var finished by mutableStateOf(false)
    var mode by mutableIntStateOf(0)
    var lawTitle by mutableStateOf("")
    var lawLabel by mutableStateOf("الفصل")
    /** العدد المطلوب؛ 0 = مفتوح. */
    var requested by mutableIntStateOf(20)
    var generating by mutableStateOf(false)
    val picked = mutableStateMapOf<Int, Set<String>>()

    private var maxIndex = 0
    private var session = 0
    private val shownMarked = HashSet<String>()
    private val sessionFps = HashSet<String>()
    private val sessionShown = HashMap<String, HashMap<String, Int>>()
    private val sessionKinds = HashMap<String, HashMap<String, MutableSet<String>>>()

    val endless: Boolean get() = requested == 0
    /** العدد الكلي المعروض في الشريط (بعد التقليص عند الإنهاء). */
    val total: Int get() = if (endless || finished) questions.size else maxOf(requested, 1)
    val isLast: Boolean get() = !endless && index >= requested - 1

    init {
        val s = app.sessions.current
        if (s != null && s.lawKey == lawKey) restore(s) else start()
    }

    private fun restore(s: SavedSession) {
        viewModelScope.launch {
            for (id in lawIds) app.repo.law(id)?.let { titles[id] = it.title; labels[id] = it.articleLabel }
            lawTitle = s.title
            lawLabel = if (multi) "المادة" else labels[lawIds.first()] ?: "الفصل"
            style = s.style; secondsLeft = s.secondsLeft; revealed = s.revealed
            mode = s.mode; requested = s.requested; index = s.index; maxIndex = s.maxIndex
            picked.putAll(s.picked)
            for (q in s.questions) {
                sessionFps.add(q.fingerprint)
                for (k in q.sources) {
                    sessionShown.getOrPut(q.lawId) { HashMap() }.merge(k, 1, Int::plus)
                    sessionKinds.getOrPut(q.lawId) { HashMap() }.getOrPut(k) { HashSet() }.add(q.kind.code)
                }
            }
            s.questions.take(s.maxIndex + 1).forEach { shownMarked.add(it.fingerprint) }
            rotor = s.questions.size % lawIds.size
            questions = s.questions
            loading = false
        }
    }

    private fun persist() {
        if (loading || finished || questions.isEmpty()) return
        app.sessions.save(SavedSession(lawKey, lawTitle, questions, picked.toMap(), index, maxIndex, mode, requested, style, secondsLeft, revealed))
    }

    fun start() {
        val my = ++session
        generating = false
        viewModelScope.launch {
            loading = true
            finished = false
            index = 0
            maxIndex = 0
            picked.clear()
            shownMarked.clear()
            sessionFps.clear()
            sessionShown.clear()
            sessionKinds.clear()
            baseSnapshots.clear()
            rotor = 0
            val s = app.settings.current()
            mode = s.quizMode
            requested = s.quizCount
            style = s.quizStyle
            secondsLeft = s.examMinutes * 60
            revealed = emptySet()
            titles.clear(); labels.clear()
            for (id in lawIds) {
                val law = app.repo.law(id) ?: continue
                titles[id] = law.title; labels[id] = law.articleLabel
            }
            lawTitle = if (multi) "اختبار متعدد القوانين (${lawIds.size})" else titles[lawIds.firstOrNull() ?: ""] ?: ""
            lawLabel = if (multi) "المادة" else labels[lawIds.firstOrNull() ?: ""] ?: "الفصل"
            range?.let { lawTitle += " (المواد ${it.first}–${it.last})" }
            val first = generate(if (requested == 0) BATCH else if (exam) requested else minOf(requested, BATCH), my)
            if (my != session) return@launch
            questions = first
            loading = false
            onShown()
        }
    }

    /** يولّد دفعة أسئلة جديدة بعيداً عما سبق عرضه وعما وُلّد في هذه الجلسة. */
    private suspend fun generate(n: Int, my: Int): List<QuizQuestion> {
        // جلسة سابقة (أُعيد الاختبار أو غُيّر) لا تكتب في حالة الجلسة الحالية
        if (my != session) return emptyList()
        val engines = lawIds.mapNotNull { id -> app.repo.quizEngine(id)?.let { id to it } }
        if (engines.isEmpty()) return emptyList()
        // توزيع الأسئلة بالتناوب على القوانين المختارة، ليتنوع الاختبار بين القوانين
        val perLaw = IntArray(engines.size)
        for (i in 0 until n) perLaw[(rotor + i) % engines.size]++
        rotor = (rotor + n) % engines.size
        val out = ArrayList<QuizQuestion>()
        for ((j, pair) in engines.withIndex()) {
            val (id, eng) = pair
            if (perLaw[j] == 0) continue
            val base = baseSnapshots[id] ?: app.repo.quizSnapshot(id).also { baseSnapshots[id] = it }
            val sShown = sessionShown.getOrPut(id) { HashMap() }
            val sKinds = sessionKinds.getOrPut(id) { HashMap() }
            val shown = HashMap(base.articleShown)
            for ((k, v) in sShown) shown.merge(k, v, Int::plus)
            val kinds = HashMap<String, MutableSet<String>>()
            for ((k, v) in base.articleKinds) kinds[k] = HashSet(v)
            for ((k, v) in sKinds) kinds.getOrPut(k) { HashSet() }.addAll(v)
            val snap = SeenSnapshot(base.fingerprints + sessionFps, shown, kinds, base.articleWrong)
            val got = withContext(Dispatchers.Default) { eng.generate(perLaw[j], snap, Random()) { n ->
                range == null || n.takeWhile { it.isDigit() }.toIntOrNull()?.let { it in range } == true
            } }
            if (my != session) return emptyList()
            for (q in got) {
                sessionFps.add(q.fingerprint)
                for (k in q.sources) { sShown.merge(k, 1, Int::plus); sKinds.getOrPut(k) { HashSet() }.add(q.kind.code) }
            }
            out.addAll(got)
        }
        return mixKinds(out, questions.lastOrNull()?.kind)
    }

    /** يُستدعى كلما ظهر سؤال: يسجّله في سجل الأسئلة، ويجلب الدفعة التالية مسبقاً عند الاقتراب من النهاية. */
    fun onShown() {
        val q = questions.getOrNull(index) ?: return
        if (index > maxIndex) maxIndex = index
        persist()
        if (shownMarked.add(q.fingerprint)) viewModelScope.launch { app.repo.quizMarkShown(q) }
        val want = if (endless) Int.MAX_VALUE else requested
        if (!generating && questions.size < want && index >= questions.size - 4) {
            val my = session
            generating = true   // قبل الإطلاق مباشرة، حتى لا تبدأ دفعتان متزامنتان
            viewModelScope.launch {
                val need = if (endless) BATCH else minOf(BATCH, requested - questions.size)
                val more = if (need > 0) generate(need, my) else emptyList()
                if (my == session) {
                    if (more.isNotEmpty()) questions = questions + (if (endless) more else more.take(requested - questions.size))
                    else if (!endless) requested = questions.size   // القانون لا يتّسع لأكثر من ذلك
                    generating = false
                }
            }
        }
    }

    /** هل يوجد سؤال تالٍ جاهز؟ */
    val hasNext: Boolean get() = index + 1 < questions.size

    fun finish() {
        if (finished) return
        if (endless || (!exam && questions.size > maxIndex + 1)) questions = questions.take(maxIndex + 1)
        finished = true
        app.sessions.clear()
        val snapshot = questions.toList()
        // نحسب النتائج الآن (على الإجابات الحالية) ثم نكتب في الخلفية
        val outcomes = snapshot.indices.map { outcome(it) }
        val answered = outcomes.count { it != Outcome.BLANK }
        val correct = outcomes.count { it == Outcome.CORRECT }
        val wrongRefs = snapshot.indices
            .filter { outcomes[it] == Outcome.WRONG }
            .flatMap { snapshot[it].sources }
            .distinct()
        val title = lawTitle
        val modeName = if (mode == 1) "canadian" else "normal"
        viewModelScope.launch {
            snapshot.forEachIndexed { i, q ->
                when (outcomes[i]) {
                    Outcome.CORRECT -> app.repo.quizRecordOutcome(q, true)
                    Outcome.WRONG -> app.repo.quizRecordOutcome(q, false)
                    Outcome.BLANK -> {}
                }
            }
            // الاختبار الذي لم يُجَب فيه أي سؤال لا يُسجَّل
            if (answered > 0) {
                app.repo.recordResult(lawKey, title, modeName, snapshot.size, correct, wrongRefs)
            }
        }
    }

    /**
     * اختيار خيار: الخيار الأخير («لا شيء مما سبق») يُلغي غيره ولا يُجمع معه؛ واختيار عبارة يُلغي الخيار الأخير.
     * الضغط ثانية على الخيار المختار يلغي اختياره.
     */
    fun select(optionId: String) {
        if (index in revealed) return
        val q = questions.getOrNull(index) ?: return
        // «لا شيء مما سبق» وحدها تُلغي غيرها
        val noneId = q.options.firstOrNull { it.text == NONE_OPTION_TEXT }?.id ?: "__none__"
        val cur = picked[index].orEmpty()
        picked[index] = when {
            optionId == noneId -> if (noneId in cur) emptySet() else setOf(noneId)
            optionId in cur -> cur - optionId
            else -> (cur - noneId) + optionId
        }
        persist()
    }

    fun outcome(i: Int): Outcome {
        val sel = picked[i].orEmpty()
        if (sel.isEmpty()) return Outcome.BLANK
        return if (sel == questions[i].correct) Outcome.CORRECT else Outcome.WRONG
    }

    val correctCount: Int get() = questions.indices.count { outcome(it) == Outcome.CORRECT }
    val wrongCount: Int get() = questions.indices.count { outcome(it) == Outcome.WRONG }
    val blankCount: Int get() = questions.indices.count { outcome(it) == Outcome.BLANK }

    /** النظام العادي: +1 للصحيح فقط. النظام الكندي: +1 للصحيح و −1 للخاطئ، والمتروك 0. */
    val score: Int get() = correctCount - if (mode == 1) wrongCount else 0

    companion object {
        private const val BATCH = 20
        fun factory(app: JurisApp, lawIds: List<String>): ViewModelProvider.Factory = viewModelFactory {
            initializer { QuizViewModel(app, lawIds) }
        }
    }
}

// ───────────────────────── قائمة القوانين المتاحة للاختبار ─────────────────────────

@Composable
fun QuizzesScreen(nav: NavHostController) {
    val app = rememberApp()
    val laws by app.repo.laws.collectAsState(initial = emptyList())
    val settings by app.settings.flow.collectAsState(initial = SettingsStore.Settings())
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    val historyTotal by app.repo.quizHistoryTotal.collectAsState(initial = 0)
    var clearDialog by remember { mutableStateOf(false) }
    // كل قانون محمّل في التطبيق له اختبار: تُولَّد أسئلته من نص مواده نفسه
    val withQuiz = laws
    val shown = remember(withQuiz, q) {
        if (q.isBlank()) withQuiz else {
            val n = ArabicText.normalize(q)
            withQuiz.filter { ArabicText.normalize(it.title).contains(n) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHero("الاختبارات", "اختبر فهمك للقوانين المغربية", Icons.Filled.School, iconSize = 72) {
            HeroSearchField(q, { q = it }, "بحث عن اختبار...")
        }
        when {
            withQuiz.isEmpty() && app.preparing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("جارٍ تجهيز القوانين لأول مرة…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            withQuiz.isEmpty() -> EmptyState(
                "لا توجد اختبارات متاحة بعد. تظهر هنا القوانين المحمّلة في التطبيق، وتُولَّد أسئلتها من نص موادّها.",
                icon = Icons.Filled.School,
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // شريط الإحصاءات: عدد الاختبارات المتاحة وعدد أسئلة كل اختبار
                item {
                    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            QuizStat(Icons.Filled.BarChart, "${withQuiz.size}", "قوانين للاختبار", Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(44.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            QuizStat(Icons.Filled.EmojiEvents, if (settings.quizCount == 0) "مفتوح" else "${settings.quizCount}", if (settings.quizCount == 0) "اختبار بلا نهاية" else "سؤالاً في كل اختبار", Modifier.weight(1f))
                        }
                    }
                }
                app.sessions.current?.let { s ->
                    item {
                        FlatCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("اختبار غير مكتمل: ${s.title}", fontWeight = FontWeight.Bold)
                                Text("السؤال ${s.index + 1}" + if (s.requested > 0) " من ${s.requested}" else "")
                                Row {
                                    Button(onClick = { nav.navigate("quiz/${s.lawKey}") }) { Text("متابعة الاختبار") }
                                    TextButton(onClick = { app.sessions.clear() }) { Text("تجاهل") }
                                }
                            }
                        }
                    }
                }
                if (shown.isEmpty()) item { EmptyState("لا يوجد اختبار بهذا الاسم.", icon = Icons.Filled.Search) }
                items(shown.chunked(2), key = { row -> row.first().id }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { law ->
                            QuizGradientCard(
                                law = law,
                                subtitle = "أسئلة متجددة",
                                onClick = { nav.navigate("quiz/${law.id}") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                // إعدادات الاختبار: تظهر هنا فقط (عدد الأسئلة يُكتب بالضغط عليه، ونظام التنقيط يُختار من قائمة)
                item {
                    var countDialog by remember { mutableStateOf(false) }
                    var modeMenu by remember { mutableStateOf(false) }
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                QuickSetting(Icons.Filled.Checklist, "عدد الأسئلة", if (settings.quizCount == 0) "مفتوح" else "${settings.quizCount}", Modifier.weight(1f)) { countDialog = true }
                                Box(Modifier.width(1.dp).height(40.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                Box(Modifier.weight(1f)) {
                                    QuickSetting(
                                        Icons.Filled.Calculate, "نظام التنقيط", if (settings.quizMode == 1) "كندي" else "عادي", Modifier.fillMaxWidth(),
                                    ) { modeMenu = true }
                                    DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("عادي: +1 للصحيح، 0 للخاطئ أو المتروك") },
                                            onClick = { modeMenu = false; scope.launch { app.settings.setQuizMode(0) } },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("كندي: +1 للصحيح، −1 للخاطئ، 0 للمتروك") },
                                            onClick = { modeMenu = false; scope.launch { app.settings.setQuizMode(1) } },
                                        )
                                    }
                                }
                            }
                            Text(
                                "تُصاغ الأسئلة في كل مرة من نصوص مواد القانون نفسه، ولا يُعاد سؤال سبق عرضه ما دامت صيغ جديدة ممكنة. " +
                                    "اكتب 0 في «عدد الأسئلة» لاختبار مفتوح يتجدد حتى تضغط «إنهاء».",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "سجل الأسئلة السابقة: $historyTotal سؤالاً",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                                )
                                TextButton(onClick = { clearDialog = true }, enabled = historyTotal > 0) { Text("مسح السجل") }
                            }
                        }
                    }
                    if (countDialog) {
                        var text by remember { mutableStateOf(settings.quizCount.toString()) }
                        AlertDialog(
                            onDismissRequest = { countDialog = false },
                            title = { Text("عدد أسئلة الاختبار") },
                            text = {
                                OutlinedTextField(
                                    value = text,
                                    onValueChange = { v -> text = digitsOnly(v).take(3) },
                                    singleLine = true,
                                    label = { Text("من 1 إلى 500، أو 0 لاختبار مفتوح") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    val n = text.toIntOrNull()
                                    if (n != null && n >= 0) scope.launch { app.settings.setQuizCount(n.coerceIn(0, 500)) }
                                    countDialog = false
                                }) { Text("حفظ") }
                            },
                            dismissButton = { TextButton(onClick = { countDialog = false }) { Text("إلغاء") } },
                        )
                    }
                    if (clearDialog) {
                        AlertDialog(
                            onDismissRequest = { clearDialog = false },
                            title = { Text("مسح سجل الأسئلة؟") },
                            text = { Text("بعد المسح قد تظهر لك أسئلة سبق أن رأيتها، ويبدأ ترجيح المواد الأقل ظهوراً من جديد.") },
                            confirmButton = {
                                TextButton(onClick = { scope.launch { app.repo.quizHistoryClear() }; clearDialog = false }) { Text("مسح") }
                            },
                            dismissButton = { TextButton(onClick = { clearDialog = false }) { Text("إلغاء") } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizStat(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(30.dp))
        Spacer(Modifier.size(10.dp))
        Column {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
            Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun QuickSetting(icon: ImageVector, title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.labelSmall, color = cs.onPrimaryContainer.copy(alpha = 0.8f))
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
    }
}

/** بطاقة اختبار بتدرّج لوني: أيقونة القانون في أعلى اليمين، الاسم وعدد الأسئلة، ودائرة بيضاء بسهم في أسفل اليسار. */
@Composable
private fun QuizGradientCard(law: LawEntity, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (c1, c2) = lawGradient(law.id)
    Box(
        modifier
            .height(150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(c1, c2)))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(lawIcon(law.id), contentDescription = null, tint = Color.White.copy(alpha = 0.95f), modifier = Modifier.size(34.dp))
            Column {
                Text(law.title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c2, modifier = Modifier.size(22.dp))
        }
    }
}

// ───────────────────────── شاشة الاختبار ─────────────────────────

@Composable
fun QuizScreen(nav: NavHostController, lawIds: String) {
    val app = rememberApp()
    val ids = remember(lawIds) { lawIds.split(',').filter { it.isNotBlank() } }
    val vm: QuizViewModel = viewModel(key = "quiz-$lawIds", factory = QuizViewModel.factory(app, ids))

    var confirmExit by remember { mutableStateOf(false) }
    val running = !vm.loading && !vm.finished && vm.questions.isNotEmpty()
    BackHandler(enabled = running) { confirmExit = true }
    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("الخروج من الاختبار؟") },
        text = { Text("يمكنك حفظ تقدمك ومتابعته لاحقاً.") },
        confirmButton = { TextButton(onClick = { confirmExit = false; nav.popBackStack() }) { Text("حفظ والخروج") } },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmExit = false; app.sessions.clear(); nav.popBackStack() }) { Text("خروج دون حفظ") }
                TextButton(onClick = { confirmExit = false }) { Text("متابعة") }
            }
        },
    )

    Column(Modifier.fillMaxSize()) {
        AppTopBar(if (vm.lawTitle.isNotEmpty()) vm.lawTitle else "الاختبار", onBack = { if (running) confirmExit = true else nav.popBackStack() })
        when {
            vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            vm.questions.isEmpty() -> EmptyState("تعذّر توليد أسئلة من نص هذا القانون. تأكد من أن مواده محمّلة في التطبيق.", icon = Icons.Filled.School)
            vm.finished -> QuizResult(nav, vm)
            else -> QuizQuestionPage(vm)
        }
    }
}

@Composable
private fun QuizQuestionPage(vm: QuizViewModel) {
    LaunchedEffect(vm.index, vm.questions.size) { vm.onShown() }
    val q = vm.questions[vm.index]
    val sel = vm.picked[vm.index].orEmpty()
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val shownAnswer = vm.index in vm.revealed
    var grid by remember { mutableStateOf(false) }
    if (vm.exam) {
        LaunchedEffect(Unit) {
            var last = android.os.SystemClock.elapsedRealtime()
            while (!vm.finished) {
                kotlinx.coroutines.delay(500)
                val n = ((android.os.SystemClock.elapsedRealtime() - last) / 1000).toInt()
                if (n > 0) { last += n * 1000L; vm.tick(n) }
            }
        }
    }
    if (grid) QuestionGrid(vm) { grid = false }
    Column(Modifier.fillMaxSize()) {
        if (vm.exam) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("الوقت المتبقي: %d:%02d".format(vm.secondsLeft / 60, vm.secondsLeft % 60), fontWeight = FontWeight.Bold, color = if (vm.secondsLeft < 60) cs.error else cs.primary)
            TextButton(onClick = { grid = true }) { Text("الأسئلة") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = cs.primaryContainer) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(vm.lawTitle, style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer.copy(alpha = 0.75f))
                            Text("السؤال ${vm.index + 1}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                        }
                        Surface(shape = CircleShape, color = cs.surface) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.School, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                Text(if (vm.endless) "${vm.index + 1}" else "${vm.index + 1} / ${vm.total}", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                            }
                        }
                    }
                    if (!vm.endless) LinearProgressIndicator(
                        progress = { (vm.index + 1f) / vm.total },
                        modifier = Modifier.fillMaxWidth(),
                        color = cs.primary,
                        trackColor = cs.onPrimaryContainer.copy(alpha = 0.15f),
                    )
                }
            }
            FlatCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.reference.isNotEmpty()) {
                        Text(
                            q.reference,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        q.text,
                        style = MaterialTheme.typography.titleMedium,
                        lineHeight = MaterialTheme.typography.titleMedium.lineHeight * 1.25f,
                    )
                }
            }
            Text(
                "اختر كل العبارات الصحيحة من الخيارات 1 إلى 3، والخيار الرابع إن انطبق. " +
                    if (vm.mode == 1) "صحيحة +1 • خاطئة −1 • بدون جواب 0" else "صحيحة +1 • خاطئة 0 • بدون جواب 0",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            // الخيارات 1 إلى 3 عبارات، والرابع ثابت دائماً: «لا شيء مما سبق»
            q.options.forEachIndexed { i, o ->
                NumberedChoice(i + 1, o.text, checked = o.id in sel, emphasized = i == q.options.lastIndex) { vm.select(o.id) }
            }
            if (shownAnswer) {
                val ok = vm.outcome(vm.index) == Outcome.CORRECT
                Text(if (ok) "✓ إجابة صحيحة" else "✗ إجابة خاطئة", fontWeight = FontWeight.Bold, color = if (ok) MaterialTheme.brand.success else cs.error)
                Text("الصحيح: " + q.options.indices.filter { q.options[it].id in q.correct }.joinToString("، ") { "${it + 1}" })
                Text(q.explanation)
                TextButton(onClick = { reportQuestion(ctx, q, vm.titleOf(q.lawId)) }) { Text("الإبلاغ عن السؤال") }
            }
        }
        Surface(shadowElevation = 12.dp, color = cs.surface, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
          Column {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { vm.index-- },
                    enabled = vm.index > 0,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("السابق")
                }
                val check = vm.style == 1 && sel.isNotEmpty() && !shownAnswer
                val last = vm.isLast
                val waiting = !last && !vm.hasNext
                Button(
                    onClick = { if (check) vm.reveal() else if (last) { if (vm.exam) grid = true else vm.finish() } else vm.index++ },
                    enabled = check || !waiting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(if (check) "تحقق" else if (last) "إنهاء الاختبار" else if (waiting) "جارٍ التوليد…" else if (sel.isEmpty()) "تخطّي" else "التالي")
                    if (!last && !waiting) {
                        Spacer(Modifier.size(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (vm.endless) {
                TextButton(onClick = { vm.finish() }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("إنهاء الاختبار وعرض النتيجة")
                }
            }
          }
        }
    }
}

@Composable
private fun NumberedChoice(number: Int, text: String, checked: Boolean, emphasized: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (checked) cs.primaryContainer else cs.surface,
        border = BorderStroke(if (checked) 1.5.dp else 1.dp, if (checked) cs.primary else cs.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(if (checked) cs.primary else cs.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text("$number", fontWeight = FontWeight.Bold, color = if (checked) cs.onPrimary else cs.onSurfaceVariant)
            }
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
                color = if (checked) cs.onPrimaryContainer else cs.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ───────────────────────── النتيجة والمراجعة ─────────────────────────

@Composable
private fun QuizResult(nav: NavHostController, vm: QuizViewModel) {
    val app = rememberApp()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val b = MaterialTheme.brand
    val total = vm.questions.size

    fun openSource(src: String, srcLawId: String) {
        scope.launch {
            val list = app.repo.articles(srcLawId)
            val key = ArabicText.articleKey(src)
            val i = list.indexOfFirst { it.number == src || it.numberKey == key }
            if (i >= 0) nav.navigate("preview/$srcLawId/$i")
            else Toast.makeText(ctx, "تعذّر العثور على المادة", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            FlatCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("نتيجتك", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    Text("${vm.score} / $total", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = cs.primary)
                    Text(
                        if (vm.mode == 1) "النظام الكندي: +1 للصحيح، −1 للخاطئ، 0 لما تركته" else "النظام العادي: +1 للصحيح، 0 للخاطئ أو المتروك",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.size(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat("صحيحة", vm.correctCount, b.success)
                        Stat("خاطئة", vm.wrongCount, cs.error)
                        Stat("بدون جواب", vm.blankCount, cs.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.start() }, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("اختبار جديد")
                }
                OutlinedButton(onClick = { nav.popBackStack() }, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large) {
                    Text("قانون آخر")
                }
            }
        }
        item { SectionTitle("مراجعة الإجابات") }
        items(total) { i ->
            val q = vm.questions[i]
            val out = vm.outcome(i)
            val sel = vm.picked[i].orEmpty()
            FlatCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val (icon, tint, label) = when (out) {
                            Outcome.CORRECT -> Triple(Icons.Filled.CheckCircle, b.success, "إجابة صحيحة")
                            Outcome.WRONG -> Triple(Icons.Filled.Cancel, cs.error, "إجابة خاطئة")
                            Outcome.BLANK -> Triple(Icons.Filled.RemoveCircleOutline, cs.onSurfaceVariant, "بدون جواب")
                        }
                        Icon(icon, contentDescription = null, tint = tint)
                        Text("${i + 1}. $label", fontWeight = FontWeight.Bold, color = tint)
                    }
                    Text(q.text, style = MaterialTheme.typography.titleSmall)
                    q.options.forEach { o ->
                        val isCorrect = o.id in q.correct
                        val chosen = o.id in sel
                        val tint = when {
                            isCorrect -> b.success
                            chosen -> cs.error
                            else -> cs.onSurfaceVariant
                        }
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                if (isCorrect) Icons.Filled.CheckCircle else if (chosen) Icons.Filled.Cancel else Icons.Filled.RemoveCircleOutline,
                                contentDescription = if (isCorrect) "صحيح" else if (chosen) "اخترته وهو خاطئ" else "خاطئ",
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                o.text + if (chosen) "  (اختيارك)" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCorrect || chosen) tint else cs.onSurface,
                                fontWeight = if (isCorrect) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                    if (q.sources.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.MenuBook, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                            Text(
                                "السند القانوني: " + q.sources.joinToString("، ") { articleTitle(vm.labelOf(q.lawId), it) } + " من " + vm.titleOf(q.lawId),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                            )
                        }
                    }
                    if (q.explanation.isNotBlank()) {
                        Surface(shape = MaterialTheme.shapes.medium, color = cs.surfaceVariant) {
                            Text(q.explanation, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(12.dp))
                        }
                    }
                    TextButton(onClick = { reportQuestion(ctx, q, vm.titleOf(q.lawId)) }) { Text("الإبلاغ عن السؤال") }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        q.sources.forEach { src ->
                            TextButton(onClick = { openSource(src, q.lawId) }) {
                                Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("فتح المادة $src")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.size(12.dp)) }
    }
}

@Composable
private fun Stat(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** أدوات الاختبار المعروضة في الإعدادات: الإحصائيات، نمط الاختبار، النطاق، والاختبار متعدد القوانين. */
@Composable
fun QuizTools(nav: NavHostController) {
    val app = rememberApp()
    val withQuiz by app.repo.laws.collectAsState(initial = emptyList())
    val settings by app.settings.flow.collectAsState(initial = SettingsStore.Settings())
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { nav.navigate("stats") }, modifier = Modifier.fillMaxWidth()) { Text("الإحصائيات") }
        QuizStyleOptions(nav, withQuiz, settings)
                    var pickDialog by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(
                            onClick = { nav.navigate("quiz/" + withQuiz.joinToString(",") { it.id }) },
                            enabled = withQuiz.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { Text("اختبار شامل لكل القوانين") }
                        OutlinedButton(onClick = { pickDialog = true }, enabled = withQuiz.isNotEmpty(), modifier = Modifier.weight(1f)) {
                            Text("اختر قوانين")
                        }
                    }
                    if (pickDialog) {
                        var picked by remember { mutableStateOf(emptySet<String>()) }
                        AlertDialog(
                            onDismissRequest = { pickDialog = false },
                            title = { Text("اختر القوانين للاختبار") },
                            text = {
                                Column(Modifier.verticalScroll(rememberScrollState())) {
                                    withQuiz.forEach { law ->
                                        Row(
                                            Modifier.fillMaxWidth().clickable {
                                                picked = if (law.id in picked) picked - law.id else picked + law.id
                                            }.padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(checked = law.id in picked, onCheckedChange = null)
                                            Spacer(Modifier.size(8.dp))
                                            Text(law.title, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = picked.isNotEmpty(),
                                    onClick = {
                                        pickDialog = false
                                        nav.navigate("quiz/" + withQuiz.filter { it.id in picked }.joinToString(",") { it.id })
                                    },
                                ) { Text("ابدأ (${picked.size})") }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    picked = if (picked.size == withQuiz.size) emptySet() else withQuiz.map { it.id }.toSet()
                                }) { Text(if (picked.size == withQuiz.size) "إلغاء التحديد" else "تحديد الكل") }
                            },
                        )
                    }
    }
}
