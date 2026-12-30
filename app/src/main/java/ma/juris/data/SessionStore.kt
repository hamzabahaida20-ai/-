package ma.juris.data

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ma.juris.quiz.*
import org.json.JSONArray
import org.json.JSONObject

class SavedSession(
    val lawKey: String, val title: String, val questions: List<QuizQuestion>,
    val picked: Map<Int, Set<String>>, val index: Int, val maxIndex: Int, val mode: Int, val requested: Int,
    val style: Int, val secondsLeft: Int, val revealed: Set<Int>,
)

/** اختبار جارٍ واحد يُحفظ في ملف، ليمكن متابعته بعد الخروج أو إغلاق النظام للتطبيق. */
class SessionStore(ctx: Context, private val scope: CoroutineScope) {
    private val file = AtomicFile(File(ctx.filesDir, "session.json"))
    private val io = Dispatchers.IO.limitedParallelism(1)

    var current by mutableStateOf(runCatching { decode(String(file.readFully())) }.getOrNull())
        private set

    fun save(s: SavedSession) {
        current = s
        scope.launch(io) {
            val out = file.startWrite()
            try { out.write(encode(s).toByteArray()); file.finishWrite(out) }
            catch (e: Exception) { file.failWrite(out) }
        }
    }

    fun clear() { current = null; scope.launch(io) { file.delete() } }

    private fun arr(c: Collection<Any>) = JSONArray().apply { c.forEach { put(it) } }
    private fun JSONArray.strings() = List(length()) { getString(it) }

    private fun encode(s: SavedSession) = JSONObject()
        .put("lawKey", s.lawKey).put("title", s.title).put("index", s.index).put("max", s.maxIndex)
        .put("mode", s.mode).put("requested", s.requested)
        .put("style", s.style).put("left", s.secondsLeft).put("revealed", arr(s.revealed))
        .put("picked", JSONObject().apply { s.picked.forEach { (k, v) -> put(k.toString(), arr(v)) } })
        .put("q", arr(s.questions.map { q ->
            JSONObject().put("id", q.id).put("law", q.lawId).put("text", q.text)
                .put("options", arr(q.options.map { JSONObject().put("id", it.id).put("text", it.text) }))
                .put("correct", arr(q.correct)).put("exp", q.explanation).put("src", arr(q.sources))
                .put("kind", q.kind.name).put("fp", q.fingerprint).put("ref", q.reference)
        })).toString()

    private fun decode(text: String): SavedSession {
        val o = JSONObject(text)
        val qs = o.getJSONArray("q")
        val p = o.getJSONObject("picked")
        return SavedSession(
            o.getString("lawKey"), o.getString("title"),
            List(qs.length()) { i ->
                val q = qs.getJSONObject(i)
                val op = q.getJSONArray("options")
                QuizQuestion(
                    q.getString("id"), q.getString("law"), q.getString("text"),
                    List(op.length()) { QuizOption(op.getJSONObject(it).getString("id"), op.getJSONObject(it).getString("text")) },
                    q.getJSONArray("correct").strings().toSet(), q.getString("exp"), q.getJSONArray("src").strings(),
                    QuizKind.valueOf(q.getString("kind")), q.getString("fp"), q.getString("ref"),
                )
            },
            p.keys().asSequence().associate { it.toInt() to p.getJSONArray(it).strings().toSet() },
            o.getInt("index"), o.getInt("max"), o.getInt("mode"), o.getInt("requested"),
            o.optInt("style"), o.optInt("left"),
            o.optJSONArray("revealed")?.strings().orEmpty().map { it.toInt() }.toSet(),
        )
    }
}
