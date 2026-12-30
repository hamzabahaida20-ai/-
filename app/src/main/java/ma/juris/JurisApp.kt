package ma.juris

import ma.juris.quiz.CompletionBank
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ma.juris.data.BundledLaws
import ma.juris.data.LegalDatabase
import ma.juris.data.PackImporter
import ma.juris.data.Repository
import ma.juris.data.SettingsStore
import ma.juris.data.UserDatabase

/**
 * تطبيق «الاختبارات القانونية»: يستورد القوانين المضمّنة (assets/laws) عند أول تشغيل إلى قاعدة محلية،
 * ومنها تُصاغ الأسئلة. يعمل دون إنترنت.
 */
class JurisApp : Application() {
    lateinit var legalDb: LegalDatabase
    lateinit var userDb: UserDatabase
    lateinit var settings: SettingsStore
    lateinit var repo: Repository
    lateinit var sessions: ma.juris.data.SessionStore
    lateinit var importer: PackImporter
    /** true أثناء استيراد القوانين المضمّنة عند أول تشغيل */
    var preparing by mutableStateOf(true)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // القاعدة القانونية قابلة لإعادة البناء من الحزم، أما قاعدة المستخدم (سجل الأسئلة) فلا تُمسح أبداً.
        legalDb = Room.databaseBuilder(this, LegalDatabase::class.java, "legal.db")
            .fallbackToDestructiveMigration()
            .build()
        userDb = Room.databaseBuilder(this, UserDatabase::class.java, "user.db")
            .addMigrations(UserDatabase.MIGRATION_1_2, UserDatabase.MIGRATION_2_3)
            .build()
        settings = SettingsStore(this)
        val bank = lazy { CompletionBank.parse(assets.open("completion.tsv").bufferedReader(Charsets.UTF_8).use { it.readText() }) }
        repo = Repository(legalDb, userDb, settings, bank)
        importer = PackImporter(legalDb)
        sessions = ma.juris.data.SessionStore(this, appScope)

        appScope.launch { bank.value }   // تحميل مسبق في الخلفية

        appScope.launch {
            repo.ensureSeed()
            repo.purgeSamples()
            try {
                val build = packageManager.getPackageInfo(packageName, 0).versionCode.toString()
                val changed = BundledLaws(this@JurisApp, importer, legalDb, settings, { repo.clearLaw(it) }, build).run()
                // إعادة حساب عدد المواد تلزم فقط بعد استيراد أو تغيّر في قواعد العد (وليس في كل تشغيل)
                if (changed) repo.recountLaws()
            } finally {
                preparing = false
            }
        }
    }
}
