package br.com.psicoagenda.security

/**
 * Formato obrigatório das cópias locais cifradas ("PSL2").
 *
 * Exige cabeçalho explícito de versão para impedir downgrade para o formato legado
 * protegido apenas pelo Android Keystore.
 */
object LocalBackupFormat {
    private val MAGIC_V2 = byteArrayOf(0x50, 0x53, 0x4C, 0x32) // "PSL2"
    private const val MIN_AES_GCM_OVERHEAD = 28 // 12B IV + 16B tag

    fun wrapV2(deviceCiphertext: ByteArray): ByteArray {
        require(deviceCiphertext.size > MIN_AES_GCM_OVERHEAD) { "Backup local inválido." }
        return MAGIC_V2 + deviceCiphertext
    }

    fun isV2(encrypted: ByteArray): Boolean =
        encrypted.size >= MAGIC_V2.size &&
            MAGIC_V2.indices.all { encrypted[it] == MAGIC_V2[it] }

    /**
     * Valida e remove o cabeçalho "PSL2". Rejeita qualquer payload legado ou truncado.
     */
    fun requireV2Payload(encrypted: ByteArray): ByteArray {
        require(isV2(encrypted)) {
            "Formato de backup local legado ou inválido não é mais suportado."
        }
        val payload = encrypted.copyOfRange(MAGIC_V2.size, encrypted.size)
        if (payload.size <= MIN_AES_GCM_OVERHEAD) {
            payload.fill(0)
            throw IllegalArgumentException("Backup local inválido ou truncado.")
        }
        return payload
    }
}
