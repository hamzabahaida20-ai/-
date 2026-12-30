package ma.juris.quiz

/** مادة قانونية كما تصل إلى المولّد من ملف JSON الخاص بالقانون (عبر قاعدة البيانات المستوردة منه). */
class SrcArticle(val number: String, val key: String, val text: String)

class QuizOption(val id: String, val text: String)

/**
 * نص الخيار الرابع الثابت في كل سؤال. يصح وحده حين لا تصح أيٌّ من العبارات الثلاث الأولى،
 * ولا يجتمع مع خيار آخر في الإجابة الصحيحة.
 */
const val NONE_OPTION_TEXT = "لا شيء مما سبق"

/** أنواع الأسئلة التي يولّدها المحرك؛ الحرف رمز قصير يُحفظ في سجل الأسئلة السابقة. */
enum class QuizKind(val code: String) {
    /** إكمال عبارة من نص المادة نفسها: السؤال جزء من جملة، والجواب الجزء التالي منها. */
    COMPLETION("C"),
    /** إكمال عبارة بمقدار (أجل، مبلغ، نسبة…). */
    CLOZE_QUANTITY("Q"),
    /** أي العناصر وردت في قائمة المادة؟ */
    LIST_MEMBERSHIP("I"),
    /** تعريف مصطلح قانوني. */
    DEFINITION("D"),
}

/**
 * سؤال من أربعة خيارات: ثلاث عبارات مرقمة 1–3 تُخلط، ثم [NONE_OPTION_TEXT] دائماً في الموضع الرابع.
 * [correct] تحوي إجابة واحدة إلى ثلاث من العبارات الثلاث، أو الخيار الرابع وحده إن لم تصح أيٌّ منها.
 * ترتيب [options] نهائي، و[explanation] يشير إلى الخيارات بأرقام عرضها.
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
    /** المرجع الذي يعرض فوق السؤال، مثل: «المادة 308 · قانون المسطرة المدنية». */
    val reference: String = "",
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
