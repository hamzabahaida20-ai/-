package ma.juris.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * بيانات المستخدم (user.db): سجل الأسئلة المعروضة ونتائج الاختبارات.
 */

@Entity(tableName = "quiz_results")
data class QuizResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lawId: String,
    val lawTitle: String,
    val mode: String,
    val total: Int,
    val correct: Int,
    val createdAt: Long,
    val wrongRefs: String,
)

@Dao
interface ResultDao {
    @Insert
    suspend fun insert(r: QuizResultEntity)

    @Query("SELECT * FROM quiz_results ORDER BY createdAt DESC")
    fun observe(): Flow<List<QuizResultEntity>>
}

/**
 * سجل الأسئلة التي عُرضت للمستخدم (بصمة السؤال لا نصّه). يتيح تجنّب التكرار، وترجيح المواد الأقل ظهوراً
 * أو التي أخطأ فيها المستخدم، وتنويع صيغ الأسئلة عن المادة الواحدة.
 */
@Entity(tableName = "quiz_seen", primaryKeys = ["lawId", "fp"], indices = [Index("lawId")])
data class QuizSeenEntity(
    val lawId: String,
    val fp: String,
    /** رمز نوع السؤال (S، L، Q…). */
    val kind: String,
    /** مفاتيح المواد المصدر، مفصولة بفاصلة منقوطة. */
    val sources: String,
    val firstShownAt: Long,
    val lastShownAt: Long,
    val timesShown: Int,
    /** 0 لم يُجب بعد، 1 صحيح، 2 خاطئ. */
    val lastOutcome: Int,
    val wrongCount: Int,
)

@Dao
interface QuizSeenDao {
    @Query("SELECT * FROM quiz_seen WHERE lawId = :lawId")
    suspend fun forLaw(lawId: String): List<QuizSeenEntity>

    @Query("SELECT * FROM quiz_seen WHERE lawId = :lawId AND fp = :fp")
    suspend fun get(lawId: String, fp: String): QuizSeenEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(e: QuizSeenEntity)

    @Query("SELECT COUNT(*) FROM quiz_seen WHERE lawId = :lawId")
    suspend fun count(lawId: String): Int

    @Query("SELECT COUNT(*) FROM quiz_seen")
    fun observeTotal(): Flow<Int>

    @Query("DELETE FROM quiz_seen")
    suspend fun clearAll()

    /** يحذف أقدم [n] سجلاً في القانون حتى لا يتضخّم السجل بلا حدّ. */
    @Query("DELETE FROM quiz_seen WHERE lawId = :lawId AND fp IN (SELECT fp FROM quiz_seen WHERE lawId = :lawId ORDER BY lastShownAt ASC LIMIT :n)")
    suspend fun pruneOldest(lawId: String, n: Int)
}

/**
 * قاعدة بيانات المستخدم. **لا تُستخدم فيها fallbackToDestructiveMigration**: بياناتها لا تُعاد بناؤها،
 * لذلك أي تغيير في الكيانات أو الجداول يجب أن يرفع [version] ويضيف هجرة صريحة (Migration) إلى JurisApp.
 * بدون هجرة يتعطل التطبيق عند الفتح لدى المستخدمين الحاليين.
 *
 * عند كل تغيير:
 * 1) ارفع version بمقدار 1.
 * 2) أضف Migration(من, إلى) في الكومبانيون وأدرجها في addMigrations داخل JurisApp.
 * 3) أضف اختباراً للهجرة، أو على الأقل تحقق من ملف الـschema الناتج.
 */
@Database(
    entities = [QuizResultEntity::class, QuizSeenEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun results(): ResultDao
    abstract fun quizSeen(): QuizSeenDao

    companion object {
        /** الإصدار 2: إضافة جدول سجل الأسئلة. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `quiz_seen` (`lawId` TEXT NOT NULL, `fp` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`sources` TEXT NOT NULL, `firstShownAt` INTEGER NOT NULL, `lastShownAt` INTEGER NOT NULL, " +
                        "`timesShown` INTEGER NOT NULL, `lastOutcome` INTEGER NOT NULL, `wrongCount` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`lawId`, `fp`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_quiz_seen_lawId` ON `quiz_seen` (`lawId`)")
            }
        }

        /** الإصدار 3: حذف جداول المفضلة والمراجعة (الميزات أُزيلت). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `favorites`")
                db.execSQL("DROP TABLE IF EXISTS `review_items`")
            }
        }
    }
}
