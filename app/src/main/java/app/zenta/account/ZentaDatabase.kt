package app.zenta.account

import android.content.Context
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.zenta.CatalogItem
import app.zenta.HeartState
import app.zenta.ItemKind
import app.zenta.PendingVote

// Room cache for the synced library (Build 5). Schema version 1,
// exported to app/schemas and committed; every later change is a
// new version plus a migration, never a regenerated schema
// (Metrolist lesson). The cookie never enters this database.

@Entity(tableName = "synced_item", primaryKeys = ["section", "kind", "itemId"])
data class SyncedItemEntity(
    val section: String,
    val kind: String,
    val itemId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int?,
    val artistId: String?,
    val albumId: String?,
    val albumTitle: String,
    val artistName: String,
    val year: String,
    val position: Int,
) {
    fun toCatalogItem(): CatalogItem = CatalogItem(
        kind = runCatching { ItemKind.valueOf(kind) }.getOrDefault(ItemKind.Song),
        id = itemId,
        title = title,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        artistId = artistId,
        albumId = albumId,
        albumTitle = albumTitle,
        artistName = artistName,
        year = year,
    )

    companion object {
        fun of(section: String, item: CatalogItem, position: Int): SyncedItemEntity =
            SyncedItemEntity(
                section = section,
                kind = item.kind.name,
                itemId = item.id,
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
                durationSeconds = item.durationSeconds,
                artistId = item.artistId,
                albumId = item.albumId,
                albumTitle = item.albumTitle,
                artistName = item.artistName,
                year = item.year,
                position = position,
            )
    }
}

@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val id: Int = 1,
    val lastSyncMs: Long = 0L,
    val accountKey: String? = null,
)

@Entity(tableName = "pending_vote")
data class PendingVoteEntity(
    @PrimaryKey val videoId: String,
    val state: String,
    val accountKey: String?,
    val queuedAtMs: Long,
) {
    fun toPendingVote(): PendingVote = PendingVote(
        videoId = videoId,
        state = runCatching { HeartState.valueOf(state) }
            .getOrDefault(HeartState.Neutral),
        accountKey = accountKey,
        queuedAtMs = queuedAtMs,
    )

    companion object {
        fun of(vote: PendingVote): PendingVoteEntity = PendingVoteEntity(
            videoId = vote.videoId,
            state = vote.state.name,
            accountKey = vote.accountKey,
            queuedAtMs = vote.queuedAtMs,
        )
    }
}

@Dao
interface ZentaDao {
    @Query("SELECT * FROM synced_item WHERE section = :section ORDER BY position ASC")
    suspend fun items(section: String): List<SyncedItemEntity>

    @Query("DELETE FROM synced_item WHERE section = :section")
    suspend fun clearSection(section: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<SyncedItemEntity>)

    @Query("DELETE FROM synced_item")
    suspend fun clearAllItems()

    @Query("SELECT * FROM sync_meta WHERE id = 1")
    suspend fun meta(): SyncMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(meta: SyncMetaEntity)

    @Query("SELECT * FROM pending_vote ORDER BY queuedAtMs ASC")
    suspend fun pendingVotes(): List<PendingVoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putVote(vote: PendingVoteEntity)

    @Query("DELETE FROM pending_vote WHERE videoId = :videoId")
    suspend fun deleteVote(videoId: String)

    @Query("UPDATE pending_vote SET accountKey = :accountKey WHERE accountKey IS NULL")
    suspend fun claimGuestVotes(accountKey: String)

    /**
     * Replace one section snapshot atomically. Callers only invoke
     * this with a complete fetch (the complete-response rule lives
     * in SyncLogic and is tested there).
     */
    @Transaction
    suspend fun replaceSection(section: String, items: List<CatalogItem>) {
        clearSection(section)
        insertItems(items.mapIndexed { index, item ->
            SyncedItemEntity.of(section, item, index)
        })
    }
}

@Database(
    entities = [
        SyncedItemEntity::class,
        SyncMetaEntity::class,
        PendingVoteEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ZentaDatabase : RoomDatabase() {
    abstract fun dao(): ZentaDao

    companion object {
        /** Migrations, oldest first. Version 1 is the first schema. */
        val MIGRATIONS: List<androidx.room3.migration.Migration> = emptyList()

        fun create(context: Context): ZentaDatabase =
            Room.databaseBuilder<ZentaDatabase>(
                context.applicationContext,
                "zenta-library.db",
            ).setDriver(AndroidSQLiteDriver())
                .addMigrations(*MIGRATIONS.toTypedArray())
                .build()
    }
}

/** Synced library sections, one per library browse surface. */
object SyncSections {
    const val HEARTS = "hearts"
    const val ARTISTS = "artists"
    const val ALBUMS = "albums"
    const val PLAYLISTS = "playlists"
    const val SONGS = "songs"
    val ALL = listOf(HEARTS, ARTISTS, ALBUMS, PLAYLISTS, SONGS)
}
