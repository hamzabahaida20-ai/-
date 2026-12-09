import ma.juris.quiz.*
import java.io.PrintStream
import java.util.Random

fun main(args: Array<String>) {
    val out = PrintStream(java.io.FileOutputStream("/tmp/qh/sim.out"), true, "UTF-8")
    val laws = load().filter { it.id == args[0] }
    val quizzes = args[1].toInt(); val per = args[2].toInt()
    val law = laws.first()
    val idx = LawIndex(law.id, law.title, law.label, law.arts)
    val eng = QuizEngine(idx)
    val fps = HashSet<String>(); val shown = HashMap<String, Int>(); val kinds = HashMap<String, MutableSet<String>>()
    var dup = 0; var total = 0; var short = 0
    val rnd = Random(2026)
    var tTotal = 0L
    for (qz in 1..quizzes) {
        val snap = SeenSnapshot(HashSet(fps), HashMap(shown), kinds.mapValues { it.value.toSet() }, emptyMap())
        val t0 = System.nanoTime()
        val qs = eng.generate(per, snap, rnd)
        tTotal += System.nanoTime() - t0
        if (qs.size < per) short++
        for (q in qs) {
            total++
            if (!fps.add(q.fingerprint)) dup++
            for (k in q.sources) { shown.merge(k, 1, Int::plus); kinds.getOrPut(k) { HashSet() }.add(q.kind.code) }
        }
        if (qz % (quizzes / 8).coerceAtLeast(1) == 0 || qz == 1)
            out.println("quiz $qz: total=$total dupFP=$dup shortQuizzes=$short coveredArticles=${shown.size}/${idx.arts.size} maxShownPerArticle=${shown.values.maxOrNull()} avgGen=${tTotal / qz / 1_000_000}ms")
    }
}
