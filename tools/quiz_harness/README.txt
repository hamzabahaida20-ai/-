أدوات تحقق خارج التطبيق (JVM فقط) لمحرك الاختبارات app/src/main/java/ma/juris/quiz:
1) تحويل الحزم إلى TSV:  انظر pack_to_tsv.py
2) تجميع:  kotlinc app/src/main/java/ma/juris/core/ArabicText.kt app/src/main/java/ma/juris/quiz/*.kt tools/quiz_harness/*.kt -include-runtime -d harness.jar
3) تشغيل:  java -jar harness.jar all 60 S,L,Q   (قانون|all، عدد الأسئلة، أنواع للعرض)  → harness.out
4) محاكاة تجدّد الاختبارات: java -cp harness.jar SimKt family-code 120 20  → sim.out
المسارات داخل Harness.kt وSim.kt تشير إلى /tmp/qh ويجب تعديلها.

اختبارات إضافية (JVM، دون أندرويد):
- اختبارات الوحدة: app/src/test/java/ma/juris/quiz/QuizEngineTest.kt (تعمل مع Gradle: gradle test).
  للتشغيل السريع دون Gradle: kotlinc ArabicText.kt quiz/*.kt QuizEngineTest.kt JunitStub.kt Run.kt -include-runtime -d jt.jar && java -cp jt.jar RunKt
- منطق جلسة الاختبار (الدفعات، الوضع المفتوح، السجل): مجلد vm_check — يُجمَّع مع نسخة من QuizViewModel المقتطعة من ui/Quiz.kt
  مقابل بدائل مبسّطة لمكتبات Compose/Lifecycle (انظر Stubs*.kt)، ويحتاج kotlinx-coroutines-core-jvm.jar.
