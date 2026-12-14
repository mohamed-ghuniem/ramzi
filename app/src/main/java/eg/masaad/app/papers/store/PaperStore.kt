package eg.masaad.app.papers.store

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One filed paper.
 *
 * This is the module's table in the app's single Room database (`AppDb`). The
 * integrator registers it in the database and owns the migration; the module
 * keeps no database of its own. Only the photograph itself lives on disk, as a
 * file in the app's private storage, referenced by [imagePath].
 *
 * A value that was not certain is stored as null with its `*Uncertain` flag set,
 * so "I do not know" survives a restart instead of turning into a made-up date.
 */
@Entity(tableName = "papers")
data class PaperEntity(
    @PrimaryKey val id: String,
    /** [eg.masaad.app.papers.extract.PaperKind] name. */
    val kind: String,
    val title: String,
    /** Arabic folder name the paper was filed into. */
    val folder: String,
    /** The page as read, in reading order, line by line. */
    val bodyText: String,
    /** Normalised text the search matches against. */
    val searchText: String,
    /** File name in app-private storage. The bytes never go in the database. */
    val imagePath: String,
    val capturedAt: Long,
    /** ISO-8601 date (yyyy-MM-dd) or null when it was not certain. */
    val issuedOn: String?,
    val issuedUncertain: Boolean,
    val dueOn: String?,
    val dueUncertain: Boolean,
    /** Minor units, or null when no amount was certain. */
    val amountMinor: Long?,
    val amountUncertain: Boolean,
    val currency: String,
    val ocrConfidence: Float,
    /** True when something the module could not settle was saved without it. */
    val needsReview: Boolean,
    /** Space separated normalised words for search. */
    val tags: String,
)

@Dao
interface PaperDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(paper: PaperEntity)

    @Query("SELECT * FROM papers WHERE id = :id")
    suspend fun byId(id: String): PaperEntity?

    @Query("SELECT * FROM papers ORDER BY capturedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<PaperEntity>

    @Query("SELECT * FROM papers ORDER BY capturedAt DESC")
    suspend fun all(): List<PaperEntity>

    @Query(
        "SELECT * FROM papers WHERE dueOn = :day OR (dueOn IS NULL AND issuedOn = :day) " +
            "ORDER BY capturedAt DESC"
    )
    suspend fun forDay(day: String): List<PaperEntity>

    /** Coarse filter; the ranking itself happens in [eg.masaad.app.papers.search.PaperSearch]. */
    @Query("SELECT * FROM papers WHERE searchText LIKE '%' || :q || '%' ORDER BY capturedAt DESC LIMIT :limit")
    suspend fun searchLike(q: String, limit: Int): List<PaperEntity>

    @Query("SELECT COUNT(*) FROM papers")
    suspend fun count(): Int

    @Query("SELECT * FROM papers ORDER BY capturedAt DESC")
    fun observeAll(): Flow<List<PaperEntity>>

    @Delete
    suspend fun delete(paper: PaperEntity)
}
