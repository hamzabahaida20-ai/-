package ma.juris.data
import ma.juris.quiz.*
class LawEntity(val title: String, val articleLabel: String)
class SettingsStore {
    class Settings(val quizMode: Int = 0, val quizCount: Int = 20)
    @Volatile var cur = Settings()
    suspend fun current(): Settings = cur
}
class Row(val lawId: String, val fp: String, val kind: String, val sources: String, var times: Int, var wrong: Int, var outcome: Int)
class Repository(val laws: Map<String, Triple<String, String, List<SrcArticle>>>) {
    val rows = java.util.concurrent.ConcurrentHashMap<String, Row>()
    private val engines = HashMap<String, QuizEngine>()
    suspend fun law(id: String): LawEntity? = laws[id]?.let { LawEntity(it.first, it.second) }
    suspend fun quizEngine(id: String): QuizEngine? = synchronized(engines) {
        engines.getOrPut(id) { val l = laws[id]!!; QuizEngine(LawIndex(id, l.first, l.second, l.third)) }
    }
    // نفس خوارزمية Repository.quizSnapshot حرفياً مع صفوف في الذاكرة
    suspend fun quizSnapshot(lawId: String): SeenSnapshot {
        val rs = rows.values.filter { it.lawId == lawId }
        val fps = HashSet<String>(); val shown = HashMap<String, Int>(); val kinds = HashMap<String, MutableSet<String>>(); val wrong = HashMap<String, Int>()
        for (r in rs) {
            fps.add(r.fp)
            for (k in r.sources.split(';')) {
                if (k.isEmpty()) continue
                shown.merge(k, r.times, Int::plus); kinds.getOrPut(k) { HashSet() }.add(r.kind)
                if (r.wrong > 0) wrong.merge(k, r.wrong, Int::plus)
            }
        }
        return SeenSnapshot(fps, shown, kinds, wrong)
    }
    suspend fun quizMarkShown(q: QuizQuestion) {
        val r = rows[q.lawId + q.fingerprint]
        if (r == null) rows[q.lawId + q.fingerprint] = Row(q.lawId, q.fingerprint, q.kind.code, q.sources.joinToString(";"), 1, 0, 0) else r.times++
    }
    suspend fun quizRecordOutcome(q: QuizQuestion, correct: Boolean) {
        val r = rows[q.lawId + q.fingerprint] ?: return
        r.outcome = if (correct) 1 else 2; if (!correct) r.wrong++
    }
}
