package br.com.psicoagenda.sync

import org.junit.Assert.*
import org.junit.Test

class SyncSessionGateTest {
    @Test fun cannotReceiveBeforePairing() {
        val gate = SyncSessionGate()
        assertFalse(gate.allows("device-a"))
        assertFalse(gate.allows(""))
    }

    @Test fun onlyAuthenticatedEndpointIsAccepted() {
        val gate = SyncSessionGate()
        gate.authenticated("device-a")
        assertTrue(gate.allows("device-a"))
        assertFalse(gate.allows("device-b"))
    }

    @Test fun disconnectInvalidatesPendingAsynchronousWork() {
        val gate = SyncSessionGate()
        gate.authenticated("device-a")
        val generation = gate.epoch
        assertTrue(gate.allows("device-a", generation))
        gate.invalidate()
        assertFalse(gate.allows("device-a"))
        assertFalse(gate.allows("device-a", generation))
    }

    @Test fun reconnectToSameEndpointDoesNotAcceptStaleTransfer() {
        val gate = SyncSessionGate()
        gate.authenticated("device-a")
        val oldGeneration = gate.epoch
        gate.invalidate()
        gate.authenticated("device-a")
        assertTrue(gate.allows("device-a"))
        assertFalse(gate.allows("device-a", oldGeneration))
    }

    @Test fun newEndpointInvalidatesOldEndpoint() {
        val gate = SyncSessionGate()
        gate.authenticated("device-a")
        val oldGeneration = gate.epoch
        gate.authenticated("device-b")
        assertFalse(gate.allows("device-a", oldGeneration))
        assertTrue(gate.allows("device-b"))
    }

    @Test fun rejectUnexpectedAndSelfIdentifyingMetadata() {
        val key = ByteArray(32) { it.toByte() }
        val digest = "a".repeat(64)
        assertTrue(SyncTransportLimits.validHeader("tablet", "celular", key, digest))
        assertFalse(SyncTransportLimits.validHeader("tablet", "tablet", key, digest))
        assertFalse(SyncTransportLimits.validHeader("", "celular", key, digest))
        assertFalse(SyncTransportLimits.validHeader("tablet", "celular", ByteArray(8), digest))
        assertFalse(SyncTransportLimits.validHeader("tablet", "celular", key, "not-hash"))
        assertFalse(SyncTransportLimits.validHeader("tablet", "celular", key, "Z".repeat(64)))
    }

    @Test fun rejectsOversizedIdentifier() {
        assertFalse(SyncTransportLimits.validHeader(
            "x".repeat(129), "celular", ByteArray(32), "0".repeat(64)))
    }
}
