package br.com.psicoagenda.sync

/**
 * Vincula uma transferência ao endpoint Nearby realmente autenticado.
 * Uma desconexão ou novo pareamento invalida qualquer trabalho assíncrono anterior.
 * Não gerencia dados clínicos; apenas o ciclo de vida da conexão.
 */
class SyncSessionGate {
    var epoch: Long = 0L
        private set
    var endpoint: String? = null
        private set

    fun invalidate() {
        epoch++
        endpoint = null
    }

    fun authenticated(endpointId: String) {
        require(endpointId.isNotBlank()) { "Endpoint vazio." }
        invalidate()
        endpoint = endpointId
    }

    fun allows(endpointId: String): Boolean = endpointId.isNotBlank() && endpoint == endpointId

    fun allows(endpointId: String, savedEpoch: Long): Boolean =
        allows(endpointId) && epoch == savedEpoch
}

/** Limites de metadados transmitidos pelo canal Nearby autenticado. */
object SyncTransportLimits {
    const val MAX_HEADER_BYTES: Int = 4096
    const val MAX_PENDING_TRANSFERS: Int = 2
    const val MAX_TRANSFER_BYTES: Int = 40 * 1024 * 1024
    private val SHA256_HEX = Regex("^[0-9a-f]{64}$")

    fun validHeader(deviceId: String, localDeviceId: String, keyBytes: ByteArray, digest: String): Boolean =
        deviceId.isNotBlank() && deviceId.length <= 128 && deviceId != localDeviceId &&
            keyBytes.size == 32 && SHA256_HEX.matches(digest)
}
