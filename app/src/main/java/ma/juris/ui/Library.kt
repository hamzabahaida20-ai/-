@file:OptIn(ExperimentalMaterial3Api::class)

package ma.juris.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import ma.juris.data.ArticleRef

/** «مكتبتي»: تصنيف واحد فقط هو «المفضلة». */
@Composable
fun LibraryScreen(nav: NavHostController) {
    val app = rememberApp()
    val scope = rememberCoroutineScope()
    val favs by app.repo.favorites.collectAsState(initial = emptyList())
    var refs by remember { mutableStateOf<List<ArticleRef>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    // تُحلَّل كل مادة مفضلة إلى قانونها الأصلي؛ وما لم يعد موجوداً في قاعدة البيانات لا يُعرض.
    LaunchedEffect(favs) {
        refs = favs.sortedByDescending { it.addedAt }.mapNotNull { app.repo.resolve(it.lawId, it.numberKey) }
        loaded = true
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHero("المفضلة", "موادك المحفوظة للرجوع إليها بسرعة", Icons.Filled.Favorite, iconSize = 56)
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Text("المفضلة", style = MaterialTheme.typography.titleMedium)
            Text(
                "${refs.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        if (loaded && refs.isEmpty()) {
            EmptyState(
                "لا توجد مواد في المفضلة بعد. افتح أي مادة واضغط «المفضلة» لتجدها هنا.",
                icon = Icons.Filled.FavoriteBorder,
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(refs, key = { it.lawId + "|" + it.key }) { r ->
                    FlatCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("reader/${r.lawId}/${r.ordinal}") }) {
                        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArticleBadge(articleTitle(r.label, r.number))
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { scope.launch { app.repo.toggleFavorite(r.lawId, r.key) } }) {
                                    Icon(Icons.Filled.Favorite, contentDescription = "إزالة من المفضلة", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            Text(r.lawTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                r.preview,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp, end = 8.dp),
                            )
                            TextButton(onClick = { nav.navigate("law/${r.lawId}") }) {
                                Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("فتح القانون")
                            }
                        }
                    }
                }
            }
        }
    }
}
