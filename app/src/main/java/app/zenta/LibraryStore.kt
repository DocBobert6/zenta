package app.zenta

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The local library store: pins, collection, hearts, history and
 * play counts in SharedPreferences. The existing store is kept
 * deliberately: this data is small and local-only, and Room with
 * exported schemas and migration tests arrives with library sync
 * in the account phase, when the data earns it.
 */
object Library {
    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext
            .getSharedPreferences("zenta-library", Context.MODE_PRIVATE)
        prefs = store
        _state.value = LibraryState(
            pins = LibraryLogic.decodeItems(store.getString("pins", null)),
            collection = LibraryLogic.decodeItems(
                store.getString("collection", null),
            ),
            hearts = LibraryLogic.decodeHearts(store.getString("hearts", null)),
            history = LibraryLogic.decodeHistory(store.getString("history", null)),
            totalPlays = store.getInt("total-plays", 0),
            artistPlays = LibraryLogic.decodeCounts(
                store.getString("artist-plays", null),
            ),
        )
    }

    private fun persist() {
        val store = prefs ?: return
        val current = _state.value
        store.edit()
            .putString("pins", LibraryLogic.encodeItems(current.pins))
            .putString("collection", LibraryLogic.encodeItems(current.collection))
            .putString("hearts", LibraryLogic.encodeHearts(current.hearts))
            .putString("history", LibraryLogic.encodeHistory(current.history))
            .putInt("total-plays", current.totalPlays)
            .putString("artist-plays", LibraryLogic.encodeCounts(current.artistPlays))
            .apply()
    }

    fun togglePin(item: CatalogItem) {
        _state.update { LibraryLogic.togglePin(it, item, System.currentTimeMillis()) }
        persist()
    }

    fun toggleCollected(item: CatalogItem) {
        _state.update {
            LibraryLogic.toggleCollected(it, item, System.currentTimeMillis())
        }
        persist()
    }

    fun cycleHeart(song: CatalogItem) {
        _state.update { LibraryLogic.cycleHeart(it, song, System.currentTimeMillis()) }
        persist()
        // Queue the vote for account writeback. Build 5 never sends
        // it; Build 6 executes the queue. Signed-out votes are
        // claimed by the first account that signs in.
        val next = _state.value.hearts[song.id]
            ?: app.zenta.HeartState.Neutral
        app.zenta.account.AccountSync.queueVote(song.id, next)
    }

    fun heartFor(videoId: String?): HeartState =
        videoId?.let { _state.value.hearts[it] } ?: HeartState.Neutral

    fun recordPlay(song: CatalogItem) {
        if (song.id.isBlank()) return
        _state.update { LibraryLogic.recordPlay(it, song, System.currentTimeMillis()) }
        persist()
    }
}
