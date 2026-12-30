@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ma.juris.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import ma.juris.data.LawEntity
import ma.juris.data.SettingsStore
import ma.juris.quiz.QuizQuestion

fun reportQuestion(ctx: Context, q: QuizQuestion, law: String) {
    val text = "بلاغ عن سؤال\n$law — المواد: ${q.sources.joinToString("، ")}\n\n${q.text}\n" +
        q.options.mapIndexed { i, o -> "${i + 1}. ${o.text}" + if (o.id in q.correct) " ✓" else "" }.joinToString("\n") +
        "\n\nملاحظتي: "
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, "الإبلاغ عن السؤال"))
}

@Composable
fun QuestionGrid(vm: QuizViewModel, close: () -> Unit) {
    val blank = vm.questions.indices.count { vm.picked[it].isNullOrEmpty() }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("المتروكة: $blank") },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.heightIn(max = 360.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(vm.questions.size) { i ->
                    val onClick = { vm.index = i; close() }
                    val pad = PaddingValues(0.dp)
                    if (vm.picked[i].isNullOrEmpty()) OutlinedButton(onClick, contentPadding = pad) { Text("${i + 1}") }
                    else Button(onClick, contentPadding = pad) { Text("${i + 1}") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { close(); vm.finish() }) { Text("إنهاء الاختبار") } },
        dismissButton = { TextButton(onClick = close) { Text("متابعة") } },
    )
}

@Composable
private fun NumberField(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(digitsOnly(it).take(4)) }, label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)

@Composable
fun QuizStyleOptions(nav: NavHostController, laws: List<LawEntity>, settings: SettingsStore.Settings) {
    val app = rememberApp()
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    var minutes by remember(settings.examMinutes) { mutableStateOf(settings.examMinutes.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("عادي", "تدريب", "امتحان").forEachIndexed { i, name ->
                FilterChip(settings.quizStyle == i, { scope.launch { app.settings.setQuizStyle(i) } }, { Text(name) })
            }
        }
        if (settings.quizStyle == 2) NumberField(minutes, "مدة الامتحان بالدقائق") { v ->
            minutes = v
            v.toIntOrNull()?.takeIf { it > 0 }?.let { scope.launch { app.settings.setExamMinutes(it) } }
        }
        OutlinedButton(onClick = { dialog = true }, Modifier.fillMaxWidth()) { Text("اختبار على نطاق مواد") }
    }
    if (dialog) {
        var law by remember { mutableStateOf<LawEntity?>(null) }
        var from by remember { mutableStateOf("") }
        var to by remember { mutableStateOf("") }
        val a = from.toIntOrNull()
        val b = to.toIntOrNull()
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text("اختر القانون والنطاق") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    NumberField(from, "من المادة") { from = it }
                    NumberField(to, "إلى المادة") { to = it }
                    laws.forEach { l -> TextButton(onClick = { law = l }) { Text((if (law?.id == l.id) "✓ " else "") + l.title) } }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = law != null && a != null && b != null && a <= b,
                    onClick = { dialog = false; nav.navigate("quiz/${law!!.id}~$a~$b") },
                ) { Text("ابدأ") }
            },
        )
    }
}
