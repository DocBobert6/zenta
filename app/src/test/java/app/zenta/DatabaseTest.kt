package app.zenta

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.zenta.account.PendingVoteEntity
import app.zenta.account.SyncMetaEntity
import app.zenta.account.SyncSections
import app.zenta.account.ZentaDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Room schema v1 gate: the database builds from the first schema,
 * section replacement and the pending-vote queue round-trip, and
 * the migration list is empty because v1 is the first schema.
 * Exported schemas live in app/schemas and are committed; later
 * versions add a migration here and a test that walks it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseTest {

    @Test
    fun schemaV1RoundTrips() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder<ZentaDatabase>(context)
            .setDriver(AndroidSQLiteDriver())
            .build()
        val dao = db.dao()
        val song = CatalogItem(
            kind = ItemKind.Song,
            id = "abc",
            title = "song abc",
            artistName = "days n daze",
        )
        dao.replaceSection(SyncSections.HEARTS, listOf(song))
        val items = dao.items(SyncSections.HEARTS)
        assertEquals(1, items.size)
        assertEquals("abc", items.first().toCatalogItem().id)
        dao.replaceSection(SyncSections.HEARTS, emptyList())
        assertTrue(dao.items(SyncSections.HEARTS).isEmpty())

        dao.putVote(
            PendingVoteEntity.of(
                PendingVote("abc", HeartState.Love, null, 1L),
            ),
        )
        dao.claimGuestVotes("me@example.com")
        val votes = dao.pendingVotes()
        assertEquals(1, votes.size)
        assertEquals("me@example.com", votes.first().accountKey)
        dao.deleteVote("abc")
        assertTrue(dao.pendingVotes().isEmpty())

        dao.putMeta(SyncMetaEntity(lastSyncMs = 42L, accountKey = "me"))
        assertEquals(42L, dao.meta()?.lastSyncMs)
        assertTrue(ZentaDatabase.MIGRATIONS.isEmpty())
        db.close()
    }
}
