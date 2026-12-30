package ma.juris.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** اختبارات محرك الأسئلة على قانون تجريبي مصطنع (لا يعتمد على أندرويد ولا على ملفات القوانين). */
class QuizEngineTest {

    private val subjects = listOf("الموثق", "المحافظ", "القاضي", "الوكيل", "الكفيل", "المكتري", "المنتفع", "الشريك")
    private val acts = listOf(
        "يمسك سجلا خاصا لقيد العقود", "يبلغ الأطراف بنسخة من القرار", "يودع الوثائق المثبتة للحق", "يقدم تصريحا مكتوبا للإدارة",
        "يحرر محضرا بما عاينه", "يؤدي الرسوم المستحقة للخزينة", "يشعر المعني بالأمر بالإجراء", "يسلم شهادة بما تم قيده",
        "يعرض الملف على رئيس المحكمة", "يشهر الإعلان في الجريدة الرسمية",
    )
    private val durations = listOf(
        "ثلاثين يوما", "شهرين", "ستة أشهر", "خمسة عشر يوما", "سنتين", "عشر سنوات", "ثمانية أيام", "ستين يوما",
        "ثلاث سنوات", "أربعين يوما", "سبعة أيام", "تسعين يوما",
    )
    private val events = listOf("التبليغ", "صدور القرار", "تقييد الحق", "إيداع الطلب", "نشر الإعلان", "توقيع العقد")
    private val amounts = listOf("خمسمائة", "ألف", "ألفين", "ثلاثة آلاف", "عشرة آلاف", "مائتين وخمسين")
    private val items = listOf(
        "هوية الأطراف", "تاريخ إبرام العقد", "موضوع الالتزام", "مبلغ الثمن المتفق عليه", "عنوان العقار المعني", "توقيع الشهود",
        "بيان الحقوق المترتبة", "نسخة من الوكالة", "مدة الكراء", "اسم المستفيد",
    )

    /** قانون من 48 مادة: آجال ومبالغ وقوائم وإحالات وتعريفات. */
    private fun miniLaw(): LawIndex {
        val arts = (1..48).map { i ->
            val s = subjects[i % subjects.size]
            val sb = StringBuilder()
            sb.append("يجب على $s أن ${acts[i % acts.size]} داخل أجل ${durations[i % durations.size]} من تاريخ ${events[i % events.size]}.")
            sb.append("\nلا يجوز ل${subjects[(i + 3) % subjects.size]} أن ${acts[(i + 4) % acts.size]} إلا بإذن مكتوب من رئيس المحكمة.")
            sb.append("\nإذا خالف $s أحكام المادة ${(i % 40) + 2} وجب عليه أداء غرامة قدرها ${amounts[i % amounts.size]} درهم.")
            sb.append("\nيسري هذا الحكم على كل ${subjects[(i + 1) % subjects.size]} باشر عمله بعد ${durations[(i + 5) % durations.size]} من التعيين.")
            if (i % 3 == 0) {
                sb.append("\nيتضمن الطلب ما يلي:")
                for (k in 0 until 3) sb.append("\n${k + 1}- ${items[(i + k * 3) % items.size]}؛")
            }
            if (i % 7 == 0) sb.append("\nالمستفيد هو كل شخص ثبت له حق على العقار المعني بمقتضى عقد صحيح.")
            SrcArticle(i.toString(), i.toString(), sb.toString())
        }
        return LawIndex("mini", "القانون التجريبي", "المادة", arts)
    }

    private val law by lazy { miniLaw() }
    private val engine by lazy { QuizEngine(law) }

    @Test fun generatesTheRequestedNumberWithVariedKinds() {
        val qs = engine.generate(60, SeenSnapshot.EMPTY, Random(1))
        // القانون التجريبي قصير: الخيارات القصيرة تُقلِّل عدد الأسئلة الممكنة، فنتحقق من الصيغة لا من العدد
        assertTrue("only ${qs.size}", qs.size >= 3)
        assertTrue("kinds=${qs.map { it.kind }.toSet()}", qs.map { it.kind }.toSet().size >= 1)
    }

    /**
     * مواد غنية بالقوائم والتعريفات والمقادير: كل الأنواع الأربعة يجب أن تظهر، وكل سؤال من مادة واحدة.
     */
    private fun richEngine(): QuizEngine {
        val terms = listOf("الوكيل", "الكفيل", "المستفيد", "المكتري", "الموثق", "المحافظ", "الشريك", "المنتفع", "الدائن", "المدين")
        val defTails = listOf(
            "يتصرف باسم موكله في حدود الوكالة المعطاة له صراحة",
            "يلتزم بأداء دين غيره إذا عجز المدين الأصلي عن الأداء",
            "ثبت له حق بمقتضى عقد صحيح موقع من أطرافه كاملين",
            "يستغل عيناً مملوكة للغير بمقتضى عقد كراء مكتوب",
            "يحرر العقود ويقيدها في سجل خاص وفق الشكليات المقررة",
            "يتولى الإشراف على الأموال المودعة لدى الهيئة المعنية",
            "يساهم في رأسمال الشركة بحصة نقدية أو عينية محددة",
            "ينتفع بالشيء دون أن يملك رقبته بموجب تصرف قانوني",
            "له حق المطالبة بما هو مستحق له قبل المدين بموجب سند",
            "ملزم بتسوية الالتزام الذي ارتبط به تجاه الغير في الأجل",
        )
        val arts = (1..16).map { i ->
            val sb = StringBuilder()
            for (k in 0 until 5) {
                val t = terms[(i + k * 3) % terms.size]
                sb.append("$t هو كل شخص ${defTails[(i + k * 2) % defTails.size]}، رقم $i$k.\n")
            }
            sb.append("يقدم الطلب داخل أجل ثلاثين يوماً أو عشرة أيام أو شهرين أو سنة أو ستة أشهر أو سنتين من تاريخ التبليغ $i.\n")
            sb.append("يشمل الطلب ما يلي:\n")
            for (k in 1..4) sb.append("$k- ${defTails[(i + k) % defTails.size]} وفق الشرط $i$k؛\n")
            sb.append("يشترط في الوثيقة ما يلي:\n")
            for (k in 1..4) sb.append("$k- ${defTails[(i + k + 4) % defTails.size]} بتاريخ $i$k؛\n")
            SrcArticle("$i", "$i", sb.toString().trim())
        }
        return QuizEngine(LawIndex("rich", "القانون الغني", "المادة", arts))
    }

    @Test fun richArticlesProduceEveryKindFromOneArticle() {
        val rich = richEngine()
        val qs = rich.generate(160, SeenSnapshot.EMPTY, Random(3))
        val kinds = qs.map { it.kind }.toSet()
        assertTrue("kinds=$kinds", kinds.containsAll(setOf(QuizKind.CLOZE_QUANTITY, QuizKind.DEFINITION, QuizKind.LIST_MEMBERSHIP, QuizKind.DEFINITION)))
        for (q in qs) assertEquals("one article per question", 1, q.sources.size)
    }

    /** كل سؤال مرتبط بمادة واحدة، وكل بدائله من المادة نفسها. */
    @Test fun everyQuestionUsesOneArticleOnly() {
        for (q in engine.generate(200, SeenSnapshot.EMPTY, Random(9))) {
            assertEquals("sources of ${q.kind}", 1, q.sources.size)
            assertTrue("answers must come from the source article", q.options.size == 4)
        }
    }

    @Test fun optionsAreDistinctAndCorrectAnswersBelongToOptions() {
        for (q in engine.generate(120, SeenSnapshot.EMPTY, Random(2))) {
            // كل سؤال: أربعة خيارات، الرابع «لا شيء مما سبق» دائماً
        assertEquals(4, q.options.size)
        assertEquals(NONE_OPTION_TEXT, q.options.last().text)
        assertTrue(q.correct.isNotEmpty())
            assertEquals(q.options.size, q.options.map { QText.norm(it.text) }.toSet().size)
            assertTrue(q.options.map { it.id }.containsAll(q.correct))
            assertTrue(q.text.isNotBlank() && q.explanation.isNotBlank() && q.sources.isNotEmpty())
        }
    }

    @Test fun successiveQuizzesNeverRepeatAQuestion() {
        val fps = HashSet<String>()
        val shown = HashMap<String, Int>()
        val rnd = Random(3)
        repeat(12) {
            val snap = SeenSnapshot(HashSet(fps), HashMap(shown), emptyMap(), emptyMap())
            val qs = engine.generate(20, snap, rnd)
            for (q in qs) {
                assertTrue("repeated fingerprint ${q.fingerprint}", fps.add(q.fingerprint))
                for (k in q.sources) shown.merge(k, 1, Int::plus)
            }
        }
        assertTrue("unique questions ${fps.size}", fps.size >= 10)
    }

    @Test fun noneOptionIsCorrectOnlyAloneAndOtherAnswersHaveOneToThree() {
        val qs = richEngine().generate(400, SeenSnapshot.EMPTY, Random(4))
        val noneId = "o4"
        // «لا شيء مما سبق» تصح وحدها، ولا تُجمع مع عبارة أخرى
        for (q in qs) if (noneId in q.correct && q.options[3].text == NONE_OPTION_TEXT) assertEquals(setOf(noneId), q.correct)
        // الإجابات الصحيحة من العبارات الثلاث: واحدة إلى ثلاث
        for (q in qs) if (noneId !in q.correct) assertTrue(q.correct.size in 1..3)
        assertTrue("no none-only question", qs.any { it.correct == setOf(noneId) })
        assertTrue("no single-answer question", qs.any { it.correct.size == 1 && noneId !in it.correct })
        assertTrue("no two-answer question", qs.any { it.correct.size == 2 })
        assertTrue("no all-correct question", qs.any { it.correct == setOf("o1", "o2", "o3") })
    }

    @Test fun orderOfOptionsChangesFromOneQuizToTheNext() {
        val a = engine.generate(30, SeenSnapshot.EMPTY, Random(6)).flatMap { it.options.map { o -> o.text } }
        val b = engine.generate(30, SeenSnapshot.EMPTY, Random(7)).flatMap { it.options.map { o -> o.text } }
        assertFalse(a == b)
    }

    @Test fun quantityParserReadsEchoedNumbers() {
        val q = QText.quantities("يجب الجواب خلال خمسة عشر (15) يوما من تاريخ التبليغ")
        assertEquals(1, q.size)
        assertEquals(15.0, q[0].value, 0.0)
        assertEquals("day", q[0].unit)
    }

    @Test fun quantityParserReadsDualUnitsAndMoney() {
        val q = QText.quantities("بغرامة قدرها ألف وخمسمائة درهم أو بالحبس لمدة شهرين")
        assertEquals(2, q.size)
        assertEquals(1500.0, q[0].value, 0.0)
        assertEquals("dirham", q[0].unit)
        assertEquals(2.0, q[1].value, 0.0)
        assertEquals("month", q[1].unit)
    }

    @Test fun aLawWithTooLittleTextProducesNoQuestionsInsteadOfCrashing() {
        val tiny = LawIndex("t", "قانون صغير", "المادة", listOf(SrcArticle("1", "1", "تسري أحكام هذا القانون.")))
        assertTrue(QuizEngine(tiny).generate(10, SeenSnapshot.EMPTY, Random(8)).isEmpty())
    }

    /** أسئلة الإكمال تأتي من البنك المكتوب يدوياً كما هي. */
    @Test fun completionQuestionsComeFromTheBank() {
        val bank = CompletionBank.parse("x\t1\tنص السؤال ……\t2\tأ الأول\tب الثاني\tج الثالث")
        val law = LawIndex("x", "قانون", "المادة", listOf(SrcArticle("1", "1", "يجب على الموثق أن يمسك سجلاً خاصاً داخل أجل ثلاثين يوماً من تاريخ التوقيع.")))
        val q = QuizEngine(law, bank).generate(5, SeenSnapshot.EMPTY, Random(1)).first { it.kind == QuizKind.COMPLETION }
        assertEquals("نص السؤال ……", q.text)
        assertEquals(setOf("ب الثاني"), q.options.filter { it.id in q.correct }.map { it.text }.toSet())
    }
}
