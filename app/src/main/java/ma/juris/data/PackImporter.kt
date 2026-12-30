package ma.juris.data

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ma.juris.core.ArabicText
import ma.juris.core.ArticleCounter
import org.json.JSONException
import org.json.JSONObject

class PackException(message: String) : Exception(message)

/**
 * يستورد «حزمة قانون» JSON إلى القاعدة القانونية داخل معاملة واحدة: إما أن تنجح كاملة أو تبقى
 * النسخة المحلية السابقة كما هي. لا يمسّ بيانات المستخدم (سجل الأسئلة ونتائج الاختبارات).
 *
 * صيغة الحزمة (schema = 1): law{id, title, articleLabel, sortOrder, source, lastVerified, version},
 * articles[{n, text, heading?}].
 */
class PackImporter(private val db: LegalDatabase) {

    /** يستورد الحزمة ويعيد معرّف القانون. */
    suspend fun importJson(json: String): String = withContext(Dispatchers.IO) {
        val parsed = try {
            parse(json)
        } catch (e: JSONException) {
            throw PackException("ملف الحزمة غير صالح: ${e.message}")
        }
        db.withTransaction {
            val existing = db.laws().getLaw(parsed.law.id)
            val law = parsed.law.copy(sortOrder = existing?.sortOrder ?: parsed.law.sortOrder)
            db.articles().deleteByLaw(law.id)
            db.laws().upsertLaw(law)
            parsed.articles.chunked(500).forEach { db.articles().insertAll(it) }
        }
        parsed.law.id
    }

    private class Parsed(val law: LawEntity, val articles: List<ArticleEntity>)

    private fun parse(json: String): Parsed {
        val root = JSONObject(json)
        if (root.optInt("schema", 0) != 1) throw PackException("إصدار صيغة الحزمة غير مدعوم (المطلوب schema = 1)")
        val lj = root.optJSONObject("law") ?: throw PackException("الحقل law مفقود")
        val id = lj.optString("id").trim()
        if (!Regex("[a-z0-9_-]{2,40}").matches(id)) {
            throw PackException("معرّف القانون (law.id) يجب أن يتكوّن من أحرف لاتينية صغيرة وأرقام وشرطات")
        }
        val title = lj.optString("title").trim()
        if (title.isEmpty()) throw PackException("عنوان القانون (law.title) مفقود")
        val arts = root.optJSONArray("articles") ?: throw PackException("الحقل articles مفقود")
        if (arts.length() == 0) throw PackException("لا توجد مواد داخل الحزمة")

        val label = lj.optString("articleLabel").trim().ifEmpty { "المادة" }
        val seen = HashMap<String, Int>()
        val articles = ArrayList<ArticleEntity>(arts.length())
        for (i in 0 until arts.length()) {
            val a = arts.getJSONObject(i)
            val num = a.optString("n").trim()
            val text = a.optString("text").trim()
            if (num.isEmpty() || text.isEmpty()) throw PackException("مادة غير مكتملة في الموضع ${i + 1}")
            var key = ArabicText.articleKey(num)
            if (key.isEmpty()) throw PackException("رقم مادة غير صالح في الموضع ${i + 1}: $num")
            val c = (seen[key] ?: 0) + 1
            seen[key] = c
            if (c > 1) key = "$key ($c)"
            articles.add(
                ArticleEntity(
                    lawId = id, ordinal = i, number = num, numberKey = key, text = text,
                )
            )
        }

        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update("$title|$label|${lj.optString("version")}".toByteArray(Charsets.UTF_8))
        for (a in articles) {
            digest.update(a.numberKey.toByteArray(Charsets.UTF_8))
            digest.update(a.text.toByteArray(Charsets.UTF_8))
        }
        val contentHash = digest.digest().joinToString("") { "%02x".format(it) }

        val law = LawEntity(
            id = id,
            contentHash = contentHash,
            title = title,
            articleLabel = label,
            sortOrder = lj.optInt("sortOrder", 100),
            source = lj.optString("source").trim(),
            lastVerified = lj.optString("lastVerified").trim(),
            version = lj.optString("version").trim(),
            isSample = lj.optBoolean("isSample", false),
            articleCount = ArticleCounter.count(articles.map { it.number }),
        )
        return Parsed(law, articles)
    }
}
