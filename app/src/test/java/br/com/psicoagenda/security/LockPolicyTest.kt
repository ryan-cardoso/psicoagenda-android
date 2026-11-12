package br.com.psicoagenda.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockPolicyTest {
    @Test fun noBackgroundTransitionStaysUnlocked() {
        assertFalse(LockPolicy.shouldLock(-1L, Long.MAX_VALUE))
    }

    @Test fun elapsedLessThanFiveMinutesKeepsSession() {
        assertFalse(LockPolicy.shouldLock(1000L, 1000L + LockPolicy.TIMEOUT_MS - 1))
    }

    @Test fun elapsedExactlyFiveMinutesLocksSession() {
        assertTrue(LockPolicy.shouldLock(1000L, 1000L + LockPolicy.TIMEOUT_MS))
    }

    @Test fun elapsedBeyondFiveMinutesLocksSession() {
        assertTrue(LockPolicy.shouldLock(1000L, 1000L + LockPolicy.TIMEOUT_MS + 50_000L))
    }

    @Test fun counterGoingBackwardsFailsClosed() {
        assertTrue(LockPolicy.shouldLock(10_000L, 9_999L))
    }

    @Test fun nearZeroElapsedCounterWorks() {
        assertTrue(LockPolicy.shouldLock(0L, LockPolicy.TIMEOUT_MS))
        assertFalse(LockPolicy.shouldLock(0L, LockPolicy.TIMEOUT_MS - 1L))
    }
}
