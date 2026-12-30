package ma.juris.quiz

import java.util.Random

/**
 * محرك توليد أسئلة QCM ديناميكي: يبني كل سؤال من نص مواد القانون (المستخرج من ملف JSON الخاص به) فقط،
 * ويتجنب ما سبق عرضه (عبر [SeenSnapshot])، ويخلط المواد والصيغ والخيارات عشوائياً.
 *
 * ضمانات الصحة: الخيارات الصحيحة اقتباسات حرفية من النص؛ والخيارات الخاطئة تُصنع بتغيير تفصيل واحد
 * (مقدار، إحالة، نفي، طرف…) ثم يُرفض التغيير إن ورد محيطه حرفياً في أي موضع من القانون.
 */
class QuizEngine(val law: LawIndex, bankItems: List<BankItem> = emptyList()) {
    private val bank = bankItems.filter { it.lawId == law.lawId }

    // ───────────────────────── أدوات عامة ─────────────────────────

    private fun a(art: ArtInfo) = "${law.label} ${art.art.number}"
    /** حدود طول الخيار والسؤال، على غرار أسئلة الامتحانات (عبارات قصيرة وسؤال موجز). */
    private companion object {
        const val MAX_OPTION_CHARS = 75
        const val MAX_STEM_CHARS = 120
        /** السؤال الكامل في الآجال والقوائم لا يُقتطع، فيُسمح له بطول أكبر. */
        const val MAX_FULL_STEM_CHARS = 330
        const val MULTI_SHARE = 0.7
    }
    private fun t() = law.title

    /** جملة تُفهم وحدها: لا تبدأ بأداة ربط، ولا تحيل إلى ما لا يراه المستخدم. */
    private fun standalone(text: String): Boolean {
        val n = QText.norm(text)
        return !vagueRef.containsMatchIn(text) && !QText.startsWithConnector(text) && !QText.hasAnaphora(text) &&
            !n.startsWith(QText.norm("و")) && !n.startsWith(QText.norm("غير أنه"))
    }
    /** إحالة إلى باب أو مادة لا يراها المستخدم، فيصير السؤال ناقص المعنى. */
    private val vagueRef = Regex("(هذا|هذه) (الباب|القسم|الفرع|الفصل|المادة|الفقرة)|أعلاه|أدناه|بعده|السابق|المذكور|المشار|(المادة|المادتين|المواد|الفصل|الفصلين|الفصول) \\(?\\d")
    private val romanMarker = Regex("^\\s*[IVX]+\\s*[.\\-–)]\\s*")
    /** توحيد كتابة المقدار حتى لا يتميز الجواب بشكله: دون «(10)» ودون تنوين. */
    private fun plain(x: String) = x.replace(Regex("\\s*\\(\\s*\\d+\\s*\\)"), "").replace("\u064B", "")
        .replace(Regex("(عشر|ثلاث|أربع|خمس|ست|سبع|ثمان|تسع)ون(?![\\p{L}])"), "$1ين")

    private fun cleanIntro(lb: ListBlock) = display(lb.intro.replace(romanMarker, ""))

    private fun usableList(lb: ListBlock): Boolean =
        lb.intro.length <= 200 && standalone(cleanIntro(lb)) &&
            lb.items.none { it.startsWith("أو ") || it.startsWith("و ") } &&
            lb.items.count { usableItem(it) } >= 3

    private fun clozeSent(x: Sent): Boolean = !x.isItem && x.quantities.isNotEmpty() && x.wordCount in 8..60 &&
        standalone(x.text) && !x.text.trimEnd().endsWith(":") && QText.tokenize(x.text).none { it.norm in leadIns }

    private fun <T> List<T>.pick(r: Random): T = this[r.nextInt(size)]

    private fun weighted(r: Random, w: DoubleArray): Int {
        var sum = 0.0
        for (x in w) sum += x
        if (sum <= 0) return r.nextInt(w.size)
        var x = r.nextDouble() * sum
        for (i in w.indices) { x -= w[i]; if (x <= 0) return i }
        return w.size - 1
    }

    private fun fingerprint(kind: QuizKind, stem: String, options: List<String>): String {
        val s = kind.code + "|" + QText.norm(stem) + "|" + options.map { QText.norm(it) }.sorted().joinToString("¦")
        var h = -3750763034362895579L
        for (b in s.toByteArray(Charsets.UTF_8)) { h = h xor (b.toLong() and 0xff); h *= 0x100000001b3L }
        return java.lang.Long.toHexString(h)
    }

    private fun tokJoin(text: String) = QText.tokenize(text).joinToString(" ") { it.norm }

    /** وجود متحفّظ: لا نشترط حدّ الكلمة في البداية (حتى لا تفوتنا «ولا يجوز» عند البحث عن «لا يجوز»). */
    private fun inLaw(text: String): Boolean = law.tokCorpus.contains(tokJoin(text) + " ")

    private fun windowOf(newText: String, from: Int, to: Int): String {
        val toks = QText.tokenize(newText)
        if (toks.isEmpty()) return ""
        var lo = toks.indexOfFirst { it.end > from }; if (lo < 0) lo = 0
        var hi = toks.indexOfLast { it.start < to }; if (hi < 0) hi = toks.size - 1
        val f = maxOf(0, lo - 3); val e = minOf(toks.size - 1, hi + 3)
        return (f..e).joinToString(" ") { toks[it].norm }
    }

    private fun windowExists(w: String) = w.isNotEmpty() && law.tokCorpus.contains("$w ")

    // ───────────────────────── صلاحية الجمل ─────────────────────────

    private fun good(s: Sent, strict: Boolean): Boolean {
        if (s.isItem) return false
        val w = s.wordCount
        if (w < 6 || w > (if (strict) 28 else 34) || s.text.length > (if (strict) 165 else 200)) return false
        if (s.text.trimEnd().endsWith(":")) return false
        if (QText.startsWithConnector(s.text)) return false
        if (QText.hasAnaphora(s.text)) return false
        if (s.text.any { it in 'a'..'z' || it in 'A'..'Z' }) return false
        return true
    }

    /** نص الجملة للعرض: بلا ترقيم نهائي، وبلا «و» العطف الأولى إن كان ما بعدها كلمة شائعة في القانون. */
    private fun display(text: String): String {
        var s = QText.trimEnd(text)
        val toks = QText.tokenize(s)
        val f = toks.firstOrNull()
        if (f != null && f.core.length > 3 && f.core.startsWith("و")) {
            val rest = f.norm.substring(1)
            if ((law.tokenFreq[rest] ?: 0) >= 3) s = s.substring(f.start + 1).trim()
        }
        return s
    }

    // ───────────────────────── التغييرات (صنع العبارات الخاطئة) ─────────────────────────

    private class Mut(val text: String, val window: String)

    private fun styleOf(q: QText.Quantity): String {
        val base = when {
            q.unit == "fraction" -> "frac"
            q.text.contains('(') -> "echo"
            q.digits -> "digits"
            else -> "words"
        }
        return if (q.text.startsWith("ال") && q.unit != "fraction") "def-$base" else base
    }

    /** مقادير مرشّحة للتمويه: الأقرب في الحجم أولاً (لتبدو معقولة)، مع قدر من العشوائية. */
    private fun plausible(q: QText.Quantity, pool: List<QText.Quantity>, r: Random): List<QText.Quantity> {
        fun dist(x: QText.Quantity): Double {
            val a = Math.max(x.value, 1e-9); val b = Math.max(q.value, 1e-9)
            return Math.abs(Math.log(a / b)) + r.nextDouble() * 0.6
        }
        return pool.map { it to dist(it) }.sortedBy { it.second }.map { it.first }
    }

    private fun mutQuantity(s: Sent, art: ArtInfo, r: Random): Mut? {
        if (s.quantities.isEmpty()) return null
        val q = s.quantities.pick(r)
        val st = styleOf(q)
        val cands = law.quantityPool.filter { it.key !in art.quantityKeys && styleOf(it) == st }
        if (cands.isEmpty()) return null
        val same = cands.filter { it.unit == q.unit }
        val pool = if (same.isNotEmpty() && r.nextDouble() < 0.7) same else cands
        val rep = plausible(q, pool, r).take(4).pick(r)
        val nt = s.text.substring(0, q.start) + rep.text + s.text.substring(q.end)
        return Mut(nt, windowOf(nt, q.start, q.start + rep.text.length))
    }

    /** إحالة إلى مادة في القانون نفسه (لا إلى قانون آخر مثل «من المسطرة الجنائية»). */
    private fun internalRef(s: Sent, ref: QText.Ref): Boolean {
        val max = law.numericArticleNumbers.maxOrNull() ?: return false
        if (ref.number > max) return false
        val t = QText.tokenize(s.text.substring(ref.end)).take(5).map { it.norm }
        val k = t.indexOf(QText.norm("من"))
        if (k < 0) return true
        val nx = t.getOrNull(k + 1) ?: return true
        return nx in setOf("هذا", "هذه", "نفس").map { QText.norm(it) }
    }

    private fun mutRef(s: Sent, art: ArtInfo, r: Random): Mut? {
        val refs = s.refs.filter { (it.label == "المادة" || it.label == "الفصل") && internalRef(s, it) }
        if (refs.isEmpty()) return null
        val ref = refs.pick(r)
        val own = art.art.number.toIntOrNull()
        val nums = law.numericArticleNumbers.filter { it != ref.number && it != own && it !in art.refNumbers }
        if (nums.isEmpty()) return null
        val near = nums.filter { Math.abs(it - ref.number) in 1..9 }
        val n = if (near.isNotEmpty() && r.nextDouble() < 0.5) near.pick(r) else nums.pick(r)
        val nt = s.text.substring(0, ref.start) + n + s.text.substring(ref.end)
        return Mut(nt, windowOf(nt, ref.start, ref.start + n.toString().length))
    }

    private val negators: Set<String> = listOf("لا", "ولا", "فلا", "غير", "دون", "بدون", "ليس", "ليست", "عدم", "لم", "لن", "إلا", "باستثناء", "ماعدا")
        .map { QText.norm(it) }.toSet()
    private val negNorm = QText.norm("لا")
    private val triggers: Set<String> = listOf("يجوز", "يمكن", "يحق", "يجب", "يتعين", "يلتزم", "يسقط", "تسقط", "ينقضي", "تنقضي", "يقبل", "تقبل", "يعتبر", "تعتبر", "يسري", "تسري", "يترتب", "تترتب", "ينتج", "تنتج", "يبقى", "تبقى")
        .map { QText.norm(it) }.toSet()

    private fun prefixOf(norm: String, set: Set<String>): String? {
        if (norm in set) return ""
        if (norm.length > 2 && (norm[0] == 'و' || norm[0] == 'ف') && norm.substring(1) in set) return norm.substring(0, 1)
        return null
    }

    private fun mutNegation(s: Sent, art: ArtInfo, r: Random): Mut? {
        val toks = s.toks
        val k = toks.indexOfFirst { prefixOf(it.norm, triggers) != null }
        if (k < 0 || k > 9) return null
        val tk = toks[k]
        val pfx = prefixOf(tk.norm, triggers)!!
        val prev = toks.getOrNull(k - 1)
        val removing = prev != null && (prev.norm == negNorm || prev.norm == "و$negNorm" || prev.norm == "ف$negNorm") && prev.end <= tk.start && tk.start - prev.end <= 2
        // لا يوجد أي نافٍ آخر في الجملة
        val others = toks.filterIndexed { i, x -> !(removing && i == k - 1) && x.norm in negators }
        if (others.isNotEmpty()) return null
        if (toks.any { it.norm == QText.norm("إذا") && false }) return null
        val nt: String
        val from: Int
        val to: Int
        if (removing) {
            val p = prev!!
            val keep = if (p.norm.length > negNorm.length) p.norm.substring(0, 1) else ""
            nt = s.text.substring(0, p.start) + keep + s.text.substring(tk.start)
            from = p.start; to = p.start + keep.length + (tk.end - tk.start)
        } else {
            val ins = if (pfx.isEmpty()) "لا " else pfx + "لا " + tk.core.substring(1)
            if (pfx.isEmpty()) {
                nt = s.text.substring(0, tk.start) + ins + s.text.substring(tk.start)
                from = tk.start; to = tk.start + ins.length + (tk.end - tk.start)
            } else {
                nt = s.text.substring(0, tk.start) + ins + s.text.substring(tk.end)
                from = tk.start; to = tk.start + ins.length
            }
        }
        return Mut(nt, windowOf(nt, from, to))
    }

    private val antonyms: List<Pair<String, String>> = listOf(
        "باطلا" to "صحيحا", "باطلة" to "صحيحة", "باطل" to "صحيح",
        "إجباريا" to "اختياريا", "اختياريا" to "إجباريا", "إجباري" to "اختياري", "اختياري" to "إجباري",
        "قبل" to "بعد", "بعد" to "قبل",
        "يقل" to "يزيد", "تقل" to "تزيد", "يزيد" to "يقل", "تزيد" to "تقل",
        "أقل" to "أكثر", "أكثر" to "أقل", "أدنى" to "أقصى", "أقصى" to "أدنى",
        "أولا" to "ثانيا", "الأخير" to "الأول",
    )
    private val antNorm = antonyms.map { QText.norm(it.first) to it.second }

    private fun mutAntonym(s: Sent, art: ArtInfo, r: Random): Mut? {
        val toks = s.toks
        val idxs = ArrayList<Pair<Int, Int>>() // token idx → antonym idx
        for ((i, tk) in toks.withIndex()) for ((j, p) in antNorm.withIndex()) if (tk.norm == p.first) idxs.add(i to j)
        if (idxs.isEmpty()) return null
        // اجعل التغيير على كلمة واحدة فقط وتأكد من عدم وجود نقيضها في الجملة
        val (i, j) = idxs.pick(r)
        val rep = antNorm[j].second
        val repNorm = QText.norm(rep)
        if (toks.any { it.norm == repNorm }) return null
        val tk = toks[i]
        val nt = s.text.substring(0, tk.start) + rep + s.text.substring(tk.end)
        return Mut(nt, windowOf(nt, tk.start, tk.start + rep.length))
    }

    private val rolePairs: List<Pair<String, String>> = listOf(
        "الزوج" to "الزوجة", "الأب" to "الأم", "المدين" to "الدائن", "البائع" to "المشتري", "المؤجر" to "المكتري",
        "الراهن" to "المرتهن", "الموكل" to "الوكيل", "العامل" to "المشغل",
    ).flatMap { listOf(it, it.second to it.first) }
    private val roleNorm = rolePairs.map { QText.norm(it.first) to it.second }

    private fun mutRole(s: Sent, art: ArtInfo, r: Random): Mut? {
        val toks = s.toks
        val hits = ArrayList<Triple<Int, String, Int>>()
        for ((i, tk) in toks.withIndex()) for ((j, p) in roleNorm.withIndex()) {
            for (pf in listOf("", "و", "ب", "ف", "ك")) if (tk.norm == pf + p.first) hits.add(Triple(i, pf, j))
        }
        if (hits.isEmpty()) return null
        val (i, pf, j) = hits.pick(r)
        val rep = roleNorm[j].second
        val repNorm = QText.norm(rep)
        // لا يجوز أن يرد الطرفان معاً في الجملة
        if (toks.any { it.norm.removePrefix("و").removePrefix("ب").removePrefix("ف").removePrefix("ك") == repNorm }) return null
        val tk = toks[i]
        val nt = s.text.substring(0, tk.start) + pf + rep + s.text.substring(tk.end)
        return Mut(nt, windowOf(nt, tk.start, tk.start + pf.length + rep.length))
    }

    /** يحاول صنع نسخة خاطئة من جملة؛ يعيد null إن لم ينجح تغيير آمن. */
    private fun mutate(s: Sent, art: ArtInfo, r: Random): String? {
        val order = (0..4).toMutableList().also { it.shuffle(r) }
        for (m in order) {
            val mu = when (m) {
                0 -> mutQuantity(s, art, r)
                1 -> mutNegation(s, art, r)
                2 -> mutRef(s, art, r)
                3 -> mutAntonym(s, art, r)
                else -> mutRole(s, art, r)
            } ?: continue
            if (mu.text == s.text) continue
            val shown = display(mu.text)
            if (shown.length > 240 || shown == display(s.text)) continue
            if (windowExists(mu.window)) continue
            if (inLaw(mu.text) || inLaw(shown)) continue
            return shown
        }
        return null
    }

    // ───────────────────────── قدرات المواد ─────────────────────────

    private val capCache = arrayOfNulls<Set<QuizKind>>(law.arts.size)

    private fun caps(art: ArtInfo): Set<QuizKind> {
        capCache[art.idx]?.let { return it }
        val c = HashSet<QuizKind>()
        val weak = art.sents.count { good(it, false) }
        if (art.sents.any { clozeSent(it) }) c.add(QuizKind.CLOZE_QUANTITY)
        if (art.lists.any { usableList(it) }) c.add(QuizKind.LIST_MEMBERSHIP)
        if (art.defs.isNotEmpty()) c.add(QuizKind.DEFINITION)
        // الإكمال يُطرح من المواد القصيرة فقط، لأن الجمل في المواد الطويلة لا تُفهم وحدها
        if (bank.any { it.article == art.art.number }) c.add(QuizKind.COMPLETION)
        capCache[art.idx] = c
        return c
    }

    // ───────────────────────── بناء الأسئلة ─────────────────────────

    private class Opt(val text: String, val correct: Boolean, val note: String)

    /**
     * عدد الإجابات الصحيحة بين العبارات الثلاث الأولى: 0 (فيصح الخيار الرابع وحده)، أو 1، أو 2، أو 3.
     * يُختار بوزن ثابت، ويُقيَّد بما يتيحه المرشحون (عدد الصحيح والخاطئ المتاح).
     */
    private fun correctCountFor(good: Int, bad: Int, r: Random, multi: Boolean = false): Int? {
        // في أسئلة القوائم نفضّل الإجابات المتعددة، لأن الإجابة الواحدة هي الغالبة في باقي الأنواع
        val weights = if (multi) doubleArrayOf(0.04, 0.20, 0.46, 0.30) else doubleArrayOf(0.20, 0.35, 0.28, 0.17)
        val cand = (0..3).filter { it <= good && 3 - it <= bad }
        if (cand.isEmpty()) return null
        var x = r.nextDouble() * cand.sumOf { weights[it] }
        for (k in cand) {
            x -= weights[k]
            if (x <= 0) return k
        }
        return cand.last()
    }

    /**
     * يحوّل مرشحي السؤال (صحيح/خاطئ بأي عدد) إلى الصيغة النهائية: ثلاث عبارات مرقمة وخيار رابع
     * «لا شيء مما سبق» يصح وحده إذا لم تصح أيٌّ من العبارات الثلاث.
     */
    private fun finish(kind: QuizKind, stem0: String, opts0: List<Opt>, sources: List<ArtInfo>, header: String, r: Random, maxStem: Int = MAX_STEM_CHARS, multi: Boolean = false): QuizQuestion? {
        // الخيارات تبقى قصيرة، والسؤال يُعرض كاملاً ما لم يتجاوز الحد المسموح للنوع
        if (stem0.length > maxStem) return null
        val opts = opts0.filter { it.text.length <= MAX_OPTION_CHARS }
        val k = correctCountFor(opts.count { it.correct }, opts.count { !it.correct }, r, multi) ?: return null
        // في الأسئلة متعددة الإجابات يُصرَّح بذلك في نص السؤال، ولا يُقتطع منه شيء
        // التنبيه ثابت في كل أسئلة القوائم حتى لا يكشف عدد الإجابات
        val stem = if (kind == QuizKind.LIST_MEMBERSHIP) "$stem0 (اختر كل ما ينطبق)" else stem0
        val goodPick = opts.filter { it.correct }.shuffled(r).take(k)
        val target = if (goodPick.isEmpty()) 0.0 else goodPick.map { it.text.length.toDouble() }.average()
        val openers = goodPick.map { QText.norm(it.text.substringBefore(' ')) }.toSet()
        // البديل الخاطئ يُختار بقرب طوله من الصحيح، ويُتجنّب إن بدأ بالكلمة نفسها (مثل «إلا»)
        val badPick = opts.filter { !it.correct }.shuffled(r).sortedBy { o ->
            Math.abs(o.text.length - target) + (if (QText.norm(o.text.substringBefore(' ')) in openers) 40.0 else 0.0)
        }.take(3 - k)
        val content = goodPick + badPick
        if (content.size != 3) return null
        if (content.map { QText.norm(it.text) }.toSet().size != 3) return null
        if (content.any { it.text.isBlank() || it.text.length > 260 }) return null
        // الخيار الرابع دائماً «لا شيء مما سبق»: يصح إن لم تصح أيٌّ من الثلاث. وإن صحّت الثلاث يختارها المستخدم جميعاً.
        val fourth = if (k == 0) Opt(NONE_OPTION_TEXT, true, "لا تصح أيٌّ من العبارات الثلاث الأولى.")
            else Opt(NONE_OPTION_TEXT, false, "تصح عبارة على الأقل من العبارات الثلاث الأولى.")
        val sh = content.shuffled(r) + fourth
        val options = sh.mapIndexed { i, o -> QuizOption("o${i + 1}", o.text.replace(Regex("(?<=\\d)\\.(?=\\d{3}(?!\\d))"), "")) }
        val correct = sh.withIndex().filter { it.value.correct }.map { "o${it.index + 1}" }.toSet()
        val sb = StringBuilder()
        if (header.isNotBlank()) sb.append(header).append('\n')
        val groups = LinkedHashMap<String, MutableList<Int>>()
        for ((i, o) in sh.withIndex()) groups.getOrPut((if (o.correct) "✔ " else "✘ ") + o.note) { ArrayList() }.add(i + 1)
        for ((note, nums) in groups) {
            sb.append(if (nums.size == 1) "الخيار ${nums[0]}: " else "الخيارات ${nums.joinToString("، ")}: ").append(note).append('\n')
        }
        val keys = sources.map { it.art.key }.distinct()
        val fp = fingerprint(kind, stem, content.map { it.text })
        val reference = sources.firstOrNull()?.let { "${law.label} ${it.art.number} · ${law.title}" } ?: ""
        return QuizQuestion("q_$fp", law.lawId, stem, options, correct, sb.toString().trim(), keys, kind, fp, reference)
    }

    private fun truthCount(n: Int, r: Random): Int {
        val w = DoubleArray(n + 1)
        w[0] = 0.12; w[n] = 0.14
        for (i in 1 until n) w[i] = 0.74 / (n - 1)
        return weighted(r, w)
    }

    private fun tooSimilar(texts: List<String>): Boolean {
        val ids = texts.map { law.idsOf(it) }
        for (i in ids.indices) for (j in i + 1 until ids.size) if (law.similarity(ids[i], ids[j]) > 0.62) return true
        return false
    }
    // 3) إكمال عبارة بمقدار
    /** بدائل مقترحة لمقدار: أرقام شائعة في القوانين بالوحدة نفسها، غير قيمة المقدار الأصلية. */
    private fun generatedAlternatives(q: QText.Quantity): List<QText.Quantity> {
        if (q.text.startsWith("ال")) return emptyList()
        val base = when (q.unit) {
            "day" -> listOf(3, 5, 7, 8, 10, 15, 20, 30, 45, 60, 90, 120, 180)
            "month" -> listOf(1, 2, 3, 4, 6, 9, 12, 18, 24)
            "year" -> listOf(1, 2, 3, 4, 5, 6, 10, 12, 15, 16, 18, 20, 25, 30)
            "week" -> listOf(1, 2, 3, 4, 6, 8, 10, 14)
            "hour" -> listOf(12, 24, 48, 72, 96)
            "percent" -> listOf(1, 2, 3, 5, 10, 15, 20, 25, 30, 40, 50, 60, 75)
            "dirham" -> listOf(0.2, 0.4, 0.5, 2.0, 2.5, 5.0).map { (q.value * it).toInt() }.filter { it >= 100 }
            else -> return emptyList()
        }
        // البدائل قريبة من حجم المقدار الأصلي حتى لا يُستبعد بعضها بداهةً
        val values = base.filter { it.toDouble() != q.value && it >= q.value / 5 && it <= q.value * 5 }
            .sortedBy { Math.abs(Math.log(it / maxOf(q.value, 1e-9))) }.take(5)
        return values.mapNotNull { v ->
            val text = if (q.digits) digitForm(v, q.unit) else wordForm(v, q.unit)
            text?.let { QText.Quantity(0, 0, "", it, q.unit, v.toDouble(), q.digits) }
        }
    }

    private fun digitForm(v: Int, unit: String): String = when (unit) {
        "day" -> "$v " + if (v <= 10) "أيام" else "يوماً"
        "month" -> "$v " + when (v) { 1 -> "شهر"; 2 -> "شهرين"; in 3..10 -> "أشهر"; else -> "شهراً" }
        "year" -> "$v " + when (v) { 1 -> "سنة"; 2 -> "سنتين"; in 3..10 -> "سنوات"; else -> "سنة" }
        "week" -> "$v " + if (v <= 10) "أسابيع" else "أسبوعاً"
        "hour" -> "$v ساعة"
        "percent" -> "$v في المائة"
        "dirham" -> "$v درهم"
        else -> "$v"
    }

    private fun wordForm(v: Int, unit: String): String? = when (unit) {
        "day" -> mapOf(3 to "ثلاثة أيام", 5 to "خمسة أيام", 7 to "سبعة أيام", 10 to "عشرة أيام", 15 to "خمسة عشر يوماً",
            8 to "ثمانية أيام", 120 to "مائة وعشرين يوماً", 180 to "مائة وثمانين يوماً", 20 to "عشرين يوماً", 30 to "ثلاثين يوماً", 45 to "خمسة وأربعين يوماً", 60 to "ستين يوماً", 90 to "تسعين يوماً")[v]
        "month" -> mapOf(1 to "شهر واحد", 2 to "شهرين", 4 to "أربعة أشهر", 9 to "تسعة أشهر", 18 to "ثمانية عشر شهراً", 24 to "أربعة وعشرين شهراً", 3 to "ثلاثة أشهر", 6 to "ستة أشهر", 12 to "اثني عشر شهراً")[v]
        "year" -> mapOf(1 to "سنة واحدة", 2 to "سنتين", 3 to "ثلاث سنوات", 5 to "خمس سنوات", 10 to "عشر سنوات",
            4 to "أربع سنوات", 6 to "ست سنوات", 12 to "اثنتي عشرة سنة", 15 to "خمس عشرة سنة", 16 to "ست عشرة سنة",
            18 to "ثماني عشرة سنة", 20 to "عشرين سنة", 25 to "خمساً وعشرين سنة", 30 to "ثلاثين سنة")[v]
        else -> null
    }

    /** إحالة لا تُفهم دون نص آخر: يُستبعد سؤال البنك إلى أن تُعاد صياغته. */
    private val danglingRef = Regex("أعلاه|أدناه|المشار إلي|المذكور|(المادة|المادتين|المواد|الفصل|الفصلين|الفقرة|الفقرتين|الحالة|الحالات) (السابق|الموالي)|هذا (الباب|القسم|الفرع)")

    // 1) إكمال من النص: أسئلة مكتوبة يدوياً (لا تُولَّد آلياً)
    private fun qCompletion(art: ArtInfo, r: Random, multi: Boolean): QuizQuestion? {
        val all = bank.filter { it.article == art.art.number && !danglingRef.containsMatchIn(it.stem) }
        val item = all.filter { (it.correct.size >= 2) == multi }.ifEmpty { all }.shuffled(r).firstOrNull() ?: return null
        val order = (1..3).shuffled(r)
        val options = (order.map { item.options[it - 1] } + NONE_OPTION_TEXT).mapIndexed { i, t -> QuizOption("o${i + 1}", t) }
        val correct = order.withIndex().filter { it.value in item.correct }.map { "o${it.index + 1}" }.toMutableSet()
        if (item.correct.isEmpty()) correct.add("o4")
        val fp = fingerprint(QuizKind.COMPLETION, item.stem, item.options)
        val reference = "${law.label} ${art.art.number} · ${law.title}"
        return QuizQuestion("q_$fp", law.lawId, item.stem, options, correct, "راجع نص ${a(art)}.", listOf(art.art.key), QuizKind.COMPLETION, fp, reference)
    }

    private val lawQuantities: List<QText.Quantity> by lazy { law.arts.flatMap { it.quantities } }

    private fun qClozeQuantity(art: ArtInfo, r: Random): QuizQuestion? {
        val ss = art.sents.filter { clozeSent(it) }
        if (ss.isEmpty()) return null
        val s = ss.pick(r)
        val q = s.quantities.pick(r)
        // جملة تبدأ بالمقدار نفسه تكون غالباً مبتورة
        if (q.start < 8) return null
        // لا نسأل عن مقدار يتكرر في الجملة نفسها: يظهر الجواب في موضع آخر من الاقتباس
        if (s.quantities.count { it.key == q.key } > 1) return null
        // البدائل مقادير وردت فعلاً في القانون نفسه، بالوحدة والصياغة نفسيهما (مقادير المادة أولاً). لا أرقام مختلقة.
        val st = styleOf(q)
        // لا يُقبل بديل بعيد جداً عن حجم الجواب
        fun fits(it: QText.Quantity) = it.key != q.key && it.unit == q.unit && styleOf(it) == st && it.value >= q.value / 6 && it.value <= q.value * 6
        val own = art.quantities.filter { fits(it) }.shuffled(r)
        val fromLaw = lawQuantities.filter { fits(it) }.shuffled(r)
        val pool = (own + fromLaw).distinctBy { it.key }.distinctBy { plain(it.text) }
            .filter { plain(it.text) != plain(q.text) && !plain(s.text).contains(plain(it.text)) }
        // في «من … إلى …» لا يُعقل بديل يقل عن الحد الأدنى أو يفوق الأقصى
        val low = s.quantities.filter { it.unit == q.unit && it.end <= q.start }.maxOfOrNull { it.value } ?: 0.0
        val high = s.quantities.filter { it.unit == q.unit && it.start >= q.end }.minOfOrNull { it.value } ?: Double.MAX_VALUE
        val bounded = if (q.unit == "dirham" && low < q.value && q.value < high) pool.filter { it.value > low && it.value < high } else pool
        if (bounded.size < 3) return null
        val withheld = bounded.size >= 4 && r.nextDouble() < 0.08
        val dist = bounded
        val opts = ArrayList<Opt>()
        if (withheld) dist.take(4).forEach { opts.add(Opt(plain(it.text), false, "ليس هو المقدار الوارد في النص.")) }
        else {
            opts.add(Opt(plain(q.text), true, "هو المقدار الوارد في النص."))
            dist.take(2).forEach { opts.add(Opt(plain(it.text), false, "ليس هو المقدار الوارد في النص.")) }
        }
        // نص السؤال كاملاً، والمقدار وحده يُستبدل بفراغ، ثم نقطتان
        val full = QText.trimEnd(s.text.substring(0, q.start) + "……" + s.text.substring(q.end))
        val stem = full.trimEnd('.', ':', '،', ',', ' ')
        val header = "نص ${a(art)}: «${display(s.text)}»" + if (withheld) "\nالمقدار الصحيح «${q.text}» لم يكن بين الخيارات." else ""
        return finish(QuizKind.CLOZE_QUANTITY, stem, opts, listOf(art), header, r, MAX_FULL_STEM_CHARS)
    }
    private val leadIns = listOf("الآتية", "التالية", "الآتي", "التالي", "الاتيه", "التاليه", "يلي", "الآتيين", "التاليين").map { QText.norm(it) }

    private fun usableItem(x: String): Boolean {
        if (QText.wordCount(x) !in 1..14 || x.contains('\n')) return false
        if (x.startsWith("أو ") || x.startsWith("و ")) return false      // بند مجتزأ
        val last = QText.tokenize(x).lastOrNull()?.norm
        if (last != null && last in leadIns) return false      // بند هو مقدمة لقائمة أخرى
        if (QText.hasAnaphora(x)) return false                  // «المشار إليها في الفقرة…» لا يُفهم وحده
        return true
    }

    // 6) عناصر قائمة
    private val curatedDistractors = mapOf(
        "penal-code|35-2" to listOf("السجن المؤبد", "السجن المؤقت", "الإقامة الإجبارية", "التجريد من الحقوق الوطنية"),
        "penal-code|35-3" to listOf("السرقة", "النصب", "خيانة الأمانة", "إصدار شيك بدون رصيد", "السب العلني", "إهمال الأسرة"),
    )

    /** صنف القائمة من أول كلمة دالّة في تمهيدها. */
    private val categories = listOf("عقوب|يعاقب", "الجرائم|الجنح|الجنايات|المخالفات", "البيانات|يتضمن|تتضمن", "الوثائق|المستندات|مرفق",
        "يشترط|الشروط", "تتألف|يتألف|تتكون|يتكون|أعضاء", "تختص|يختص|المهام|يتولى|تتولى", "يمنع|يحظر", "يلتزم|التزامات|واجبات", "حقوق|الحق في")
        .map { Regex(it) }

    private fun categoryOf(intro: String): Int? =
        categories.withIndex().mapNotNull { (i, rx) -> rx.find(intro)?.let { i to it.range.first } }.minByOrNull { it.second }?.first

    private val listsByCategory by lazy {
        law.arts.flatMap { a -> a.lists.filter { usableList(it) }.map { a to it } }.groupBy { categoryOf(it.second.intro) }
    }

    private fun qListMembership(art: ArtInfo, r: Random): QuizQuestion? {
        val lists = art.lists.filter { usableList(it) }
        if (lists.isEmpty()) return null
        val lb = lists.pick(r)
        val own = lb.items.filter { usableItem(it) }.distinctBy { QText.norm(it) }
        val avgLen = own.map { QText.wordCount(it) }.average()
        val ownIds = own.map { law.idsOf(it) }
        // المشتتات من قوائم لها صنف هذه القائمة نفسه فقط (عقوبات مع عقوبات، بيانات مع بيانات...). بلا صنف معروف لا سؤال.
        val dist = ArrayList<String>()
        val category = categoryOf(lb.intro)
        if (category != null) {
            val artIds = law.idsOf(art.art.text).toHashSet()
            val near = listsByCategory[category].orEmpty().sortedBy { Math.abs(it.first.idx - art.idx) }
            for ((_, l2) in near) {
                if (dist.size >= 5) break
                if (l2 !== lb) {
                    val x = l2.items.filter { usableItem(it) }.shuffled(r).firstOrNull { c ->
                        val ids = law.idsOf(c)
                        val wc = QText.wordCount(c)
                        !vagueRef.containsMatchIn(c) && c.startsWith("إذا") == own.all { it.startsWith("إذا") } &&
                            wc >= avgLen * 0.5 - 1 && wc <= avgLen * 2.0 + 2 &&
                            ids.count { it in artIds } < ids.size * 0.6 &&
                            ownIds.none { law.similarity(it, ids) >= 0.25 } &&
                            dist.none { law.similarity(law.idsOf(it), ids) >= 0.4 }
                    }
                    if (x != null && dist.size < 5) dist.add(x)
                }
            }
        }
        // قوائم لها مشتتات مختارة يدوياً من الصنف نفسه (جرائم مع الجرائم، وعقوبات مع العقوبات)
        curatedDistractors["${law.lawId}|${art.art.number}"]?.let { dist.clear(); dist.addAll(it.shuffled(r)) }
        val n = if (own.size >= 4 && r.nextDouble() < 0.3) 5 else 4
        if (dist.size < 1 || own.size + dist.size < n) return null
        val tt = truthCount(n, r).coerceAtMost(own.size).coerceAtLeast(n - dist.size)
        if (tt > own.size) return null
        val opts = ArrayList<Opt>()
        own.shuffled(r).take(tt).forEach { opts.add(Opt(it, true, "ورد ضمن القائمة في ${a(art)}.")) }
        dist.take(n - tt).forEach { opts.add(Opt(it, false, "لم يرد ضمن هذه القائمة في ${a(art)}." )) }
        val intro = cleanIntro(lb).trimEnd(':', ' ', '،').trimEnd()
        // السؤال يُطرح مباشرة بعبارة القانون نفسها
        val direct = intro.replace(Regex("\\s+(ما يلي|كما يلي|ما يأتي)$"), "").trimEnd(':', ' ', '،', '.')
        val stem = if (Regex("(التالية|التالي|الآتية|الآتي)$").containsMatchIn(direct)) "$direct:" else "$direct ……"
        val header = "عناصر القائمة في ${a(art)}: " + own.joinToString("؛ ") { "«$it»" }.let { if (it.length > 380) it.take(377) + "…" else it }
        return finish(QuizKind.LIST_MEMBERSHIP, stem, opts, listOf(art), header, r, MAX_FULL_STEM_CHARS, multi = true)
    }
    // 8) تعريف مصطلح
    private fun qDefinition(art: ArtInfo, r: Random): QuizQuestion? {
        val d = art.defs.pick(r)
        val dIds = law.idsOf(d.def)
        val reverse = r.nextDouble() < 0.35
        val others = art.defs.filter { QText.norm(it.term) != QText.norm(d.term) && law.similarity(law.idsOf(it.def), dIds) < 0.5 }.shuffled(r)
        val picked = ArrayList<Definition>()
        for (o in others) {
            if (picked.size >= 4) break
            if (picked.any { QText.norm(it.term) == QText.norm(o.term) }) continue
            picked.add(o)
        }
        if (picked.size < 4) return null
        val withheld = r.nextDouble() < 0.15
        val opts = ArrayList<Opt>()
        val label = a(art)
        if (!reverse) {
            if (withheld) picked.take(4).forEach { opts.add(Opt(it.def, false, "تعريف مصطلح «${it.term}» وليس «${d.term}».")) }
            else {
                opts.add(Opt(d.def, true, "هو التعريف الوارد في $label."))
                picked.take(3).forEach { opts.add(Opt(it.def, false, "تعريف مصطلح «${it.term}» وليس «${d.term}».")) }
            }
            val stem = listOf(
                "يُقصد بـ«${d.term}» :",
                "التعريف الصحيح لـ«${d.term}» :",
                "ما المقصود بـ«${d.term}» :",
                "يُعرَّف «${d.term}» بأنه :",
                "«${d.term}» هو :",
            ).pick(r)
            return finish(QuizKind.DEFINITION, stem, opts, listOf(art), "نص $label: «${display(d.sent.text)}»", r)
        } else {
            if (withheld) picked.take(4).forEach { opts.add(Opt(it.term, false, "«${it.term}» مصطلح آخر.")) }
            else {
                opts.add(Opt(d.term, true, "هو المصطلح المعرَّف في $label."))
                picked.take(3).forEach { opts.add(Opt(it.term, false, "«${it.term}» مصطلح آخر.")) }
            }
            val stem = listOf(
                "«${d.def}» يُقصد به :",
                "ينطبق هذا التعريف على :",
                "التعريف أعلاه يصف :",
            ).pick(r)
            return finish(QuizKind.DEFINITION, stem, opts, listOf(art), "نص $label: «${display(d.sent.text)}»", r)
        }
    }

    // ───────────────────────── المنسّق ─────────────────────────

    private val multiArticles: Set<String> by lazy { bank.filter { it.correct.size >= 2 }.map { it.article }.toSet() }

    private val kindWeight = mapOf(
        QuizKind.COMPLETION to 24.0, QuizKind.CLOZE_QUANTITY to 12.0,
        QuizKind.LIST_MEMBERSHIP to 20.0, QuizKind.DEFINITION to 6.0,
    )

    private fun make(kind: QuizKind, art: ArtInfo, r: Random, multi: Boolean): QuizQuestion? = when (kind) {
        QuizKind.COMPLETION -> qCompletion(art, r, multi)
        QuizKind.CLOZE_QUANTITY -> qClozeQuantity(art, r)
        QuizKind.LIST_MEMBERSHIP -> qListMembership(art, r)
        QuizKind.DEFINITION -> qDefinition(art, r)
    }

    private val capableByKind: Map<QuizKind, List<ArtInfo>> by lazy {
        QuizKind.values().associateWith { k -> law.arts.filter { k in caps(it) } }
    }

    /** عدد المواد التي تصلح مصدراً لسؤال واحد على الأقل. */
    val usableArticles: Int by lazy { law.arts.count { caps(it).isNotEmpty() } }

    /**
     * يولّد [count] سؤالاً جديداً. لا يوجد سقف لبنك الأسئلة: إن استُنفدت المواد التي لم تُسأل بعد، يعيد
     * المحرك المواد نفسها بصيغ وخيارات مختلفة، ولا يكرر سؤالاً بصمته مسجّلة في [seen].
     */
    fun generate(count: Int, seen: SeenSnapshot, r: Random = Random(), allow: (String) -> Boolean = { true }): List<QuizQuestion> {
        val out = ArrayList<QuizQuestion>()
        if (usableArticles == 0) return out
        val batchFp = HashSet<String>()
        val usedArts = HashSet<Int>()
        val kinds = QuizKind.values()
        val pools = kinds.associateWith { k -> capableByKind[k]!!.filter { allow(it.art.number) } }
        val chosen = IntArray(kinds.size)
        val failures = IntArray(kinds.size)
        val disabled = BooleanArray(kinds.size)
        fun wArt(a0: ArtInfo): Double {
            val shown = seen.articleShown[a0.art.key] ?: 0
            val wrong = seen.articleWrong[a0.art.key] ?: 0
            return (1.0 / (1.0 + 1.5 * shown)) * (1.0 + 0.7 * minOf(wrong, 3)) + 0.004
        }
        var attempts = 0
        val maxAttempts = maxOf(800, count * 100)
        while (out.size < count && attempts < maxAttempts) {
            attempts++
            val relaxed = attempts > maxOf(160, count * 30)
            val kw = DoubleArray(kinds.size) { i ->
                // سقف لكل نوع (40٪ من الأسئلة) حتى لا يطغى نوع واحد على التنويع المطلوب
                if (disabled[i] || pools[kinds[i]]!!.isEmpty() || chosen[i] > count * 0.4) 0.0
                else (kindWeight[kinds[i]] ?: 5.0) / (1.0 + 0.4 * chosen[i])
            }
            if (kw.all { it == 0.0 }) { if (disabled.any { it }) java.util.Arrays.fill(disabled, false); else break; continue }
            val ki = weighted(r, kw)
            val kind = kinds[ki]
            // أغلب أسئلة الإكمال متعددة الإجابات، لأن أسئلة المقادير إجابتها واحدة بطبيعتها
            val wantMulti = r.nextDouble() < MULTI_SHARE
            val pool = if (kind == QuizKind.COMPLETION && wantMulti)
                pools[kind]!!.filter { it.art.number in multiArticles }.ifEmpty { pools[kind]!! }
            else pools[kind]!!
            val w = DoubleArray(pool.size) { i ->
                val u = pool[i]
                val seenKinds = seen.articleKinds[u.art.key]
                wArt(u) * (if (seenKinds != null && kind.code in seenKinds) 0.35 else 1.0) *
                    (if (u.idx in usedArts) (if (relaxed) 0.6 else 0.0) else 1.0)
            }
            val art = pool[weighted(r, w)]
            val q = try { make(kind, art, r, wantMulti) } catch (e: IndexOutOfBoundsException) { null }
            if (q == null) { if (++failures[ki] >= 60) disabled[ki] = true; continue }
            if (q.fingerprint in seen.fingerprints || q.fingerprint in batchFp) continue
            failures[ki] = 0
            chosen[ki]++
            batchFp.add(q.fingerprint)
            for (k in q.sources) law.arts.firstOrNull { it.art.key == k }?.let { usedArts.add(it.idx) }
            out.add(q)
        }
        return out
    }
}
