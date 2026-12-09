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
 * بيانات المستخدم (user.db): المفضلة والمراجعة والملاحظات ونتائج الاختبارات.
 * ترتبط المواد بالمفتاح (lawId + numberKey) لا بمعرّف الصف، لذلك تبقى سليمة بعد تحديث القاعدة القانونية.
 */

@Entity(tableName = "favorites", primaryKeys = ["lawId", "numberKey"])
data class FavoriteEntity(
    val lawId: String,
    val numberKey: String,
    val addedAt: Long,
)

object ReviewStatus {
    const val NEW = "NEW"
    const val REVIEWED = "REVIEWED"
    const val NEEDS_MORE = "NEEDS_MORE"
}

@Entity(tableName = "review_items", primaryKeys = ["lawId", "numberKey"])
data class ReviewItemEntity(
    val lawId: String,
    val numberKey: String,
    val note: String = "",
    val status: String = ReviewStatus.NEW,
    val addedAt: Long = 0L,
    val reviewedAt: Long = 0L,
    val reviewCount: Int = 0,
    /** موعد الاختبار المؤجل؛ 0 = غير مجدول. */
    val quizDueAt: Long = 0L,
    val quizNotified: Boolean = false,
)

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
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT COUNT(*) FROM favorites WHERE lawId = :lawId AND numberKey = :key")
    fun observeCount(lawId: String, key: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM favorites WHERE lawId = :lawId AND numberKey = :key")
    suspend fun count(lawId: String, key: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(f: FavoriteEntity)

    @Query("DELETE FROM favorites")
    suspend fun clear()

    @Query("DELETE FROM favorites WHERE lawId = :lawId AND numberKey = :key")
    suspend fun delete(lawId: String, key: String)
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM review_items ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<ReviewItemEntity>>

    @Query("SELECT * FROM review_items")
    suspend fun getAll(): List<ReviewItemEntity>

    @Query("SELECT * FROM review_items WHERE lawId = :lawId AND numberKey = :key")
    fun observe(lawId: String, key: String): Flow<ReviewItemEntity?>

    @Query("SELECT * FROM review_items WHERE lawId = :lawId AND numberKey = :key")
    suspend fun get(lawId: String, key: String): ReviewItemEntity?

    @Query("SELECT * FROM review_items WHERE status = 'REVIEWED' AND quizDueAt > 0 AND quizDueAt <= :now")
    suspend fun getDue(now: Long): List<ReviewItemEntity>

    @Query("SELECT * FROM review_items WHERE status = 'REVIEWED' AND quizDueAt > 0 AND quizDueAt <= :now AND quizNotified = 0")
    suspend fun getDueUnnotified(now: Long): List<ReviewItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ReviewItemEntity)

    @Query("DELETE FROM review_items WHERE lawId = :lawId AND numberKey = :key")
    suspend fun delete(lawId: String, key: String)

    @Query("DELETE FROM review_items")
    suspend fun clear()

    @Query("UPDATE review_items SET quizDueAt = reviewedAt + :delayMs, quizNotified = 0 WHERE status = 'REVIEWED' AND reviewedAt > 0")
    suspend fun recomputeDue(delayMs: Long)
}

@Dao
interface ResultDao {
    @Query("SELECT * FROM quiz_results ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<QuizResultEntity>>

    @Insert
    suspend fun insert(r: QuizResultEntity)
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

    @Query("DELETE FROM quiz_seen WHERE lawId = :lawId")
    suspend fun clear(lawId: String)

    @Query("DELETE FROM quiz_seen")
    suspend fun clearAll()

    /** يحذف أقدم [n] سجلاً في القانون حتى لا يتضخّم السجل بلا حدّ. */
    @Query("DELETE FROM quiz_seen WHERE lawId = :lawId AND fp IN (SELECT fp FROM quiz_seen WHERE lawId = :lawId ORDER BY lastShownAt ASC LIMIT :n)")
    suspend fun pruneOldest(lawId: String, n: Int)
}

@Database(
    entities = [FavoriteEntity::class, ReviewItemEntity::class, QuizResultEntity::class, QuizSeenEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun favorites(): FavoriteDao
    abstract fun reviews(): ReviewDao
    abstract fun results(): ResultDao
    abstract fun quizSeen(): QuizSeenDao

    companion object {
        /** الإصدار 2: إضافة جدول سجل الأسئلة. لا تُمسّ بيانات المستخدم الأخرى. */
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
    }
}
