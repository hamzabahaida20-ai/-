package ma.juris.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * يستورد تلقائياً كل ملفات الحزم JSON الموجودة داخل التطبيق في `assets/laws/` عند أول تشغيل،
 * فيجد المستخدم القوانين جاهزة دون رفع يدوي. يُعاد استيراد الملف فقط إذا تغيّر محتواه
 * (إصدار جديد من التطبيق) أو إذا فُقد قانونه من القاعدة. لا يمسّ سجل الأسئلة ولا نتائج الاختبارات.
 * ملف تالف لا يوقف بقية الملفات.
 */
class BundledLaws(
    private val ctx: Context,
    private val importer: PackImporter,
    private val db: LegalDatabase,
    private val settings: SettingsStore,
    /** يحذف قانوناً (نصوصه فقط، لا بيانات المستخدم) */
    private val clear: suspend (String) -> Unit,
    /** رقم بناء التطبيق (versionCode): تغييره يعيد فحص الحزم. */
    private val buildKey: String,
) {
    private fun sha256(b: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /**
     * يعيد true إذا عُولجت الحزم في هذا التشغيل، وfalse إذا تطابق مفتاح النسخة وقاعدة البيانات فلم يُفعل شيء
     * (فلا تُقرأ ملفات الأصول ولا تُحسب بصماتها عند كل تشغيل).
     */
    suspend fun run(): Boolean = withContext(Dispatchers.IO) {
        val key = "$buildKey|${ma.juris.core.ArabicText.NORM_VERSION}|$SCHEMA"
        val current = settings.current()
        if (current.bundledKey == key && current.bundled.isNotEmpty() && db.laws().getLaws().any { it.articleCount > 0 }) {
            return@withContext false
        }
        val files = (ctx.assets.list("laws") ?: emptyArray()).filter { it.endsWith(".json", ignoreCase = true) }.sorted()
        // كل عنصر مخزَّن بصيغة: اسم الملف|بصمة المحتوى|معرّف القانون
        val known = settings.current().bundled.map { it.split('|') }.filter { it.size >= 3 }.associateBy { it[0] }
        // ملف حُذف من التطبيق في إصدار جديد (مثل القانون النموذجي): يُحذف قانونه من القاعدة أيضاً.
        val gone = known.filterKeys { it !in files }
        for ((_, parts) in gone) {
            if (parts[2].isEmpty()) continue
            try { clear(parts[2]) } catch (e: Exception) { }
        }
        if (files.isEmpty()) {
            settings.setBundled(emptySet(), key)
            return@withContext true
        }
        val entries = HashSet<String>()
        for (f in files) {
            val bytes = try {
                ctx.assets.open("laws/$f").use { it.readBytes() }
            } catch (e: Exception) {
                continue
            }
            val hash = sha256(bytes + ma.juris.core.ArabicText.NORM_VERSION.toByte())
            val prev = known[f]
            // بصمة مطابقة وقانون موجود في القاعدة، أو ملف سبق فشله بالبصمة نفسها: لا إعادة
            if (prev != null && prev[1] == hash &&
                (prev[2].isEmpty() || (db.laws().getLaw(prev[2])?.articleCount ?: 0) > 0)
            ) {
                entries.add(prev.joinToString("|"))
                continue
            }
            try {
                val lawId = importer.importJson(String(bytes, Charsets.UTF_8))
                entries.add("$f|$hash|$lawId")
            } catch (e: Exception) {
                // ملف غير صالح: نتجاهله ونُكمل. نحفظ بصمته بلا معرّف قانون كي لا يُعاد تحليله في كل تشغيل
                // (لا يتغير الملف إلا بتحديث التطبيق، فتتغير البصمة وتُعاد المحاولة تلقائياً).
                entries.add("$f|$hash|")
            }
        }
        settings.setBundled(entries, key)
        true
    }

    companion object {
        /** يُرفع يدوياً عند تغيير صيغة الحزم أو المعالجة أو مخطط legal.db حتى تُعاد الفهرسة. */
        const val SCHEMA = 4
    }
}
