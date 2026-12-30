import org.junit.Test
fun main() {
    val c = Class.forName("ma.juris.quiz.QuizEngineTest")
    var failed = 0
    for (m in c.declaredMethods.filter { it.isAnnotationPresent(Test::class.java) }.sortedBy { it.name }) {
        val t0 = System.currentTimeMillis()
        try { m.invoke(c.getDeclaredConstructor().newInstance()); println("PASS ${m.name} (${System.currentTimeMillis() - t0}ms)") }
        catch (e: java.lang.reflect.InvocationTargetException) { failed++; println("FAIL ${m.name}: ${e.targetException.message}") }
    }
    println(if (failed == 0) "ALL TESTS PASSED" else "$failed FAILED"); System.exit(failed)
}
