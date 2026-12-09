package ma.juris.quiz

/** مادة قانونية كما تصل إلى المولّد من ملف JSON الخاص بالقانون (عبر قاعدة البيانات المستوردة منه). */
class SrcArticle(val number: String, val key: String, val text: String)

class QuizOption(val id: String, val text: String)

/** أنواع الأسئلة التي يولّدها المحرك؛ الحرف رمز قصير يُحفظ في سجل الأسئلة السابقة. */
enum class QuizKind(val code: String) {
    /** عبارات من مادة واحدة: أيها يتفق مع نصها (أو لا يتفق). */
    STATEMENTS("S"),
    /** عبارات من مواد مختلفة في القانون نفسه. */
    STATEMENTS_LAW("L"),
    /** إكمال عبارة بمقدار (أجل، مبلغ، نسبة…). */
    CLOZE_QUANTITY("Q"),
    /** أي المقادير التالية وردت في المادة؟ */
    QUANTITIES_IN_ARTICLE("M"),
    /** أي مادة تنص على هذه العبارة؟ */
    WHICH_ARTICLE("A"),
    /** أي العناصر وردت في قائمة المادة؟ */
    LIST_MEMBERSHIP("I"),
    /** إكمال إحالة إلى مادة أخرى. */
    ARTICLE_REFERENCE("R"),
    /** تعريف مصطلح قانوني. */
    DEFINITION("D"),
}

/**
 * سؤال اختيار من متعدد. [correct] قد تحوي خياراً أو أكثر، وقد تكون فارغة (كل الخيارات خاطئة)
 * وقد تضم كل الخيارات. ترتيب [options] نهائي (خُلط داخل المحرك)، و[explanation] يشير إلى الخيارات بأرقام عرضها.
 * [sources] مفاتيح المواد المصدر في القانون نفسه، و[fingerprint] بصمة السؤال لمنع تكراره.
 */
class QuizQuestion(
    val id: String,
    val lawId: String,
    val text: String,
    val options: List<QuizOption>,
    val correct: Set<String>,
    val explanation: String,
    val sources: List<String>,
    val kind: QuizKind,
    val fingerprint: String,
)

/** ما سبق أن عُرض للمستخدم في قانون ما (يُقرأ من قاعدة بيانات المستخدم قبل كل توليد). */
class SeenSnapshot(
    val fingerprints: Set<String> = emptySet(),
    /** مفتاح المادة ← عدد المرات التي ظهرت فيها ضمن سؤال. */
    val articleShown: Map<String, Int> = emptyMap(),
    /** مفتاح المادة ← رموز أنواع الأسئلة التي سبق طرحها عنها. */
    val articleKinds: Map<String, Set<String>> = emptyMap(),
    /** مفتاح المادة ← عدد مرات الخطأ في أسئلتها. */
    val articleWrong: Map<String, Int> = emptyMap(),
) {
    companion object { val EMPTY = SeenSnapshot() }
}
