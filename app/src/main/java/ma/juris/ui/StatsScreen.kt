package ma.juris.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import ma.juris.data.QuizResultEntity

private fun QuizResultEntity.percent() = if (total > 0) correct * 100 / total else 0

@Composable
fun StatsScreen(nav: NavHostController) {
    val app = rememberApp()
    val results by app.repo.results.collectAsState(initial = emptyList())
    val cs = MaterialTheme.colorScheme
    val groups = results.groupBy { it.lawId }.values.toList()
    Column(Modifier.fillMaxSize()) {
        AppTopBar("الإحصائيات", onBack = { nav.popBackStack() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val all = results.sumOf { it.total }
                Text(
                    if (all == 0) "لا توجد نتائج بعد. أنهِ اختباراً لتظهر هنا."
                    else "الاختبارات: ${results.size} • نسبة الإجابات الصحيحة: ${results.sumOf { it.correct } * 100 / all}%",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(groups) { list ->
                val all = list.sumOf { it.total }.coerceAtLeast(1)
                FlatCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(list.first().lawTitle, fontWeight = FontWeight.Bold)
                        Text("المحاولات: ${list.size} • المعدل: ${list.sumOf { it.correct } * 100 / all}% • الأفضل: ${list.maxOf { it.percent() }}% • الأخيرة: ${list.first().percent()}%",
                            style = MaterialTheme.typography.bodyMedium)
                        // آخر 10 محاولات، من الأقدم إلى الأحدث
                        Row(Modifier.height(64.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                            list.take(10).reversed().forEach { r ->
                                Box(Modifier.width(18.dp).height((4 + r.percent() * 60 / 100).dp).background(cs.primary))
                            }
                        }
                    }
                }
            }
        }
    }
}
