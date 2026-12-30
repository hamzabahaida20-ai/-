package org.junit
@Target(AnnotationTarget.FUNCTION) @Retention(AnnotationRetention.RUNTIME) annotation class Test
object Assert {
    @JvmStatic fun assertTrue(c: Boolean) { if (!c) throw AssertionError("assertTrue failed") }
    @JvmStatic fun assertTrue(m: String, c: Boolean) { if (!c) throw AssertionError(m) }
    @JvmStatic fun assertFalse(c: Boolean) { if (c) throw AssertionError("assertFalse failed") }
    @JvmStatic fun assertEquals(a: Any?, b: Any?) { if (a != b) throw AssertionError("expected <$a> but was <$b>") }
    @JvmStatic fun assertEquals(m: String, a: Any?, b: Any?) { if (a != b) throw AssertionError("$m: expected <$a> but was <$b>") }
    @JvmStatic fun assertEquals(a: Double, b: Double, d: Double) { if (Math.abs(a - b) > d) throw AssertionError("expected <$a> but was <$b>") }
}
