package ma.juris.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler

private const val CONTACT_EMAIL = "Hamzabahaida20@gmail.com"

@Composable
fun LegalNotice() {
    val uri = LocalUriHandler.current
    val style = MaterialTheme.typography.bodySmall
    Text("تنبيه: هذا تطبيق تعليمي مستقل، ولا يمثل أي جهة حكومية ولا يتبع لها. الأسئلة مولّدة آلياً وقد تحتوي أخطاء، ولا تُعد استشارة قانونية. المرجع هو النص المنشور في الجريدة الرسمية.", style = style)
    Text("مصادر النصوص الرسمية:", style = style)
    listOf("https://www.sgg.gov.ma", "https://adala.justice.gov.ma").forEach {
        TextButton(onClick = { uri.openUri(it) }) { Text(it) }
    }
    Text("الخصوصية: لا يجمع التطبيق أي بيانات ولا يرسلها. يبقى سجل الأسئلة والنتائج على جهازك، وقد يشمله النسخ الاحتياطي لأندرويد. لا يُشارك السؤال المبلَّغ عنه إلا عبر التطبيق الذي تختاره. للتواصل: $CONTACT_EMAIL", style = style)
}
