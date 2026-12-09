import ma.juris.quiz.*
import java.io.File
import java.io.PrintStream
import java.util.Random

class LawData(val id: String, val title: String, val label: String, val arts: MutableList<SrcArticle> = ArrayList())

fun load(): List<LawData> {
    val laws = ArrayList<LawData>()
    for (l in File("/tmp/qh/laws.tsv").readLines(Charsets.UTF_8)) {
        if (l.startsWith("#LAW")) { val p = l.split('\t'); laws.add(LawData(p[1], p[2], p[3])); continue }
        val p = l.split('\t'); val t = p[2].replace("\\n", "\n").replace("\\\\", "\\")
        laws.last().arts.add(SrcArticle(p[1], p[1], t))
    }
    return laws
}

fun main(args: Array<String>) {
    val out = PrintStream(java.io.FileOutputStream("/tmp/qh/harness.out"), true, "UTF-8")
    val only = args.getOrNull(0)
    val perLaw = args.getOrNull(1)?.toInt() ?: 40
    val showKinds = args.getOrNull(2)
    val laws = load().filter { only == null || only == "all" || it.id == only }
    val total = HashMap<QuizKind, Int>(); val correctDist = HashMap<Int, Int>()
    var bad = 0; var allQ = 0
    for (law in laws) {
        val t0 = System.nanoTime()
        val idx = LawIndex(law.id, law.title, law.label, law.arts)
        val t1 = System.nanoTime()
        val eng = QuizEngine(idx)
        val qs = eng.generate(perLaw, SeenSnapshot.EMPTY, Random(42))
        val t2 = System.nanoTime()
        out.println("=== ${law.id}: ${law.arts.size} arts, usable=${eng.usableArticles}, index ${(t1 - t0) / 1_000_000}ms, gen ${qs.size}q ${(t2 - t1) / 1_000_000}ms")
        val kinds = qs.groupingBy { it.kind }.eachCount(); out.println("    kinds: $kinds")
        for (q in qs) {
            allQ++; total.merge(q.kind, 1, Int::plus); correctDist.merge(q.correct.size, 1, Int::plus)
            // invariants
            val inverse = q.text.contains("خاطئة") || q.text.contains("تخالف") || q.text.contains("غير المطابقة") || q.text.contains("غير الصحيحة") || q.text.contains("يخالف")
            if (q.kind == QuizKind.STATEMENTS || q.kind == QuizKind.STATEMENTS_LAW) {
                for (o in q.options) {
                    val verb = idx.tokCorpus.contains(QText.tokenize(o.text).joinToString(" ") { it.norm })
                    val truth = if (inverse) o.id !in q.correct else o.id in q.correct
                    if (verb != truth) { bad++; out.println("  !! INVARIANT ${q.kind} ${o.text} verbatim=$verb truth=$truth") }
                }
            }
            if (q.options.map { QText.norm(it.text) }.toSet().size != q.options.size) { bad++; out.println("  !! DUP options") }
            if (!q.correct.all { c -> q.options.any { it.id == c } }) { bad++; out.println("  !! correct not in options") }
        }
        if (showKinds != null) {
            val want = showKinds.split(',').toSet()
            for (q in qs.filter { it.kind.code in want }.take(6)) {
                out.println("--- [${q.kind.code}] ${q.text}")
                for ((i, o) in q.options.withIndex()) out.println("   ${i + 1}) ${if (o.id in q.correct) "✔" else " "} ${o.text}")
                out.println("   ${q.explanation.replace("\n", "\n   ")}")
            }
        }
    }
    out.println("TOTAL $allQ questions; kinds=$total; correct-count dist=${correctDist.toSortedMap()}; violations=$bad")
}
