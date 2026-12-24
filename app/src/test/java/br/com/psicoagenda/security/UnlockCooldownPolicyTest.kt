package br.com.psicoagenda.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockCooldownPolicyTest {
    @Test fun firstFourFailuresDoNotTriggerCooldown() {
        var state = UnlockCooldownPolicy.State()
        val now = 1_000_000L
        repeat(4) { attempt ->
            state = UnlockCooldownPolicy.recordFailure(state, now + attempt)
            assertTrue(UnlockCooldownPolicy.canAttempt(state, now + attempt))
            assertEquals(0L, UnlockCooldownPolicy.remainingCooldownMs(state, now + attempt))
        }
        assertEquals(4, state.failedAttempts)
    }

    @Test fun fifthFailureTriggersThirtySecondCooldown() {
        var state = UnlockCooldownPolicy.State(failedAttempts = 4)
        val now = 10_000L
        state = UnlockCooldownPolicy.recordFailure(state, now)
        assertEquals(5, state.failedAttempts)
        assertFalse(UnlockCooldownPolicy.canAttempt(state, now))
        assertEquals(UnlockCooldownPolicy.FIRST_COOLDOWN_MS, UnlockCooldownPolicy.remainingCooldownMs(state, now))
        assertEquals(30L, UnlockCooldownPolicy.formatRemainingSeconds(UnlockCooldownPolicy.remainingCooldownMs(state, now)))
        assertEquals(1L, UnlockCooldownPolicy.formatRemainingSeconds(UnlockCooldownPolicy.remainingCooldownMs(state, now + 29_900L)))
        assertTrue(UnlockCooldownPolicy.canAttempt(state, now + UnlockCooldownPolicy.FIRST_COOLDOWN_MS))
    }

    @Test fun failuresBetweenSixAndNineKeepThirtySecondCooldown() {
        var state = UnlockCooldownPolicy.State(failedAttempts = 5)
        val now = 20_000L
        for (expectedAttempts in 6..9) {
            state = UnlockCooldownPolicy.recordFailure(state, now)
            assertEquals(expectedAttempts, state.failedAttempts)
            assertEquals(
                UnlockCooldownPolicy.FIRST_COOLDOWN_MS,
                UnlockCooldownPolicy.remainingCooldownMs(state, now)
            )
        }
    }

    @Test fun tenthAndSubsequentFailuresTriggerTwoMinuteCooldown() {
        var state = UnlockCooldownPolicy.State(failedAttempts = 9)
        val now = 50_000L
        state = UnlockCooldownPolicy.recordFailure(state, now)
        assertEquals(10, state.failedAttempts)
        assertEquals(
            UnlockCooldownPolicy.SECOND_COOLDOWN_MS,
            UnlockCooldownPolicy.remainingCooldownMs(state, now)
        )
        assertEquals(120L, UnlockCooldownPolicy.formatRemainingSeconds(UnlockCooldownPolicy.remainingCooldownMs(state, now)))
        assertFalse(UnlockCooldownPolicy.canAttempt(state, now + UnlockCooldownPolicy.SECOND_COOLDOWN_MS - 1L))
        assertTrue(UnlockCooldownPolicy.canAttempt(state, now + UnlockCooldownPolicy.SECOND_COOLDOWN_MS))

        val eleventh = UnlockCooldownPolicy.recordFailure(state, now + UnlockCooldownPolicy.SECOND_COOLDOWN_MS)
        assertEquals(11, eleventh.failedAttempts)
        assertEquals(
            UnlockCooldownPolicy.SECOND_COOLDOWN_MS,
            UnlockCooldownPolicy.remainingCooldownMs(eleventh, now + UnlockCooldownPolicy.SECOND_COOLDOWN_MS)
        )
    }

    @Test fun resetClearsAttemptsAndCooldown() {
        val reset = UnlockCooldownPolicy.reset()
        assertEquals(0, reset.failedAttempts)
        assertEquals(0L, reset.cooldownUntilMs)
        assertTrue(UnlockCooldownPolicy.canAttempt(reset, 0L))
    }

    @Test fun clockGoingBackwardsClampsToMaxTierCooldown() {
        val state = UnlockCooldownPolicy.recordFailure(
            UnlockCooldownPolicy.State(failedAttempts = 4),
            nowMs = 1_000_000L
        )
        assertEquals(
            UnlockCooldownPolicy.FIRST_COOLDOWN_MS,
            UnlockCooldownPolicy.remainingCooldownMs(state, nowMs = 500_000L)
        )
    }

    @Test fun negativeAttemptsAndTimestampOverflowFailSafely() {
        val fromNegative = UnlockCooldownPolicy.recordFailure(
            UnlockCooldownPolicy.State(failedAttempts = -3),
            nowMs = 100L
        )
        assertEquals(1, fromNegative.failedAttempts)

        val overflowed = UnlockCooldownPolicy.recordFailure(
            UnlockCooldownPolicy.State(failedAttempts = Int.MAX_VALUE),
            nowMs = Long.MAX_VALUE - 10L
        )
        assertEquals(Int.MAX_VALUE, overflowed.failedAttempts)
        assertEquals(Long.MAX_VALUE, overflowed.cooldownUntilMs)
    }
}
