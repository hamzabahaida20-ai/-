package ma.juris.quiz

import ma.juris.core.ArabicText

/** أدوات تحليل نص المادة: تقطيع، جمل، قوائم، مقادير (آجال ومبالغ ونسب)، إحالات إلى مواد. بلا اعتماد على أندرويد. */
object QText {
    class Tok(val start: Int, val end: Int, val core: String, val norm: String)

    private const val PUNCT = "،؛:.,;()[]{}«»\"'“”؟?!…،"

    fun tokenize(s: String): List<Tok> {
        val out = ArrayList<Tok>()
        var i = 0
        val n = s.length
        while (i < n) {
            while (i < n && s[i].isWhitespace()) i++
            if (i >= n) break
            var j = i
            while (j < n && !s[j].isWhitespace()) j++
            var a = i
            var b = j
            while (a < b && (s[a] in PUNCT || s[a] == '-' || s[a] == '–')) a++
            while (b > a && (s[b - 1] in PUNCT || s[b - 1] == '-' || s[b - 1] == '–')) b--
            if (b > a) {
                val core = s.substring(a, b)
                out.add(Tok(a, b, core, ArabicText.normalize(core)))
            }
            i = j
        }
        return out
    }

    fun norm(s: String): String = ArabicText.normalize(s)

    // ───────────── تقطيع الجمل والقوائم ─────────────

    private val listStart = Regex("^\\s*(?:[0-9٠-٩]+\\s*[-–.)°ـ]|\\(\\s*[0-9٠-٩أ-ي]{1,3}\\s*\\)|[أ-ي]\\s*[-–.)ـ]|[-•*–]\\s)")

    fun isListItem(p: String) = listStart.containsMatchIn(p)
    fun stripListMarker(p: String): String = p.replaceFirst(listStart, "").trim()

    fun paragraphs(text: String): List<String> = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    fun splitSentences(p: String): List<String> {
        val out = ArrayList<String>()
        var start = 0
        for (i in p.indices) {
            val c = p[i]
            if (c == '.' || c == '؟' || c == '!') {
                val prev = p.getOrNull(i - 1)
                val next = p.getOrNull(i + 1)
                val digitDot = c == '.' && prev != null && prev.isDigit() && next != null && next.isDigit()
                val tail = next == null || next.isWhitespace() || next == ')' || next == '»' || next == '"'
                if (!digitDot && tail) {
                    val s = p.substring(start, i + 1).trim()
                    if (s.isNotEmpty()) out.add(s)
                    start = i + 1
                }
            }
        }
        if (start < p.length) p.substring(start).trim().takeIf { it.isNotEmpty() }?.let { out.add(it) }
        return out
    }

    /** يزيل علامات الترقيم الطرفية («.» «؛» «،» «:») لعرض العبارة خياراً. */
    fun trimEnd(s: String): String = s.trim().trimEnd('.', '؛', '،', ':', ' ', ';', ',')

    // ───────────── الأعداد والمقادير ─────────────

    class Quantity(
        val start: Int,          // موضع بداية العبارة (بعد حرف الجر الملتصق) داخل نص الجملة
        val end: Int,
        val prefix: String,      // و/ب/ل/ك/ف ملتصق بأول كلمة العدد
        val text: String,        // عبارة المقدار كما وردت (بلا بادئة)
        val unit: String,        // day/month/year/week/hour/dirham/percent/fraction
        val value: Double,
        val digits: Boolean,
    ) {
        val key: String get() = "${fmt(value)}|$unit"
        private fun fmt(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else v.toString()
    }

    private enum class NK { UNIT, TEN, TENS, HUN, THOU, MIL }
    private class NW(val kind: NK, val v: Long)

    private val numWords: Map<String, NW> by lazy {
        val m = HashMap<String, NW>()
        fun add(k: NK, v: Long, vararg ws: String) { for (w in ws) m[norm(w)] = NW(k, v) }
        add(NK.UNIT, 1, "واحد", "واحدة", "احد", "إحدى", "احدى")
        add(NK.UNIT, 2, "اثنان", "اثنين", "اثنتان", "اثنتين", "اثنا", "اثنتا", "اثنتي", "اثني")
        add(NK.UNIT, 3, "ثلاث", "ثلاثة")
        add(NK.UNIT, 4, "أربع", "أربعة")
        add(NK.UNIT, 5, "خمس", "خمسة")
        add(NK.UNIT, 6, "ست", "ستة")
        add(NK.UNIT, 7, "سبع", "سبعة")
        add(NK.UNIT, 8, "ثمان", "ثماني", "ثمانية")
        add(NK.UNIT, 9, "تسع", "تسعة")
        add(NK.TEN, 10, "عشر", "عشرة")
        add(NK.TENS, 20, "عشرون", "عشرين")
        add(NK.TENS, 30, "ثلاثون", "ثلاثين")
        add(NK.TENS, 40, "أربعون", "أربعين")
        add(NK.TENS, 50, "خمسون", "خمسين")
        add(NK.TENS, 60, "ستون", "ستين")
        add(NK.TENS, 70, "سبعون", "سبعين")
        add(NK.TENS, 80, "ثمانون", "ثمانين")
        add(NK.TENS, 90, "تسعون", "تسعين")
        add(NK.HUN, 100, "مائة", "مئة")
        add(NK.HUN, 200, "مائتان", "مائتين", "مئتان", "مئتين")
        add(NK.HUN, 300, "ثلاثمائة", "ثلاثمئة")
        add(NK.HUN, 400, "أربعمائة", "أربعمئة")
        add(NK.HUN, 500, "خمسمائة", "خمسمئة")
        add(NK.HUN, 600, "ستمائة", "ستمئة")
        add(NK.HUN, 700, "سبعمائة", "سبعمئة")
        add(NK.HUN, 800, "ثمانمائة", "ثمانمئة")
        add(NK.HUN, 900, "تسعمائة", "تسعمئة")
        add(NK.THOU, 1000, "ألف", "الف")
        add(NK.THOU, 2000, "ألفان", "ألفين")
        add(NK.THOU, -1000, "آلاف")
        add(NK.MIL, 1_000_000, "مليون")
        add(NK.MIL, -1_000_000, "ملايين")
        m
    }

    private class UW(val unit: String, val implied: Double?)

    private val unitWords: Map<String, UW> by lazy {
        val m = HashMap<String, UW>()
        fun add(unit: String, implied: Double?, vararg ws: String) { for (w in ws) m[norm(w)] = UW(unit, implied) }
        add("day", null, "يوم", "يوما", "أيام", "ايام")
        add("day", 2.0, "يومين", "يومان")
        add("month", null, "شهر", "شهرا", "أشهر", "اشهر")
        add("month", 2.0, "شهرين", "شهران")
        add("year", null, "سنة", "سنوات", "عام", "أعوام", "اعوام", "سنه")
        add("year", 2.0, "سنتين", "سنتان", "عامين", "عامان")
        add("week", null, "أسبوع", "أسابيع", "اسبوع")
        add("week", 2.0, "أسبوعين", "اسبوعين", "أسبوعان")
        add("hour", null, "ساعة", "ساعات")
        add("hour", 2.0, "ساعتين", "ساعتان")
        add("dirham", null, "درهم", "دراهم", "درهما")
        add("dirham", 2.0, "درهمين", "درهمان")
        m
    }

    private val fractionWords: Map<String, Double> by lazy {
        val m = HashMap<String, Double>()
        fun add(v: Double, vararg ws: String) { for (w in ws) m[norm(w)] = v }
        add(0.5, "النصف", "نصف")
        add(1.0 / 3, "الثلث", "ثلث")
        add(2.0 / 3, "الثلثين", "الثلثان", "ثلثي", "ثلثين", "ثلثان")
        add(0.25, "الربع", "ربع")
        add(1.0 / 6, "السدس", "سدس")
        m
    }

    private val digitsRe = Regex("^[0-9٠-٩]+(?:[.,][0-9٠-٩]{3})*$")
    private val prefixLetters = "وبلكف"

    private fun digitValue(s: String): Double? {
        if (!digitsRe.matches(s)) return null
        val clean = StringBuilder()
        for (c in s) when (c) {
            in '٠'..'٩' -> clean.append('0' + (c - '٠'))
            '.', ',' -> {}
            else -> clean.append(c)
        }
        return clean.toString().toDoubleOrNull()
    }

    private class NumTok(val kind: NK?, val v: Long, val digitVal: Double?, val prefix: String, val echo: Boolean = false)

    /** يحلّل كلمة واحدة: عدد (كلمة/رقم) مع بادئة اختيارية. */
    private fun numTok(t: Tok, first: Boolean): NumTok? {
        digitValue(t.norm)?.let { return NumTok(null, 0, it, "") }
        numWords[t.norm]?.let { return NumTok(it.kind, it.v, null, "") }
        // عدد معرّف: «الخمسة عشر يوما»، «الثلاثين يوما»
        if (t.norm.length > 4 && t.norm.startsWith("ال")) {
            val rest = t.norm.substring(2)
            numWords[rest]?.let { if (it.kind == NK.UNIT || it.kind == NK.TENS || it.kind == NK.HUN) return NumTok(it.kind, it.v, null, "") }
        }
        if (t.norm.length > 2 && t.norm[0] in prefixLetters) {
            val rest = t.norm.substring(1)
            val p = t.norm.substring(0, 1)
            if (!first || p == "و" || true) {
                digitValue(rest)?.let { return NumTok(null, 0, it, p) }
                numWords[rest]?.let { return NumTok(it.kind, it.v, null, p) }
            }
        }
        return null
    }

    private fun evalNumber(run: List<NumTok>): Double? {
        var total = 0.0
        var cur = 0.0
        var lastKind: NK? = null
        for (t in run) {
            if (t.echo) continue
            if (t.digitVal != null) {
                if (cur != 0.0 && lastKind == null) return null
                cur += t.digitVal; lastKind = null; continue
            }
            when (t.kind!!) {
                NK.UNIT -> { cur += t.v }
                NK.TEN -> { cur += 10 }
                NK.TENS -> { cur += t.v }
                NK.HUN -> {
                    if (t.v == 100L && cur in 1.0..9.0 && lastKind == NK.UNIT) cur *= 100 else cur += t.v
                }
                NK.THOU -> {
                    if (t.v < 0) { if (cur == 0.0) return null; cur *= 1000 }
                    else if (cur == 0.0) cur = t.v.toDouble() else cur *= 1000
                    total += cur; cur = 0.0
                }
                NK.MIL -> {
                    if (t.v < 0) { if (cur == 0.0) return null; cur *= 1_000_000 }
                    else if (cur == 0.0) cur = t.v.toDouble() else cur *= 1_000_000
                    total += cur; cur = 0.0
                }
            }
            lastKind = t.kind
        }
        val v = total + cur
        if (v <= 0) return null
        val echo = run.firstOrNull { it.echo }
        if (echo != null && Math.abs(echo.digitVal!! - v) > 1e-9) return null
        return v
    }

    /** كل المقادير (عدد + وحدة، أو وحدة مثناة، أو كسر) في جملة، بمواضعها. */
    fun quantities(s: String, toks: List<Tok> = tokenize(s)): List<Quantity> {
        val out = ArrayList<Quantity>()
        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            // 1) وحدة مثناة بلا عدد (يومين، شهرين…) أو كسر
            val fr = fractionWords[t.norm] ?: if (t.norm.length > 2 && t.norm[0] in prefixLetters) fractionWords[t.norm.substring(1)] else null
            val prevIsUnit = i > 0 && unitWords.containsKey(toks[i - 1].norm)
            if (fr != null && numTok(t, true) == null && !prevIsUnit) {
                val pfx = if (fractionWords.containsKey(t.norm)) "" else t.norm.substring(0, 1)
                val st = t.start + (if (pfx.isEmpty()) 0 else 1)
                out.add(Quantity(st, t.end, pfx, s.substring(st, t.end), "fraction", fr, false))
                i++; continue
            }
            val uw0 = unitWords[t.norm] ?: if (t.norm.length > 2 && t.norm[0] in prefixLetters) unitWords[t.norm.substring(1)] else null
            if (uw0 != null && uw0.implied != null && numTok(t, true) == null) {
                val pfx = if (unitWords.containsKey(t.norm)) "" else t.norm.substring(0, 1)
                val st = t.start + (if (pfx.isEmpty()) 0 else 1)
                out.add(Quantity(st, t.end, pfx, s.substring(st, t.end), uw0.unit, uw0.implied, false))
                i++; continue
            }
            // 2) سلسلة أعداد ثم وحدة
            val run = ArrayList<NumTok>()
            var j = i
            while (j < toks.size && run.size < 7) {
                var nt = numTok(toks[j], j == i) ?: break
                if (j > i && nt.prefix.isNotEmpty() && nt.prefix != "و") break
                val parenBefore = toks[j].start > 0 && s[toks[j].start - 1] == '('
                if (j > i && nt.digitVal != null && parenBefore) nt = NumTok(null, 0, nt.digitVal, nt.prefix, echo = true)
                run.add(nt); j++
            }
            if (run.isEmpty() || j >= toks.size) { i++; continue }
            val ut = toks[j]
            var unit: String? = null
            var advance = j + 1
            var uw = unitWords[ut.norm]
            if (uw != null && uw.implied == null) unit = uw.unit
            else if (ut.norm == "%" ) unit = "percent"
            else if (ut.norm == "في" && j + 1 < toks.size && toks[j + 1].norm.let { it == "المائه" || it == "المئه" }) { unit = "percent"; advance = j + 2 }
            else if (ut.norm == "بالمائه" || ut.norm == "بالمئه") unit = "percent"
            if (unit == null) { i++; continue }
            val v = evalNumber(run)
            if (v == null) { i++; continue }
            val firstTok = toks[i]
            val pfx = run[0].prefix
            val st = firstTok.start + pfx.length
            val en = toks[advance - 1].end
            val digits = run.all { it.digitVal != null }
            val phrase = s.substring(st, en)
            if (phrase.count { it == '(' } != phrase.count { it == ')' }) { i++; continue }
            out.add(Quantity(st, en, pfx, phrase, unit, v, digits))
            i = advance
        }
        return out
    }

    // ───────────── الإحالات إلى مواد ─────────────

    class Ref(val start: Int, val end: Int, val number: Int, val label: String)

    private val refRe = Regex("(المادة|الفصل|المادتين|الفصلين|المواد|الفصول)\\s+([0-9]{1,4})(?![0-9\\-–.]*[0-9])(?!\\s*(?:مكرر|[-–]))")

    fun refs(s: String): List<Ref> {
        val out = ArrayList<Ref>()
        for (m in refRe.findAll(s)) {
            val g = m.groups[2]!!
            val num = g.value.toIntOrNull() ?: continue
            out.add(Ref(g.range.first, g.range.last + 1, num, m.groupValues[1]))
        }
        return out
    }

    // ───────────── صلاحية العبارة للاستعمال مستقلة ─────────────

    private val badStart = listOf(
        "غير ان", "غير انه", "غير انها", "ومع ذلك", "على انه", "على انها", "كما", "لكن", "بيد ان", "بل", "ثم", "وفي هذه الحاله",
        "في هذه الحاله", "وفي هذا", "وعلاوه", "الا انه", "الا ان", "اما", "فاذا", "وان", "وفيما", "وكذا", "وكذلك", "ايضا", "اي ان",
    ).map { norm(it) }

    private val strictAnaphora = listOf(
        "المذكور", "المذكوره", "المذكورين", "المذكورات", "المشار", "اعلاه", "السابقه", "السابق", "السالف", "السالفه",
        "اللاحقه", "الاتيه", "الاتي", "هذه الحاله", "هذا الحق", "هذه الحقوق", "ذلك", "هؤلاء", "هذين", "هاتين", "المتقدم", "الاخيره",
        "الفقره", "الفقرتين", "البند", "البنود", "هذه الاحكام", "هذه المقتضيات", "بعده", "بعدها", "قبله", "قبلها", "كذلك", "نفسه",
    ).map { norm(it) }

    private val demonRe = Regex("^[وفبلك]?(?:هذا|هذه|هذان|هذين|هاتان|هاتين|ذلك|تلك|هؤلاء|اولئك)$")
    private val lawNouns = listOf("القانون", "المدونه", "الظهير", "الباب", "الفرع", "القسم", "الكتاب", "الدستور", "النظام", "المرسوم")
        .map { norm(it) }.toSet()

    private fun normToks(sentence: String): List<String> = tokenize(sentence).map { it.norm }

    fun startsWithConnector(sentence: String): Boolean {
        val n = normToks(sentence).joinToString(" ")
        return badStart.any { n == it || n.startsWith("$it ") }
    }

    fun hasAnaphora(sentence: String): Boolean {
        val w = normToks(sentence)
        for ((i, t) in w.withIndex()) {
            if (t in strictAnaphora) return true
            if (demonRe.matches(t)) {
                val next = w.getOrNull(i + 1)
                if (next == null || next !in lawNouns) return true
            }
        }
        return false
    }

    fun wordCount(s: String): Int = s.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
}
