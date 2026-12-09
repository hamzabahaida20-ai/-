package ma.juris.quiz

/** جملة من مادة، مع بيانات مشتقة تُحسب عند الحاجة. */
class Sent(val text: String, val art: Int, val isItem: Boolean) {
    val norm: String = QText.norm(text)
    val toks: List<QText.Tok> by lazy { QText.tokenize(text) }
    val quantities: List<QText.Quantity> by lazy { QText.quantities(text, toks) }
    val refs: List<QText.Ref> by lazy { QText.refs(text) }
    val wordCount: Int get() = toks.size
    /** مجموعة الكلمات المطبّعة (ترتيب تصاعدي) للمقارنة التقريبية. */
    var ids: IntArray = IntArray(0)
}

class ListBlock(val intro: String, val items: List<String>)

class Definition(val term: String, val def: String, val sent: Sent)

class ArtInfo(val idx: Int, val art: SrcArticle, val sents: List<Sent>, val lists: List<ListBlock>) {
    val norm: String = QText.norm(art.text)
    val quantities: List<QText.Quantity> by lazy { sents.flatMap { it.quantities } }
    val quantityKeys: Set<String> by lazy { quantities.map { it.key }.toSet() }
    val refNumbers: Set<Int> by lazy { sents.flatMap { it.refs }.map { it.number }.toSet() }
    var defs: List<Definition> = emptyList()
}

/**
 * فهرس قانون واحد مبنيّ حصراً على نصوص موادّه (من ملف JSON الخاص به).
 * يُبنى مرة واحدة ويُعاد استعماله في كل توليد.
 */
class LawIndex(val lawId: String, val title: String, val label: String, articles: List<SrcArticle>) {
    private val termStop = setOf("في", "من", "على", "الى", "عن", "ان", "ما", "اذا", "لا", "قد", "كل", "هذا", "هذه", "ذلك", "او", "ثم", "حتى", "بعد", "قبل", "عند", "الذي", "التي")
    val arts: List<ArtInfo>
    /** نص القانون كاملاً مطبّعاً، للتأكد من أن عبارة مغيّرة لا ترد حرفياً في القانون. */
    val corpus: String
    /** كلمات القانون المطبّعة بلا ترقيم، مفصولة بمسافة، وبين المواد « | »: للتحقق من نوافذ العبارات المغيّرة. */
    val tokCorpus: String
    val tokenFreq = HashMap<String, Int>()
    /** عبارة مطبّعة ← المواد التي ترد فيها. */
    val sentenceArts = HashMap<String, MutableList<Int>>()
    val allSents: List<Sent>
    val quantityPool: List<QText.Quantity>
    private val tokenIds = HashMap<String, Int>()
    val labelPlural: String = if (label.startsWith("الفصل")) "الفصول" else "المواد"
    /** أرقام المواد العددية (للإحالات). */
    val numericArticleNumbers: List<Int>

    init {
        val list = ArrayList<ArtInfo>(articles.size)
        val all = ArrayList<Sent>()
        for ((i, a) in articles.withIndex()) {
            val paras = QText.paragraphs(a.text)
            val sents = ArrayList<Sent>()
            val lists = ArrayList<ListBlock>()
            var intro = ""
            var items = ArrayList<String>()
            fun closeList() {
                if (items.size >= 3 && intro.isNotBlank()) lists.add(ListBlock(intro, items.toList()))
                items = ArrayList(); intro = ""
            }
            var lastPara = ""
            for (p in paras) {
                if (QText.isListItem(p)) {
                    if (items.isEmpty()) intro = if (lastPara.trimEnd().endsWith(":")) QText.trimEnd(lastPara).let { it } else ""
                    val it2 = QText.trimEnd(QText.stripListMarker(p))
                    items.add(it2)
                    sents.add(Sent(it2, i, true))
                } else {
                    closeList()
                    for (s in QText.splitSentences(p)) sents.add(Sent(s, i, false))
                    lastPara = p
                }
            }
            closeList()
            val info = ArtInfo(i, a, sents, lists)
            list.add(info); all.addAll(sents)
        }
        arts = list
        allSents = all
        val sb = StringBuilder()
        for (a in arts) { sb.append(a.norm).append('\n') }
        corpus = sb.toString()
        val tc = StringBuilder()
        for (a in arts) { tc.append(' ').append(QText.tokenize(a.art.text).joinToString(" ") { it.norm }).append(" | ") }
        tokCorpus = tc.toString()
        for (s in all) {
            val toks = s.toks.map { it.norm }
            for (t in toks) tokenFreq.merge(t, 1, Int::plus)
            s.ids = toks.map { tokenIds.getOrPut(it) { tokenIds.size } }.distinct().sorted().toIntArray()
            if (!s.isItem) sentenceArts.getOrPut(s.norm) { ArrayList() }.let { if (it.isEmpty() || it.last() != s.art) it.add(s.art) }
        }
        // مجمع المقادير: عبارات فريدة (بالنص المطبّع)
        val seen = HashSet<String>()
        val pool = ArrayList<QText.Quantity>()
        for (s in all) for (q in s.quantities) if (seen.add(QText.norm(q.text))) pool.add(q)
        quantityPool = pool
        numericArticleNumbers = articles.mapNotNull { it.number.toIntOrNull() }.distinct()
        for (a in arts) a.defs = extractDefinitions(a)
    }

    /** تشابه جاكار بين مجموعتي كلمات. */
    fun similarity(a: IntArray, b: IntArray): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var i = 0; var j = 0; var inter = 0
        while (i < a.size && j < b.size) {
            if (a[i] == b[j]) { inter++; i++; j++ } else if (a[i] < b[j]) i++ else j++
        }
        return inter.toDouble() / (a.size + b.size - inter)
    }

    fun idsOf(text: String): IntArray =
        QText.tokenize(text).map { it.norm }.mapNotNull { tokenIds[it] }.distinct().sorted().toIntArray()

    /** أعلى تشابه بين الجملة وأي جملة في مادة غير مستثناة. */
    fun maxSimilarityOutside(s: Sent, excludeArts: Set<Int>): Double {
        var best = 0.0
        for (o in allSents) {
            if (o.art in excludeArts || o === s) continue
            if (o.ids.size * 2 < s.ids.size || s.ids.size * 2 < o.ids.size) continue
            val v = similarity(s.ids, o.ids)
            if (v > best) best = v
        }
        return best
    }


    private fun extractDefinitions(a: ArtInfo): List<Definition> {
        val out = ArrayList<Definition>()
        for (s in a.sents) {
            if (s.isItem) continue
            val t = s.toks
            val k = t.indexOfFirst { it.norm == "هو" || it.norm == "هي" }
            if (k < 1 || k > 4) continue
            val termToks = t.subList(0, k)
            if (!termToks[0].norm.startsWith("ال")) continue
            if (termToks.any { it.norm in termStop }) continue
            if (termToks.any { it.norm.length > 3 && it.norm.startsWith("ي") && !it.norm.startsWith("ال") }) continue
            val term = s.text.substring(termToks.first().start, termToks.last().end)
            val def = QText.trimEnd(s.text.substring(t[k].end).trim())
            val w = QText.wordCount(def)
            if (w < 4 || w > 32 || def.length > 230) continue
            out.add(Definition(term, def, s))
        }
        return out
    }
}
