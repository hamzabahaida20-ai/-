package ma.juris.data

import ma.juris.quiz.BankItem
import ma.juris.quiz.LawIndex
import ma.juris.quiz.QuizEngine
import ma.juris.quiz.QuizQuestion
import ma.juris.quiz.SeenSnapshot
import ma.juris.quiz.SrcArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class Repository(
    val legal: LegalDatabase,
    val user: UserDatabase,
    val settings: SettingsStore,
    /** أسئلة الإكمال المكتوبة يدوياً (assets/completion.tsv). */
    private val completionBank: Lazy<List<BankItem>>,
) {
    companion object {
        const val QUIZ_HISTORY_MAX = 30_000

        /** النصوص الثمانية للإصدار الأول. تُملأ بياناتها (المواد والمصدر والتواريخ) من حزم رسمية يستوردها المستخدم. */
        val CATALOG = listOf(
            Triple("civil-procedure", "قانون المسطرة المدنية", "المادة"),
            Triple("criminal-procedure", "قانون المسطرة الجنائية", "المادة"),
            Triple("obligations-contracts", "ظهير الالتزامات والعقود", "الفصل"),
            Triple("family-code", "مدونة الأسرة", "المادة"),
            Triple("labor-code", "مدونة الشغل", "المادة"),
            Triple("constitution", "الدستور المغربي", "الفصل"),
            Triple("penal-code", "القانون الجنائي", "الفصل"),
        )
    }

    // ---------- القوانين والمواد ----------
    /** القوانين الموجودة فعلياً في قاعدة البيانات فقط (ذات مواد محمّلة)؛ لا تُعرض القوانين الفارغة ولا النصوص التجريبية. */
    val laws: Flow<List<LawEntity>> = legal.laws().observeLaws().map { list ->
        list.filter { it.articleCount > 0 && !it.isSample }
    }

    suspend fun ensureSeed() {
        // صف قديم لقانون لم تعد له حزمة (من إصدارات سابقة): يُحذف إن كان فارغاً
        legal.laws().getLaw("judicial-organization")?.takeIf { it.articleCount == 0 }?.let { legal.laws().deleteLaw(it.id) }
        legal.laws().insertLawsIgnore(
            CATALOG.mapIndexed { i, (id, title, label) ->
                LawEntity(id = id, title = title, articleLabel = label, sortOrder = i)
            }
        )
    }

    suspend fun law(id: String): LawEntity? = legal.laws().getLaw(id)

    /** يعيد حساب «عدد المواد» لكل قانون وفق قاعدة ArticleCounter (للقوانين المستوردة سابقاً أيضاً). */
    suspend fun recountLaws() {
        for (l in legal.laws().getLaws()) {
            val nums = legal.articles().numbers(l.id)
            if (nums.isEmpty()) continue
            val n = ma.juris.core.ArticleCounter.count(nums)
            if (n != l.articleCount) legal.laws().setCount(l.id, n)
        }
    }

    /** يحذف أي نص تجريبي بقي من نسخ سابقة من التطبيق. */
    suspend fun purgeSamples() {
        legal.laws().getLaws().filter { it.isSample }.forEach { clearLaw(it.id) }
    }

    suspend fun articles(lawId: String): List<ArticleEntity> = legal.articles().getArticles(lawId)

    /** حذف نص (تجريبي عادةً). النصوص الثمانية الأساسية تُفرَّغ فقط ويبقى سجلها في القائمة. */
    suspend fun clearLaw(lawId: String) {
        legal.articles().deleteByLaw(lawId)
        if (CATALOG.any { it.first == lawId }) {
            val l = legal.laws().getLaw(lawId)
            if (l != null) {
                legal.laws().upsertLaw(
                    LawEntity(id = l.id, title = l.title, articleLabel = l.articleLabel, sortOrder = l.sortOrder)
                )
            }
        } else {
            legal.laws().deleteLaw(lawId)
        }
    }

    // ---------- الاختبارات الديناميكية ----------
    private val quizEngines = HashMap<String, Pair<String, QuizEngine>>()

    /**
     * محرك أسئلة القانون، مبنيّ من مواده المخزّنة (المستوردة من ملف JSON الخاص به). يُخزَّن مؤقتاً
     * ويُعاد بناؤه تلقائياً إذا تغيّرت مواد القانون (تحديث حزمة).
     */
    suspend fun quizEngine(lawId: String): QuizEngine? = withContext(Dispatchers.Default) {
        val law = law(lawId) ?: return@withContext null
        // إصابة الذاكرة المؤقتة: لا تُحمَّل نصوص المواد إطلاقاً
        val key = law.contentHash
        if (key.isNotEmpty()) {
            synchronized(quizEngines) { quizEngines[lawId]?.takeIf { it.first == key }?.let { return@withContext it.second } }
        }
        val arts = articles(lawId)
        if (arts.isEmpty()) return@withContext null
        val idx = LawIndex(lawId, law.title, law.articleLabel, arts.map { SrcArticle(it.number, it.numberKey, it.text) })
        val eng = QuizEngine(idx, completionBank.value)
        // بلا بصمة مخزّنة لا نخزّن المحرك (لا نضمن أنه ما زال مطابقاً للمحتوى)
        if (key.isNotEmpty()) synchronized(quizEngines) { quizEngines[lawId] = key to eng }
        eng
    }

    /** ما سبق عرضه للمستخدم في هذا القانون، لتوجيه التوليد بعيداً عن التكرار. */
    suspend fun quizSnapshot(lawId: String): SeenSnapshot = withContext(Dispatchers.IO) {
        val rows = user.quizSeen().forLaw(lawId)
        val fps = HashSet<String>(rows.size * 2)
        val shown = HashMap<String, Int>()
        val kinds = HashMap<String, MutableSet<String>>()
        val wrong = HashMap<String, Int>()
        for (r in rows) {
            fps.add(r.fp)
            for (k in r.sources.split(';')) {
                if (k.isEmpty()) continue
                shown.merge(k, r.timesShown, Int::plus)
                kinds.getOrPut(k) { HashSet() }.add(r.kind)
                if (r.wrongCount > 0) wrong.merge(k, r.wrongCount, Int::plus)
            }
        }
        SeenSnapshot(fps, shown, kinds, wrong)
    }

    /** يسجّل أن السؤال عُرض للمستخدم (يُستدعى عند ظهوره على الشاشة). */
    suspend fun quizMarkShown(q: QuizQuestion) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val dao = user.quizSeen()
        val old = dao.get(q.lawId, q.fingerprint)
        if (old == null) {
            dao.upsert(QuizSeenEntity(q.lawId, q.fingerprint, q.kind.code, q.sources.joinToString(";"), now, now, 1, 0, 0))
            val n = dao.count(q.lawId)
            if (n > QUIZ_HISTORY_MAX) dao.pruneOldest(q.lawId, n - QUIZ_HISTORY_MAX + QUIZ_HISTORY_MAX / 10)
        } else dao.upsert(old.copy(lastShownAt = now, timesShown = old.timesShown + 1))
    }

    /** يسجّل نتيجة المستخدم في سؤال سبق عرضه: الأخطاء ترفع أولوية المادة في الاختبارات القادمة. */
    suspend fun quizRecordOutcome(q: QuizQuestion, correct: Boolean) = withContext(Dispatchers.IO) {
        val dao = user.quizSeen()
        val old = dao.get(q.lawId, q.fingerprint) ?: return@withContext
        dao.upsert(old.copy(lastOutcome = if (correct) 1 else 2, wrongCount = old.wrongCount + if (correct) 0 else 1))
    }

    val results: Flow<List<QuizResultEntity>> = user.results().observe()

    val quizHistoryTotal: Flow<Int> = user.quizSeen().observeTotal()
    suspend fun quizHistoryClear() = user.quizSeen().clearAll()

    /** يحفظ نتيجة اختبار مكتمل في سجل النتائج (جدول quiz_results). */
    suspend fun recordResult(
        lawId: String,
        lawTitle: String,
        mode: String,
        total: Int,
        correct: Int,
        wrongRefs: List<String>,
    ) = withContext(Dispatchers.IO) {
        user.results().insert(
            QuizResultEntity(
                lawId = lawId,
                lawTitle = lawTitle,
                mode = mode,
                total = total,
                correct = correct,
                createdAt = System.currentTimeMillis(),
                wrongRefs = wrongRefs.joinToString(";"),
            )
        )
    }
}
