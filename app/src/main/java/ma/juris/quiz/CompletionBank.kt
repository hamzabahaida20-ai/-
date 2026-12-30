package ma.juris.quiz

/** سؤال إكمال مكتوب يدوياً: ثلاثة خيارات، و[correct] أرقام الصحيح منها (1..3). */
class BankItem(val lawId: String, val article: String, val stem: String, val correct: Set<Int>, val options: List<String>)

object CompletionBank {
    /** يقرأ ملف completion.tsv، ويتجاهل أسطر التعليق والأسطر غير المكتملة. */
    fun parse(text: String): List<BankItem> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { line ->
            val f = line.split('\t').map { it.trim() }
            if (f.size != 7) return@mapNotNull null
            val correct = f[3].split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..3 }.toSet()
            BankItem(f[0], f[1], f[2], correct, f.subList(4, 7))
        }.toList()
}
