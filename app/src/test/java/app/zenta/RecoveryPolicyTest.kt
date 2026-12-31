package app.zenta

import app.zenta.playback.FailureClass
import app.zenta.playback.RecoveryAction
import app.zenta.playback.RecoveryPolicy
import app.zenta.playback.upscaleThumbnail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Pure recovery-policy tests. No live YouTube calls in CI, ever.
class RecoveryPolicyTest {

    @Test
    fun rejectedStreamRenewsWithinBudget() {
        assertEquals(
            RecoveryAction.RenewStream,
            RecoveryPolicy.decide(FailureClass.StreamRejected, 0, 0, 0, true),
        )
        assertEquals(
            RecoveryAction.RenewStream,
            RecoveryPolicy.decide(
                FailureClass.StreamRejected,
                RecoveryPolicy.MAX_RENEWALS_PER_TRACK - 1,
                0,
                0,
                true,
            ),
        )
    }

    @Test
    fun exhaustedRenewalsAutoSkipThenStop() {
        assertEquals(
            RecoveryAction.AutoSkip,
            RecoveryPolicy.decide(
                FailureClass.NoStream,
                RecoveryPolicy.MAX_RENEWALS_PER_TRACK,
                0,
                0,
                true,
            ),
        )
        // Auto-skip is capped so a dead connection cannot run the queue.
        assertEquals(
            RecoveryAction.Terminal,
            RecoveryPolicy.decide(
                FailureClass.NoStream,
                RecoveryPolicy.MAX_RENEWALS_PER_TRACK,
                0,
                RecoveryPolicy.MAX_CONSECUTIVE_AUTO_SKIPS,
                true,
            ),
        )
        // No next track means terminal, never a wrap-around surprise.
        assertEquals(
            RecoveryAction.Terminal,
            RecoveryPolicy.decide(
                FailureClass.StreamRejected,
                RecoveryPolicy.MAX_RENEWALS_PER_TRACK,
                0,
                0,
                false,
            ),
        )
    }

    @Test
    fun networkRetriesSameStreamBeforeSkipping() {
        assertEquals(
            RecoveryAction.RetrySameStream,
            RecoveryPolicy.decide(FailureClass.Network, 0, 0, 0, true),
        )
        assertEquals(
            RecoveryAction.AutoSkip,
            RecoveryPolicy.decide(
                FailureClass.Network,
                0,
                RecoveryPolicy.MAX_NETWORK_RETRIES,
                0,
                true,
            ),
        )
    }

    @Test
    fun corruptCacheRenewsAfterEviction() {
        assertEquals(
            RecoveryAction.RenewStream,
            RecoveryPolicy.decide(FailureClass.CorruptCache, 0, 0, 0, true),
        )
    }

    @Test
    fun backoffIsBoundedAndGrowing() {
        assertEquals(1_000L, RecoveryPolicy.backoffMs(1))
        assertEquals(3_000L, RecoveryPolicy.backoffMs(2))
        assertEquals(8_000L, RecoveryPolicy.backoffMs(3))
        assertEquals(8_000L, RecoveryPolicy.backoffMs(99))
    }

    @Test
    fun thumbnailUpscaling() {
        assertEquals(
            "https://example.com/a=w1080-h1080-c",
            upscaleThumbnail("https://example.com/a=w60-h60-c"),
        )
        assertEquals(
            "https://example.com/a=s1080",
            upscaleThumbnail("https://example.com/a=s120"),
        )
        assertNull(upscaleThumbnail(null))
        assertNull(upscaleThumbnail(""))
    }
}
