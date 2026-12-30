import kotlinx.coroutines.*
import ma.juris.JurisApp
import ma.juris.data.*
import ma.juris.quiz.*
import ma.juris.ui.QuizViewModel
import ma.juris.ui.Outcome
import java.io.File

suspend fun awaitUntil(what: String, ms: Long = 20000, c: () -> Boolean) {
    val t0 = System.currentTimeMillis()
    while (!c()) { if (System.currentTimeMillis() - t0 > ms) error("timeout: $what"); delay(15) }
}
fun check(c: Boolean, m: String) { if (!c) { println("FAIL: $m"); System.exit(1) } else println("ok: $m") }

fun main() = runBlocking {
    val laws = HashMap<String, Triple<String, String, List<SrcArticle>>>()
    var cur = ""; var title = ""; var label = ""; var arts = ArrayList<SrcArticle>()
    fun flush() { if (cur.isNotEmpty()) laws[cur] = Triple(title, label, arts) }
    for (l in File("/tmp/qh/laws.tsv").readLines()) {
        if (l.startsWith("#LAW")) { flush(); val p = l.split('\t'); cur = p[1]; title = p[2]; label = p[3]; arts = ArrayList(); continue }
        val p = l.split('\t'); arts.add(SrcArticle(p[1], p[1], p[2].replace("\\n", "\n").replace("\\\\", "\\")))
    }
    flush()
    val repo = Repository(laws); val settings = SettingsStore(); val app = JurisApp(repo, settings)

    // 1) اختبار بعدد ثابت 20
    settings.cur = SettingsStore.Settings(0, 20)
    var vm = QuizViewModel(app, "family-code")
    awaitUntil("first batch") { !vm.loading }
    check(vm.questions.size == 20 && !vm.endless && vm.total == 20, "fixed quiz: 20 questions generated in the first batch")
    for (i in 0 until 20) { vm.index = i; vm.onShown(); if (i % 3 == 0) vm.select(vm.questions[i].options.first().id); if (i % 7 == 0) vm.toggleNone() }
    check(vm.isLast, "last question is detected")
    vm.finish()
    check(vm.finished && vm.questions.size == 20, "finished with 20 questions")
    check(vm.correctCount + vm.wrongCount + vm.blankCount == 20, "outcomes add up to 20")
    awaitUntil("history marks") { repo.rows.size == 20 }
    check(repo.rows.values.all { it.times == 1 }, "20 distinct fingerprints recorded as shown")
    val firstFps = repo.rows.values.map { it.fp }.toSet()

    // 2) اختبار جديد في الجلسة نفسها: لا تكرار
    vm.start(); awaitUntil("restart") { !vm.loading && !vm.finished && vm.questions.isNotEmpty() }
    check(vm.questions.map { it.fingerprint }.none { it in firstFps }, "restart: no question repeats the previous quiz")

    // 3) اختبار 50 سؤالاً: دفعات + جلب مسبق
    settings.cur = SettingsStore.Settings(1, 50)
    vm = QuizViewModel(app, "labor-code".takeIf { it in laws } ?: "family-code")
    awaitUntil("first batch 50") { !vm.loading }
    check(vm.questions.size == 20, "fixed 50: first batch is 20 (progressive loading)")
    var steps = 0
    while (true) {
        vm.onShown()
        if (vm.isLast) break
        awaitUntil("next question ready at $steps") { vm.hasNext }
        vm.index++; steps++
    }
    check(vm.index == 49 && vm.questions.size == 50, "fixed 50: reached question 50 with prefetch (size=${vm.questions.size})")
    vm.finish(); check(vm.questions.size == 50 && vm.mode == 1, "fixed 50: finished, Canadian mode loaded")
    check(vm.questions.map { it.fingerprint }.toSet().size == 50, "fixed 50: all fingerprints unique")

    // 4) اختبار مفتوح
    settings.cur = SettingsStore.Settings(0, 0)
    vm = QuizViewModel(app, "penal-code")
    awaitUntil("endless first") { !vm.loading }
    check(vm.endless && vm.questions.size == 20, "endless: first batch of 20")
    for (i in 0 until 55) {
        vm.onShown()
        awaitUntil("endless next $i") { vm.hasNext }
        vm.index++
    }
    vm.onShown()
    check(vm.questions.size >= 56 && !vm.isLast, "endless: kept generating (size=${vm.questions.size}) and never reports last")
    val total = vm.questions.size
    vm.finish()
    check(vm.finished && vm.questions.size == vm.index + 1, "endless: finish trims to the questions reached (${vm.questions.size})")
    check(vm.questions.map { it.fingerprint }.toSet().size == vm.questions.size, "endless: fingerprints unique across batches")

    // 5) قانون صغير وطلب كبير: يتكيّف العدد المطلوب
    settings.cur = SettingsStore.Settings(0, 500)
    vm = QuizViewModel(app, "constitution".takeIf { it in laws } ?: "family-code")
    awaitUntil("big first") { !vm.loading }
    println("info: requested 500 → first batch ${vm.questions.size}")
    println("ALL VM SCENARIOS PASSED")
    System.exit(0)
}
