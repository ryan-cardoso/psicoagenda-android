package br.com.psicoagenda.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Envelope portátil do formato .psa v3.
 * Não usa API Android e tem testes JVM reais (inclusive corrupção e senha incorreta).
 * A versão 3 permanece compatível com os .psa gerados pela versão anterior.
 */
data class PortableEnvelope(
    val format: String,
    val version: Int,
    val iterations: Int,
    val salt: String,
    val iv: String,
    val ciphertext: String
)

object PortableBackupCipher {
    const val FORMAT = "psicoagenda-portable-encrypted"
    const val VERSION = 3
    const val ITERATIONS = 600_000
    private const val MAX_ENCRYPTED_BYTES = 30 * 1024 * 1024

    fun encrypt(compressed: ByteArray, password: CharArray): PortableEnvelope {
        try {
            require(password.size >= 10) { "Senha do backup deve ter pelo menos dez caracteres." }
            require(compressed.size in 1..MAX_ENCRYPTED_BYTES) { "Backup excede o tamanho permitido." }
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val key = derive(password, salt)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(header())
                val encrypted = cipher.doFinal(compressed)
                return PortableEnvelope(FORMAT, VERSION, ITERATIONS, encode(salt),
                    encode(iv), encode(encrypted))
            } finally { key.fill(0) }
        } finally { password.fill('\u0000') }
    }

    fun decrypt(envelope: PortableEnvelope, password: CharArray): ByteArray {
        try {
            require(envelope.format == FORMAT && envelope.version == VERSION &&
                envelope.iterations == ITERATIONS) { "Formato ou parâmetros incompatíveis." }
            require(envelope.salt.length in 20..32 && envelope.iv.length in 14..24 &&
                envelope.ciphertext.length <= ((MAX_ENCRYPTED_BYTES + 16) * 4 / 3 + 8)) {
                "Cabeçalho ou tamanho inválido."
            }
            val salt = decode(envelope.salt)
            val iv = decode(envelope.iv)
            val encrypted = decode(envelope.ciphertext)
            require(salt.size == 16 && iv.size == 12 && encrypted.size in 17..(MAX_ENCRYPTED_BYTES + 16)) {
                "Cabeçalho ou conteúdo inválido."
            }
            val key = derive(password, salt)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(header())
                return cipher.doFinal(encrypted)
            } finally { key.fill(0) }
        } finally { password.fill('\u0000') }
    }

    private fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    private fun header() = "PSICOAGENDA|$VERSION|$ITERATIONS".toByteArray(Charsets.UTF_8)
    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
}
