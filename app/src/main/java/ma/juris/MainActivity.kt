package ma.juris

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import ma.juris.data.SettingsStore
import ma.juris.ui.AppRoot
import ma.juris.ui.theme.JurisTheme

class MainActivity : ComponentActivity() {
    private val juris: JurisApp get() = application as JurisApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // الترويسة داكنة دائماً، لذا تبقى أيقونات شريط الحالة فاتحة في الوضعين.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            // null = الإعدادات لم تُقرأ بعد: لا نعرض المحتوى قبل معرفة المظهر المختار (تجنّب وميض الألوان).
            val loaded by juris.settings.flow.collectAsState(initial = null)
            val s: SettingsStore.Settings? = loaded
            JurisTheme(themeMode = s?.themeMode ?: 0, accent = s?.accent ?: 1, appFont = s?.appFont ?: 0) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        if (s != null) AppRoot()
                    }
                }
            }
        }
    }
}
