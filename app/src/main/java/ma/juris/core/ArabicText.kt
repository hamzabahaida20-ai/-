package ma.juris.core

/**
 * أدوات معالجة النص العربي: إزالة التشكيل والتطويل، توحيد الهمزات والألف والياء والتاء المربوطة،
 * وتحويل الأرقام الهندية إلى لاتينية. تُستعمل لمفاتيح المواد ولتوليد الأسئلة.
 */
object ArabicText {
    /** يُرفع كلما تغيّر التطبيع، فتُعاد فهرسة الحزم المضمّنة تلقائياً. */
    const val NORM_VERSION = 2


    private fun isIgnorable(c: Char): Boolean =
        c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0640' ||
            c in '\u06D6'..'\u06ED' || c == '\u200E' || c == '\u200F' ||
            c == '\u200C' || c == '\u200D' || c == '\u061C'

    private fun mapChar(c: Char): Char = when (c) {
        'أ', 'إ', 'آ', '\u0671' -> 'ا'
        'ى', 'ئ', '\u06CC' -> 'ي'
        'ؤ' -> 'و'
        'ة' -> 'ه'
        '\u06A9' -> 'ك'
        in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
        else -> c
    }

    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        var lastSpace = true
        for (c in s) {
            if (isIgnorable(c)) continue
            if (c.isWhitespace()) {
                if (!lastSpace) {
                    sb.append(' ')
                    lastSpace = true
                }
                continue
            }
            sb.append(mapChar(c))
            lastSpace = false
        }
        // نصوص كثيرة مستخرجة من PDF قلبت (لا) إلى (ال) داخل الكلمات؛ نوحّد الصيغتين معاً
        var j = 0
        while (j < sb.length - 1) {
            if (sb[j] == 'ل' && sb[j + 1] == 'ا') {
                sb.setCharAt(j, 'ا'); sb.setCharAt(j + 1, 'ل'); j += 2
            } else j++
        }
        return sb.toString().trim()
    }

    private val prefixRe = Regex("^(الماده|الفصل|ماده|فصل)\\s*")
    private val digitLetter = Regex("(\\d)([^\\d\\s\\-/])")
    private val punct = Regex("[.:،,;؛)(]+")
    private val spaces = Regex("\\s+")

    /**
     * مفتاح موحّد لرقم المادة: "المادة ١٢ مكررة" و "12 مكرر" و "12مكرر" تعطي كلها "12 مكرر".
     */
    fun articleKey(raw: String): String {
        var s = normalize(raw)
        s = prefixRe.replace(s, "")
        s = digitLetter.replace(s, "\$1 \$2")
        s = s.replace("مكرره", "مكرر")
        s = punct.replace(s, " ")
        return spaces.replace(s, " ").trim()
    }
}
