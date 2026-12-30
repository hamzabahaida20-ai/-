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
import kotlinx.coroutines.flow.Flow

/** قاعدة البيانات القانونية (legal.db): منفصلة تماماً عن بيانات المستخدم، ويمكن إعادة بنائها من الحزم. */

@Entity(tableName = "laws")
data class LawEntity(
    @PrimaryKey val id: String,
    val title: String,
    val articleLabel: String,
    val sortOrder: Int,
    /** المصدر ومتى تحقّق منه المطوّر من النسخة (يعرضهما القارئ). */
    val source: String = "",
    val lastVerified: String = "",
    val version: String = "",
    val isSample: Boolean = false,
    val articleCount: Int = 0,
    /** بصمة محتوى القانون (العنوان والمواد ونصوصها)، تُحسب مرة واحدة عند الاستيراد، ومفتاح ذاكرة محرك الأسئلة. */
    val contentHash: String = "",
)

@Entity(
    tableName = "articles",
    indices = [Index(value = ["lawId", "ordinal"]), Index(value = ["lawId", "numberKey"])],
)
data class ArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lawId: String,
    val ordinal: Int,
    val number: String,
    val numberKey: String,
    val text: String,
)

@Dao
interface LawDao {
    @Query("SELECT * FROM laws ORDER BY sortOrder, title")
    fun observeLaws(): Flow<List<LawEntity>>

    @Query("SELECT * FROM laws ORDER BY sortOrder, title")
    suspend fun getLaws(): List<LawEntity>

    @Query("SELECT * FROM laws WHERE id = :id")
    suspend fun getLaw(id: String): LawEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLawsIgnore(laws: List<LawEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLaw(law: LawEntity)

    @Query("DELETE FROM laws WHERE id = :id")
    suspend fun deleteLaw(id: String)

    @Query("UPDATE laws SET articleCount = :n WHERE id = :id")
    suspend fun setCount(id: String, n: Int)
}

@Dao
interface ArticleDao {
    @Query("SELECT * FROM articles WHERE lawId = :lawId ORDER BY ordinal")
    suspend fun getArticles(lawId: String): List<ArticleEntity>

    @Query("SELECT number FROM articles WHERE lawId = :lawId ORDER BY ordinal")
    suspend fun numbers(lawId: String): List<String>

    @Query("DELETE FROM articles WHERE lawId = :lawId")
    suspend fun deleteByLaw(lawId: String)

    @Insert
    suspend fun insertAll(list: List<ArticleEntity>)
}

@Database(
    entities = [LawEntity::class, ArticleEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class LegalDatabase : RoomDatabase() {
    abstract fun laws(): LawDao
    abstract fun articles(): ArticleDao
}
