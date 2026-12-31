package app.zenta.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.zenta.CatalogItem
import app.zenta.HeartState
import app.zenta.Library
import app.zenta.LibraryFetch
import app.zenta.PendingVote
import app.zenta.PendingVotes
import app.zenta.SectionSyncOutcome
import app.zenta.SyncFailure
import app.zenta.SyncFailureClass
import app.zenta.SyncLogic
import app.zenta.playback.PlaybackEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AccountState(
    val signedIn: Boolean = false,
    val name: String = "",
    val email: String? = null,
    val avatarUrl: String? = null,
    val syncing: Boolean = false,
    val syncFailed: Boolean = false,
    /** Per-section sync report; failure classes only, no credentials. */
    val syncDetail: String? = null,
    val lastSyncMs: Long = 0L,
    val hearts: List<CatalogItem> = emptyList(),
    val artists: List<CatalogItem> = emptyList(),
    val albums: List<CatalogItem> = emptyList(),
    val playlists: List<CatalogItem> = emptyList(),
    val songs: List<CatalogItem> = emptyList(),
    val pendingVotes: Int = 0,
) {
    val accountKey: String? get() = email?.lowercase() ?: name.ifBlank { null }
    val lovedIds: Set<String> get() = hearts.map { it.id }.toSet()
}

/**
 * Account session and library sync (Build 5, read-only).
 *
 * The session cookie bundle (cookie, visitor data, data-sync id)
 * is encrypted at rest with AES-GCM under an AndroidKeyStore key
 * that never leaves the keystore; only ciphertext sits in
 * SharedPreferences. The cookie is attached to InnerTube requests
 * by InnerTubeX itself once set on its session, and only for
 * login-supported clients. It is never logged, never shown in
 * diagnostics, and sign-out wipes the ciphertext, the keystore
 * entry stays but encrypts nothing, the WebView cookie jar is
 * cleared, and the synced snapshot is deleted. Local pins, adds,
 * hearts, history and the pending-vote queue survive sign-out.
 *
 * Writeback boundary: hearts made here queue as pending votes in
 * Room and are ready to send, but nothing is written to the
 * account in this build. Build 6 executes the queue.
 */
object AccountSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state.asStateFlow()

    private var appContext: Context? = null
    private var database: ZentaDatabase? = null

    private const val PREFS = "zenta-account"
    private const val KEY_BUNDLE = "session-bundle"
    private const val KEY_NAME = "account-name"
    private const val KEY_EMAIL = "account-email"
    private const val KEY_AVATAR = "account-avatar"
    private const val KEY_ALIAS = "zenta-session-key"

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        database = ZentaDatabase.create(context)
        val prefs = prefs()
        val bundle = readBundle()
        _state.value = AccountState(
            signedIn = bundle != null,
            name = prefs.getString(KEY_NAME, "") ?: "",
            email = prefs.getString(KEY_EMAIL, null),
            avatarUrl = prefs.getString(KEY_AVATAR, null),
        )
        if (bundle != null) {
            PlaybackEngine.catalogRepository().setSession(
                cookie = bundle.optString("cookie").ifBlank { null },
                visitorData = bundle.optString("visitor").ifBlank { null },
                dataSyncId = bundle.optString("dataSync").ifBlank { null },
            )
        }
        scope.launch { loadSnapshot() }
    }

    private fun prefs() = appContext!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private suspend fun loadSnapshot() {
        val dao = database?.dao() ?: return
        withContext(Dispatchers.IO) {
            val meta = dao.meta()
            val signedIn = _state.value.signedIn
            val hearts = if (signedIn) dao.items(SyncSections.HEARTS) else emptyList()
            val artists = if (signedIn) dao.items(SyncSections.ARTISTS) else emptyList()
            val albums = if (signedIn) dao.items(SyncSections.ALBUMS) else emptyList()
            val playlists = if (signedIn) dao.items(SyncSections.PLAYLISTS) else emptyList()
            val songs = if (signedIn) dao.items(SyncSections.SONGS) else emptyList()
            val pending = dao.pendingVotes().size
            _state.update {
                it.copy(
                    lastSyncMs = meta?.lastSyncMs ?: 0L,
                    hearts = hearts.map { e -> e.toCatalogItem() },
                    artists = artists.map { e -> e.toCatalogItem() },
                    albums = albums.map { e -> e.toCatalogItem() },
                    playlists = playlists.map { e -> e.toCatalogItem() },
                    songs = songs.map { e -> e.toCatalogItem() },
                    pendingVotes = pending,
                )
            }
        }
    }

    /**
     * Adopt a session captured from the sign-in WebView. The cookie
     * goes straight into the encrypted bundle and the InnerTube
     * session; it is never logged or displayed.
     */
    fun adoptSession(cookie: String, visitorData: String?, dataSyncId: String?) {
        val bundle = JSONObject()
            .put("cookie", cookie)
            .put("visitor", visitorData ?: "")
            .put("dataSync", dataSyncId ?: "")
        prefs().edit().putString(KEY_BUNDLE, encrypt(bundle.toString())).apply()
        PlaybackEngine.catalogRepository()
            .setSession(cookie, visitorData, dataSyncId)
        _state.update { it.copy(signedIn = true, syncFailed = false) }
        scope.launch {
            refreshAccountInfo()
            syncNow()
        }
    }

    private suspend fun refreshAccountInfo() {
        val result = withContext(Dispatchers.IO) {
            runCatching { PlaybackEngine.catalogRepository().accountInfo() }
        }
        val info = result.getOrNull()
        if (info == null) {
            // Name the failure class instead of staying silent:
            // in alpha.7 the account menu failed the same way
            // sync did and nothing anywhere said so.
            val error = result.exceptionOrNull()
            val failure = when (error) {
                is app.zenta.playback.CatalogFailure -> SyncLogic.classifyFailure(
                    exceptionClassName = null,
                    httpCode = error.httpCode,
                )
                null -> SyncFailure(SyncFailureClass.EmptyResponse)
                else -> SyncLogic.classifyFailure(
                    exceptionClassName = error::class.simpleName,
                    httpCode = null,
                )
            }
            _state.update {
                it.copy(syncDetail = "account menu failed: ${failure.describe()}")
            }
            return
        }
        prefs().edit()
            .putString(KEY_NAME, info.name)
            .putString(KEY_EMAIL, info.email)
            .putString(KEY_AVATAR, info.avatarUrl)
            .apply()
        _state.update {
            it.copy(name = info.name, email = info.email, avatarUrl = info.avatarUrl)
        }
        // First sign-in: guest heart votes become this account's.
        val key = _state.value.accountKey ?: return
        withContext(Dispatchers.IO) { database?.dao()?.claimGuestVotes(key) }
    }

    /** Sign out: wipe cookie, identity and synced snapshot. Local stays. */
    fun signOut() {
        prefs().edit().clear().apply()
        PlaybackEngine.catalogRepository().setSession(null, null, null)
        runCatching {
            android.webkit.CookieManager.getInstance()
                .removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        }
        _state.value = AccountState(pendingVotes = _state.value.pendingVotes)
        scope.launch {
            withContext(Dispatchers.IO) {
                database?.dao()?.clearAllItems()
                database?.dao()?.putMeta(SyncMetaEntity())
            }
        }
    }

    /** Queue a heart vote for Build 6 writeback. Never sends here. */
    fun queueVote(videoId: String, state: HeartState) {
        val vote = PendingVote(
            videoId = videoId,
            state = state,
            accountKey = _state.value.accountKey,
            queuedAtMs = System.currentTimeMillis(),
        )
        scope.launch {
            withContext(Dispatchers.IO) {
                database?.dao()?.putVote(PendingVoteEntity.of(vote))
                val count = database?.dao()?.pendingVotes()?.size ?: 0
                _state.update { it.copy(pendingVotes = count) }
            }
        }
    }

    fun syncNow() {
        if (!_state.value.signedIn || _state.value.syncing) return
        _state.update { it.copy(syncing = true, syncFailed = false) }
        scope.launch {
            try {
                val ok = withContext(Dispatchers.IO) { runSync() }
                _state.update {
                    it.copy(syncing = false, syncFailed = !ok)
                }
            } finally {
                // Never leave the syncing flag stuck: a cancelled
                // sync must not block every later retry.
                if (_state.value.syncing) {
                    _state.update { it.copy(syncing = false) }
                }
            }
            loadSnapshot()
        }
    }

    private suspend fun runSync(): Boolean {
        val dao = database?.dao() ?: return false
        val repository = PlaybackEngine.catalogRepository()
        var allComplete = true
        val outcomes = mutableListOf<SectionSyncOutcome>()
        for ((section, browseId) in SyncLogic.librarySurfaces) {
            val fetch: LibraryFetch = try {
                repository.librarySection(browseId)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                LibraryFetch(
                    emptyList(),
                    complete = false,
                    failure = SyncLogic.classifyFailure(
                        exceptionClassName = error::class.simpleName,
                        httpCode = null,
                    ),
                )
            }
            if (fetch.complete) {
                // Complete-response-only replacement, per section.
                val previous = dao.items(section).map { it.toCatalogItem() }
                val replacement = SyncLogic.replaceSnapshot(previous, fetch)
                dao.replaceSection(section, replacement)
            } else {
                allComplete = false
            }
            outcomes += SectionSyncOutcome(
                section = section,
                itemCount = fetch.items.size,
                complete = fetch.complete,
                failure = fetch.failure,
            )
            // Partial success is reported as it lands, per section,
            // never as all-or-nothing silence.
            _state.update { it.copy(syncDetail = SyncLogic.syncReport(outcomes)) }
        }
        if (allComplete) {
            dao.putMeta(
                SyncMetaEntity(
                    lastSyncMs = System.currentTimeMillis(),
                    accountKey = _state.value.accountKey,
                ),
            )
            importLocalHearts(dao)
            pruneSatisfiedVotes(dao)
        }
        return allComplete
    }

    /** Local hearts the account does not have yet join the queue. */
    private suspend fun importLocalHearts(dao: ZentaDao) {
        val synced = dao.items(SyncSections.HEARTS).map { it.itemId }.toSet()
        val key = _state.value.accountKey
        Library.state.value.hearts.forEach { (videoId, heart) ->
            if (heart == HeartState.Love && videoId !in synced) {
                dao.putVote(
                    PendingVoteEntity.of(
                        PendingVote(videoId, heart, key, System.currentTimeMillis()),
                    ),
                )
            }
        }
    }

    private suspend fun pruneSatisfiedVotes(dao: ZentaDao) {
        val synced = dao.items(SyncSections.HEARTS).map { it.itemId }.toSet()
        val queue = dao.pendingVotes().map { it.toPendingVote() }
        val kept = PendingVotes.pruneSatisfied(queue, synced).map { it.videoId }.toSet()
        queue.filterNot { it.videoId in kept }
            .forEach { dao.deleteVote(it.videoId) }
    }

    // --- Keystore encryption ------------------------------------------

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore",
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + body, Base64.NO_WRAP)
    }

    private fun readBundle(): JSONObject? {
        val stored = prefs().getString(KEY_BUNDLE, null) ?: return null
        return runCatching {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, 12)
            val body = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(128, iv),
            )
            JSONObject(String(cipher.doFinal(body), Charsets.UTF_8))
        }.getOrNull()
    }
}
